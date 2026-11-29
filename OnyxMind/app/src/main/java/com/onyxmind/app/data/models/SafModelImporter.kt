package com.onyxmind.app.data.models

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.onyxmind.app.data.catalog.BundledModelManifest
import com.onyxmind.app.data.download.DownloadStorageChecker
import com.onyxmind.app.data.download.InsufficientStorageException
import com.onyxmind.app.domain.model.GgufHeaderValidator
import com.onyxmind.app.domain.model.ModelImportProgress
import com.onyxmind.app.domain.model.ModelImportResult
import com.onyxmind.app.domain.model.ModelImportService
import com.onyxmind.app.domain.model.ModelRepository
import com.onyxmind.app.domain.model.TransferProgressTracker
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

class SafModelImporter(
    context: Context,
    private val fileStorage: ModelFileStorage,
    private val storageChecker: DownloadStorageChecker,
    private val modelManifest: BundledModelManifest,
    private val modelRepository: ModelRepository,
) : ModelImportService {
    private val contentResolver = context.applicationContext.contentResolver
    private val importMutex = Mutex()

    override suspend fun import(
        sourceUri: String,
        onProgress: suspend (ModelImportProgress) -> Unit,
    ): ModelImportResult {
        if (!importMutex.tryLock()) return ModelImportResult.AlreadyRunning
        return try {
            withContext(Dispatchers.IO) {
                importLocked(Uri.parse(sourceUri), onProgress)
            }
        } finally {
            importMutex.unlock()
        }
    }

    private suspend fun importLocked(
        uri: Uri,
        onProgress: suspend (ModelImportProgress) -> Unit,
    ): ModelImportResult {
        val source = try {
            readSourceMetadata(uri)
        } catch (_: SourceAccessException) {
            return ModelImportResult.SourceUnreadable
        }
        val fileName = source.fileName
        if (fileName == null || !isValidFileName(fileName)) {
            return ModelImportResult.SourceUnreadable
        }
        if (!fileName.endsWith(".gguf", ignoreCase = true)) {
            return ModelImportResult.InvalidExtension
        }
        val expectedBytes = source.sizeBytes ?: return ModelImportResult.SizeUnavailable
        if (expectedBytes < GgufHeaderValidator.MINIMUM_HEADER_BYTES) {
            return ModelImportResult.InvalidGguf
        }
        val initialStorage = try {
            storageChecker.snapshot(expectedBytes)
        } catch (_: RuntimeException) {
            return ModelImportResult.Failed
        }
        if (!initialStorage.hasEnoughSpace) {
            return ModelImportResult.InsufficientStorage(
                initialStorage.requiredBytes,
                initialStorage.availableBytes,
            )
        }

        var temporaryFile: File? = null
        var cleanupFailed = false
        var completedResult: ModelImportResult? = null
        try {
            completedResult = try {
                val temporary = fileStorage.createTemporaryFile()
                temporaryFile = temporary
                val copy = copySource(uri, temporary, fileName, expectedBytes, onProgress)
                val validHeader = GgufHeaderValidator.hasSupportedHeader(copy.header, copy.copiedBytes)
                val existingImport = if (validHeader) {
                    fileStorage.findAvailableImportedModelBySha256(copy.sha256)
                } else {
                    null
                }
                val catalogSource = if (validHeader && existingImport == null) {
                    modelManifest.value.sources.entries
                        .firstOrNull { (_, source) -> source.sha256 == copy.sha256 }
                } else {
                    null
                }
                val result = when {
                    !validHeader -> ModelImportResult.InvalidGguf
                    existingImport != null ->
                        ModelImportResult.Duplicate(existingImport.id, fileName)
                    catalogSource != null && fileStorage.isCatalogModelAvailable(catalogSource.key) ->
                        ModelImportResult.Duplicate(catalogSource.key, fileName)
                    catalogSource != null -> {
                        fileStorage.promoteCatalogModel(temporary, catalogSource.key)
                        ModelImportResult.Imported(
                            catalogSource.key,
                            fileName,
                            assignedToCatalog = true,
                        )
                    }
                    else -> {
                        val imported = fileStorage.promoteImportedModel(temporary, copy.sha256, fileName)
                        ModelImportResult.Imported(
                            imported.id,
                            imported.fileName,
                            assignedToCatalog = false,
                        )
                    }
                }
                if (result is ModelImportResult.Imported) {
                    temporaryFile = null
                    try {
                        modelRepository.refresh()
                    } catch (_: IOException) {
                        // A later refresh failure must not misreport atomic activation.
                    } catch (_: RuntimeException) {
                        // A later refresh failure must not misreport atomic activation.
                    }
                }
                result
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: SourceChangedException) {
                ModelImportResult.SourceChanged
            } catch (_: InvalidGgufFileException) {
                ModelImportResult.InvalidGguf
            } catch (storage: InsufficientStorageException) {
                ModelImportResult.InsufficientStorage(
                    storage.snapshot.requiredBytes,
                    storage.snapshot.availableBytes,
                )
            } catch (_: SourceAccessException) {
                ModelImportResult.SourceUnreadable
            } catch (_: FileNotFoundException) {
                ModelImportResult.SourceUnreadable
            } catch (_: IOException) {
                ModelImportResult.Failed
            } catch (_: RuntimeException) {
                ModelImportResult.Failed
            }
        } finally {
            temporaryFile?.let { file ->
                val deleted = try {
                    fileStorage.deleteTemporaryFile(
                        fileStorage.resolveTemporaryFile(file.absolutePath),
                    )
                } catch (_: IOException) {
                    false
                } catch (_: RuntimeException) {
                    false
                }
                cleanupFailed = !deleted
            }
        }
        val result = checkNotNull(completedResult)
        return if (cleanupFailed) {
            ModelImportResult.TemporaryFileCleanupFailed(result)
        } else {
            result
        }
    }

    private fun readSourceMetadata(uri: Uri): SourceMetadata {
        try {
            var fileName: String? = null
            var sizeBytes: Long? = null
            contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                        fileName = cursor.getString(nameIndex)
                    }
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        sizeBytes = cursor.getLong(sizeIndex).takeIf { it >= 0L }
                    }
                }
            }
            if (sizeBytes == null) {
                sizeBytes = contentResolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
                    descriptor.length.takeIf { it >= 0L }
                }
            }
            return SourceMetadata(fileName, sizeBytes)
        } catch (_: IOException) {
            throw SourceAccessException()
        } catch (_: SecurityException) {
            throw SourceAccessException()
        } catch (_: RuntimeException) {
            throw SourceAccessException()
        }
    }

    private suspend fun copySource(
        uri: Uri,
        destination: File,
        fileName: String,
        expectedBytes: Long,
        onProgress: suspend (ModelImportProgress) -> Unit,
    ): CopyResult {
        val input = try {
            contentResolver.openInputStream(uri)
        } catch (_: IOException) {
            throw SourceAccessException()
        } catch (_: SecurityException) {
            throw SourceAccessException()
        } ?: throw SourceAccessException()

        val tracker = TransferProgressTracker(expectedBytes)
        val digest = MessageDigest.getInstance("SHA-256")
        val header = ByteArray(GgufHeaderValidator.MINIMUM_HEADER_BYTES.toInt())
        var headerBytes = 0
        var copiedBytes = 0L
        var nextStorageCheckBytes = STORAGE_CHECK_INTERVAL_BYTES

        input.buffered(BUFFER_SIZE_BYTES).use { source ->
            FileOutputStream(destination, false).use { output ->
                tracker.record(0L, System.nanoTime(), force = true)?.let {
                    onProgress(ModelImportProgress(fileName, 0L, expectedBytes))
                }
                val buffer = ByteArray(BUFFER_SIZE_BYTES)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = source.read(buffer)
                    if (count == -1) break
                    if (count == 0) continue
                    if (copiedBytes > expectedBytes - count) throw SourceChangedException()
                    if (headerBytes < header.size) {
                        val headerCount = minOf(count, header.size - headerBytes)
                        System.arraycopy(buffer, 0, header, headerBytes, headerCount)
                        headerBytes += headerCount
                    }
                    output.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                    copiedBytes += count
                    if (copiedBytes >= nextStorageCheckBytes) {
                        storageChecker.requireSpace(expectedBytes, copiedBytes)
                        nextStorageCheckBytes += STORAGE_CHECK_INTERVAL_BYTES
                    }
                    tracker.record(copiedBytes, System.nanoTime())?.let {
                        onProgress(ModelImportProgress(fileName, copiedBytes, expectedBytes))
                    }
                }
                output.fd.sync()
            }
        }
        currentCoroutineContext().ensureActive()
        if (copiedBytes != expectedBytes || destination.length() != expectedBytes) {
            throw SourceChangedException()
        }
        storageChecker.requireSpace(expectedBytes, copiedBytes)
        tracker.record(copiedBytes, System.nanoTime(), force = true)?.let {
            onProgress(ModelImportProgress(fileName, copiedBytes, expectedBytes))
        }
        val sha256 = digest.digest().joinToString(separator = "") { byte ->
            "%02x".format(byte.toInt() and 0xff)
        }
        return CopyResult(copiedBytes, header, sha256)
    }

    private fun isValidFileName(fileName: String): Boolean =
        fileName.isNotBlank() &&
            fileName == fileName.trim() &&
            !fileName.contains('/') &&
            !fileName.contains('\\')

    private data class SourceMetadata(
        val fileName: String?,
        val sizeBytes: Long?,
    )

    private data class CopyResult(
        val copiedBytes: Long,
        val header: ByteArray,
        val sha256: String,
    )

    private class SourceAccessException : IOException("SAF source is not readable")
    private class SourceChangedException : IOException("SAF source changed during import")

    private companion object {
        const val BUFFER_SIZE_BYTES = 64 * 1024
        const val STORAGE_CHECK_INTERVAL_BYTES = 64L * 1024L * 1024L
    }
}
