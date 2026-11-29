package com.onyxmind.app.data.download

import com.onyxmind.app.data.catalog.BundledModelManifest
import com.onyxmind.app.data.models.ModelFileStorage
import com.onyxmind.app.domain.model.DownloadErrorCode
import com.onyxmind.app.domain.model.DownloadRepository
import com.onyxmind.app.domain.model.DownloadStartResult
import com.onyxmind.app.domain.model.DownloadStatus
import com.onyxmind.app.domain.model.ModelCatalog
import com.onyxmind.app.domain.model.ModelDownload
import com.onyxmind.app.domain.model.StorageCheckResult
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class DefaultDownloadRepository(
    private val dao: DownloadDao,
    private val bundledManifest: BundledModelManifest,
    private val storageChecker: DownloadStorageChecker,
    private val fileStorage: ModelFileStorage,
    private val scheduler: ModelDownloadScheduler,
) : DownloadRepository {
    private val startMutex = Mutex()

    override val downloadableModelIds: Set<String>
        get() = bundledManifest.value.sources.keys

    override fun observeDownload(modelId: String): Flow<ModelDownload?> =
        dao.observe(modelId).map { it?.toDomain() }

    override fun observeActiveDownload(): Flow<ModelDownload?> =
        dao.observeActive().map { it?.toDomain() }

    override suspend fun checkStorage(modelId: String): StorageCheckResult =
        withContext(Dispatchers.IO) {
            if (ModelCatalog.findById(modelId) == null) {
                return@withContext StorageCheckResult(sourceAvailable = false)
            }
            storageChecker.resultForSource(bundledManifest.value.sourceFor(modelId)?.expectedBytes)
        }

    override suspend fun startDownload(modelId: String): DownloadStartResult =
        withContext(Dispatchers.IO) {
            startMutex.withLock {
                if (ModelCatalog.findById(modelId) == null) return@withLock DownloadStartResult.UnknownModel
                val source = bundledManifest.value.sourceFor(modelId)
                    ?: return@withLock DownloadStartResult.SourceUnavailable
                if (fileStorage.isCatalogModelAvailable(modelId)) {
                    return@withLock DownloadStartResult.AlreadyAvailable
                }
                dao.getActive()?.let { active ->
                    return@withLock if (active.modelId == modelId) {
                        DownloadStartResult.AlreadyActive
                    } else {
                        DownloadStartResult.AnotherDownloadActive(active.modelId)
                    }
                }
                dao.get(modelId)?.temporaryFilePath?.let { previousPath ->
                    if (!deleteTemporaryFile(previousPath)) {
                        return@withLock DownloadStartResult.SchedulingFailed
                    }
                    dao.clearTemporaryFile(modelId)
                }

                val snapshot = try {
                    storageChecker.snapshot(source.expectedBytes)
                } catch (_: RuntimeException) {
                    return@withLock DownloadStartResult.StorageCheckFailed
                }
                if (!snapshot.hasEnoughSpace) {
                    return@withLock DownloadStartResult.InsufficientStorage(
                        snapshot.requiredBytes,
                        snapshot.availableBytes,
                    )
                }

                val now = System.currentTimeMillis()
                val temporaryFile = try {
                    fileStorage.createTemporaryFile()
                } catch (_: IOException) {
                    return@withLock DownloadStartResult.SchedulingFailed
                }
                val record = DownloadEntity(
                    modelId = modelId,
                    status = DownloadStatus.Queued.name,
                    temporaryFilePath = temporaryFile.absolutePath,
                    expectedBytes = source.expectedBytes,
                    downloadedBytes = 0L,
                    bytesPerSecond = null,
                    estimatedRemainingSeconds = null,
                    cancellationRequested = false,
                    errorCode = null,
                    requiredStorageBytes = snapshot.requiredBytes,
                    availableStorageBytes = snapshot.availableBytes,
                    createdAtEpochMillis = now,
                    updatedAtEpochMillis = now,
                )
                try {
                    dao.insert(record)
                } catch (_: RuntimeException) {
                    fileStorage.deleteTemporaryFile(temporaryFile)
                    return@withLock DownloadStartResult.SchedulingFailed
                }

                if (!scheduler.schedule(modelId, source.expectedBytes)) {
                    val deleted = fileStorage.deleteTemporaryFile(temporaryFile)
                    dao.markFailed(
                        modelId = modelId,
                        errorCode = DownloadErrorCode.Scheduling.name,
                        requiredStorageBytes = snapshot.requiredBytes,
                        availableStorageBytes = snapshot.availableBytes,
                        now = System.currentTimeMillis(),
                    )
                    if (deleted) dao.clearTemporaryFile(modelId)
                    return@withLock DownloadStartResult.SchedulingFailed
                }
                DownloadStartResult.Scheduled
            }
        }

    override suspend fun cancelDownload(modelId: String) = withContext(Dispatchers.IO) {
        val record = dao.get(modelId) ?: return@withContext
        if (record.status !in setOf(
                DownloadStatus.Queued.name,
                DownloadStatus.Downloading.name,
                DownloadStatus.Verifying.name,
            )
        ) {
            return@withContext
        }
        if (dao.requestCancellation(modelId, System.currentTimeMillis()) != 1) {
            return@withContext
        }
        scheduler.cancel()
        if (deleteTemporaryFile(record.temporaryFilePath)) {
            dao.finishCancellation(modelId, System.currentTimeMillis())
        }
    }

    suspend fun reconcile() = withContext(Dispatchers.IO) {
        val unfinished = dao.getUnfinished()
        if (unfinished.isEmpty()) return@withContext
        if (scheduler.isScheduled()) return@withContext

        unfinished.forEach { record ->
            val deleted = deleteTemporaryFile(record.temporaryFilePath)
            if (record.cancellationRequested || record.status == DownloadStatus.Cancelled.name) {
                if (deleted) dao.finishCancellation(record.modelId, System.currentTimeMillis())
            } else {
                dao.markFailed(
                    modelId = record.modelId,
                    errorCode = DownloadErrorCode.Interrupted.name,
                    requiredStorageBytes = record.requiredStorageBytes,
                    availableStorageBytes = record.availableStorageBytes,
                    now = System.currentTimeMillis(),
                )
                if (deleted) dao.clearTemporaryFile(record.modelId)
            }
        }
    }

    suspend fun failBeforeExecution(modelId: String, errorCode: DownloadErrorCode) {
        val record = dao.get(modelId) ?: return
        val deleted = deleteTemporaryFile(record.temporaryFilePath)
        dao.markFailed(
            modelId = modelId,
            errorCode = errorCode.name,
            requiredStorageBytes = record.requiredStorageBytes,
            availableStorageBytes = record.availableStorageBytes,
            now = System.currentTimeMillis(),
        )
        if (deleted) dao.clearTemporaryFile(modelId)
    }

    private fun deleteTemporaryFile(path: String?): Boolean {
        if (path == null) return true
        return try {
            fileStorage.deleteTemporaryFile(fileStorage.resolveTemporaryFile(path))
        } catch (_: IOException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }
}
