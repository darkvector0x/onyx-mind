package com.onyxmind.app.data.download

import com.onyxmind.app.domain.model.DownloadErrorCode
import com.onyxmind.app.domain.model.DownloadSource
import com.onyxmind.app.domain.model.GgufHeaderValidator
import com.onyxmind.app.domain.model.TransferMeasurement
import com.onyxmind.app.domain.model.TransferProgressTracker
import java.io.DataInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

interface ModelDownloader {
    suspend fun download(
        source: DownloadSource,
        destination: File,
        onProgress: suspend (TransferMeasurement) -> Unit,
    )
}

class DownloadTransferException(
    val errorCode: DownloadErrorCode,
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

class OkHttpModelDownloader(
    private val storageChecker: DownloadStorageChecker,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .cache(null)
        .build(),
) : ModelDownloader {
    override suspend fun download(
        source: DownloadSource,
        destination: File,
        onProgress: suspend (TransferMeasurement) -> Unit,
    ) = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val currentCall = AtomicReference<Call>()
        val job = currentCoroutineContext()[Job]
        val cancellationHandle = job?.invokeOnCompletion { cause ->
            if (cause is CancellationException) currentCall.get()?.cancel()
        }
        try {
            val response = openSecureResponse(source.downloadUrl, currentCall)
            response.use { successfulResponse ->
                if (successfulResponse.code != 200) {
                    throw DownloadTransferException(
                        DownloadErrorCode.Http,
                        "Unexpected HTTP status ${successfulResponse.code}",
                    )
                }
                val contentLength = successfulResponse.header("Content-Length")?.toLongOrNull()
                if (contentLength != null && contentLength != source.expectedBytes) {
                    throw DownloadTransferException(
                        DownloadErrorCode.SizeMismatch,
                        "Server content length differs from the manifest",
                    )
                }
                streamResponse(successfulResponse, source, destination, onProgress)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: IOException) {
            if (!currentCoroutineContext().isActive) {
                throw CancellationException("Download cancelled").apply { initCause(error) }
            }
            throw error
        } finally {
            cancellationHandle?.dispose()
        }
    }

    private suspend fun openSecureResponse(url: String, currentCall: AtomicReference<Call>): Response {
        var currentUrl = url
        var redirectCount = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val request = Request.Builder()
                .url(currentUrl)
                .header("Accept", "application/octet-stream")
                .header("Accept-Encoding", "identity")
                .cacheControl(CacheControl.Builder().noCache().noStore().build())
                .build()
            if (!request.isHttps) {
                throw DownloadTransferException(DownloadErrorCode.Network, "Non-HTTPS URL blocked")
            }
            val call = client.newCall(request)
            currentCall.set(call)
            currentCoroutineContext().ensureActive()
            val response = try {
                call.execute()
            } catch (error: IOException) {
                throw DownloadTransferException(DownloadErrorCode.Network, "Network request failed", error)
            }
            when (response.code) {
                300, 301, 302, 303, 307, 308 -> {
                    if (redirectCount >= MAX_REDIRECTS) {
                        response.close()
                        throw DownloadTransferException(DownloadErrorCode.Http, "Too many redirects")
                    }
                    val location = response.header("Location")
                    val nextUrl = location?.let(response.request.url::resolve)
                    response.close()
                    if (nextUrl == null || !nextUrl.isHttps ||
                        nextUrl.username.isNotEmpty() || nextUrl.password.isNotEmpty()
                    ) {
                        throw DownloadTransferException(
                            DownloadErrorCode.Network,
                            "Unsafe redirect blocked",
                        )
                    }
                    currentUrl = nextUrl.toString()
                    redirectCount += 1
                }
                else -> return response
            }
        }
    }

    private suspend fun streamResponse(
        response: Response,
        source: DownloadSource,
        destination: File,
        onProgress: suspend (TransferMeasurement) -> Unit,
    ) {
        val tracker = TransferProgressTracker(source.expectedBytes)
        val digest = MessageDigest.getInstance("SHA-256")
        var downloadedBytes = 0L
        var nextStorageCheckBytes = STORAGE_CHECK_INTERVAL_BYTES
        val now = System.nanoTime()
        tracker.record(0L, now, force = true)?.let { onProgress(it) }

        response.body.byteStream().buffered(BUFFER_SIZE_BYTES).use { input ->
            FileOutputStream(destination, false).use { output ->
                val buffer = ByteArray(BUFFER_SIZE_BYTES)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = try {
                        input.read(buffer)
                    } catch (error: IOException) {
                        throw DownloadTransferException(
                            DownloadErrorCode.Network,
                            "Download stream failed",
                            error,
                        )
                    }
                    if (count == -1) break
                    if (count == 0) continue
                    if (downloadedBytes > source.expectedBytes - count) {
                        throw DownloadTransferException(
                            DownloadErrorCode.SizeMismatch,
                            "Download exceeds the expected byte count",
                        )
                    }
                    output.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                    downloadedBytes += count

                    if (downloadedBytes >= nextStorageCheckBytes) {
                        storageChecker.requireSpace(source.expectedBytes, downloadedBytes)
                        nextStorageCheckBytes += STORAGE_CHECK_INTERVAL_BYTES
                    }
                    tracker.record(downloadedBytes, System.nanoTime())?.let { onProgress(it) }
                }
                output.fd.sync()
            }
        }

        currentCoroutineContext().ensureActive()
        if (downloadedBytes != source.expectedBytes || destination.length() != source.expectedBytes) {
            throw DownloadTransferException(
                DownloadErrorCode.SizeMismatch,
                "Downloaded byte count differs from the manifest",
            )
        }
        tracker.record(downloadedBytes, System.nanoTime(), force = true)?.let { onProgress(it) }
        verifyGgufHeader(destination)
        val actualSha256 = digest.digest()
        val expectedSha256 = source.sha256.hexToByteArray()
        if (!MessageDigest.isEqual(expectedSha256, actualSha256)) {
            throw DownloadTransferException(DownloadErrorCode.HashMismatch, "SHA-256 mismatch")
        }
    }

    private fun verifyGgufHeader(file: File) {
        try {
            DataInputStream(file.inputStream().buffered()).use { input ->
                val header = ByteArray(8)
                input.readFully(header)
                if (!GgufHeaderValidator.hasSupportedHeader(header, file.length())) {
                    throw DownloadTransferException(
                        DownloadErrorCode.InvalidGguf,
                        "Unsupported GGUF header",
                    )
                }
            }
        } catch (error: DownloadTransferException) {
            throw error
        } catch (error: IOException) {
            throw DownloadTransferException(
                DownloadErrorCode.InvalidGguf,
                "GGUF header is not readable",
                error,
            )
        }
    }

    private fun String.hexToByteArray(): ByteArray = ByteArray(length / 2) { index ->
        substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }

    private companion object {
        const val MAX_REDIRECTS = 5
        const val BUFFER_SIZE_BYTES = 64 * 1024
        const val STORAGE_CHECK_INTERVAL_BYTES = 64L * 1024L * 1024L
    }
}
