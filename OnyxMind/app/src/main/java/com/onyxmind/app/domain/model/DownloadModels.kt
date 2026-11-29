package com.onyxmind.app.domain.model

import kotlinx.coroutines.flow.Flow

data class DownloadSource(
    val modelId: String,
    val repository: String,
    val revision: String,
    val fileName: String,
    val downloadUrl: String,
    val expectedBytes: Long,
    val sha256: String,
    val sourceUrl: String,
    val license: String?,
    val licenseUrl: String?,
    val licenseNote: String?,
    val architecture: String,
)

enum class DownloadStatus {
    Queued,
    Downloading,
    Verifying,
    Available,
    Cancelled,
    Failed,
}

enum class DownloadErrorCode {
    Network,
    Http,
    SizeMismatch,
    HashMismatch,
    InvalidGguf,
    InsufficientStorage,
    Storage,
    Scheduling,
    Interrupted,
    AlreadyExists,
    Unknown,
}

data class ModelDownload(
    val modelId: String,
    val status: DownloadStatus,
    val expectedBytes: Long,
    val downloadedBytes: Long = 0L,
    val bytesPerSecond: Long? = null,
    val estimatedRemainingSeconds: Long? = null,
    val cancellationRequested: Boolean = false,
    val errorCode: DownloadErrorCode? = null,
    val requiredStorageBytes: Long? = null,
    val availableStorageBytes: Long? = null,
    val updatedAtEpochMillis: Long,
) {
    val isActive: Boolean
        get() = status == DownloadStatus.Queued ||
            status == DownloadStatus.Downloading ||
            status == DownloadStatus.Verifying
}

data class StorageCheckResult(
    val sourceAvailable: Boolean,
    val expectedBytes: Long? = null,
    val requiredBytes: Long? = null,
    val availableBytes: Long? = null,
    val checkFailed: Boolean = false,
) {
    val hasEnoughSpace: Boolean
        get() = sourceAvailable && !checkFailed &&
            requiredBytes != null && availableBytes != null && availableBytes >= requiredBytes
}

sealed interface DownloadStartResult {
    data object Scheduled : DownloadStartResult
    data object UnknownModel : DownloadStartResult
    data object SourceUnavailable : DownloadStartResult
    data object AlreadyAvailable : DownloadStartResult
    data object AlreadyActive : DownloadStartResult
    data class AnotherDownloadActive(val modelId: String) : DownloadStartResult
    data class InsufficientStorage(
        val requiredBytes: Long,
        val availableBytes: Long,
    ) : DownloadStartResult
    data object StorageCheckFailed : DownloadStartResult
    data object SchedulingFailed : DownloadStartResult
}

interface DownloadRepository {
    val downloadableModelIds: Set<String>

    fun observeDownload(modelId: String): Flow<ModelDownload?>
    fun observeActiveDownload(): Flow<ModelDownload?>
    suspend fun checkStorage(modelId: String): StorageCheckResult
    suspend fun startDownload(modelId: String): DownloadStartResult
    suspend fun cancelDownload(modelId: String)
}
