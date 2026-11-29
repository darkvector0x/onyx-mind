package com.onyxmind.app.data.download

import com.onyxmind.app.data.catalog.BundledModelManifest
import com.onyxmind.app.data.models.InvalidGgufFileException
import com.onyxmind.app.data.models.ModelFileStorage
import com.onyxmind.app.domain.model.DownloadErrorCode
import com.onyxmind.app.domain.model.DownloadStatus
import com.onyxmind.app.domain.model.ModelRepository
import com.onyxmind.app.domain.model.TransferMeasurement
import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class DownloadExecutionResult {
    Completed,
    Cancelled,
    Failed,
}

class DownloadExecutor(
    private val dao: DownloadDao,
    private val bundledManifest: BundledModelManifest,
    private val fileStorage: ModelFileStorage,
    private val storageChecker: DownloadStorageChecker,
    private val downloader: ModelDownloader,
    private val modelRepository: ModelRepository,
) {
    private val executionMutex = Mutex()

    suspend fun execute(
        modelId: String,
        onProgress: suspend (TransferMeasurement) -> Unit = {},
        onVerification: suspend () -> Unit = {},
    ): DownloadExecutionResult = executionMutex.withLock {
        val record = dao.get(modelId) ?: return@withLock DownloadExecutionResult.Failed
        if (record.status == DownloadStatus.Available.name) {
            return@withLock DownloadExecutionResult.Completed
        }
        if (record.cancellationRequested || record.status == DownloadStatus.Cancelled.name) {
            return@withLock finishCancellation(record)
        }
        if (record.status != DownloadStatus.Queued.name) {
            return@withLock fail(record, DownloadErrorCode.Interrupted)
        }
        val source = bundledManifest.value.sourceFor(modelId)
            ?: return@withLock fail(record, DownloadErrorCode.Unknown)
        val temporaryFile = try {
            fileStorage.resolveTemporaryFile(requireNotNull(record.temporaryFilePath))
        } catch (_: Exception) {
            return@withLock fail(record, DownloadErrorCode.Storage)
        }
        if (temporaryFile.exists() && temporaryFile.length() != 0L) {
            return@withLock fail(record, DownloadErrorCode.Interrupted)
        }

        try {
            if (dao.markDownloading(modelId, System.currentTimeMillis()) != 1) {
                return@withLock fail(record, DownloadErrorCode.Interrupted)
            }
            storageChecker.requireSpace(source.expectedBytes)
            downloader.download(source, temporaryFile) { measurement ->
                val storage = storageChecker.snapshot(source.expectedBytes, measurement.downloadedBytes)
                if (!storage.hasEnoughSpace) throw InsufficientStorageException(storage)
                dao.updateProgress(
                    modelId = modelId,
                    downloadedBytes = measurement.downloadedBytes,
                    bytesPerSecond = measurement.bytesPerSecond,
                    etaSeconds = measurement.estimatedRemainingSeconds,
                    requiredStorageBytes = storage.requiredBytes,
                    availableStorageBytes = storage.availableBytes,
                    now = System.currentTimeMillis(),
                )
                onProgress(measurement)
            }
            if (dao.markVerifying(
                    modelId,
                    source.expectedBytes,
                    System.currentTimeMillis(),
                ) != 1
            ) {
                throw CancellationException("Download cancellation requested")
            }
            onVerification()
            fileStorage.promoteCatalogModel(temporaryFile, modelId)
            dao.markAvailable(modelId, System.currentTimeMillis())
            modelRepository.refresh()
            DownloadExecutionResult.Completed
        } catch (cancellation: CancellationException) {
            val latest = withContext(NonCancellable) { dao.get(modelId) }
            if (fileStorage.isCatalogModelAvailable(modelId)) {
                withContext(NonCancellable) {
                    deleteTemporaryFile(record.temporaryFilePath)
                    dao.markAvailable(modelId, System.currentTimeMillis())
                    modelRepository.refresh()
                }
                DownloadExecutionResult.Completed
            } else if (latest?.cancellationRequested == true) {
                finishCancellation(latest)
            } else {
                fail(latest ?: record, DownloadErrorCode.Interrupted)
            }
        } catch (storage: InsufficientStorageException) {
            fail(
                record,
                DownloadErrorCode.InsufficientStorage,
                storage.snapshot.requiredBytes,
                storage.snapshot.availableBytes,
            )
        } catch (transfer: DownloadTransferException) {
            fail(record, transfer.errorCode)
        } catch (_: InvalidGgufFileException) {
            fail(record, DownloadErrorCode.InvalidGguf)
        } catch (_: FileAlreadyExistsException) {
            if (fileStorage.isCatalogModelAvailable(modelId)) {
                withContext(NonCancellable) {
                    deleteTemporaryFile(record.temporaryFilePath)
                    dao.markAvailable(modelId, System.currentTimeMillis())
                    modelRepository.refresh()
                }
                DownloadExecutionResult.Completed
            } else {
                fail(record, DownloadErrorCode.AlreadyExists)
            }
        } catch (_: IOException) {
            fail(record, DownloadErrorCode.Storage)
        } catch (_: RuntimeException) {
            fail(record, DownloadErrorCode.Unknown)
        }
    }

    private suspend fun fail(
        record: DownloadEntity,
        errorCode: DownloadErrorCode,
        requiredStorageBytes: Long? = record.requiredStorageBytes,
        availableStorageBytes: Long? = record.availableStorageBytes,
    ): DownloadExecutionResult = withContext(NonCancellable) {
        val deleted = deleteTemporaryFile(record.temporaryFilePath)
        dao.markFailed(
            modelId = record.modelId,
            errorCode = errorCode.name,
            requiredStorageBytes = requiredStorageBytes,
            availableStorageBytes = availableStorageBytes,
            now = System.currentTimeMillis(),
        )
        if (deleted) dao.clearTemporaryFile(record.modelId)
        DownloadExecutionResult.Failed
    }

    private suspend fun finishCancellation(record: DownloadEntity): DownloadExecutionResult =
        withContext(NonCancellable) {
            if (deleteTemporaryFile(record.temporaryFilePath)) {
                dao.finishCancellation(record.modelId, System.currentTimeMillis())
            } else {
                dao.requestCancellation(record.modelId, System.currentTimeMillis())
            }
            DownloadExecutionResult.Cancelled
        }

    private fun deleteTemporaryFile(path: String?): Boolean {
        if (path == null) return true
        return try {
            val file = File(path)
            fileStorage.deleteTemporaryFile(fileStorage.resolveTemporaryFile(file.absolutePath))
        } catch (_: Exception) {
            false
        }
    }
}
