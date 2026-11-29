package com.onyxmind.app.domain.model

data class ModelImportProgress(
    val fileName: String,
    val copiedBytes: Long,
    val totalBytes: Long,
)

sealed interface ModelImportResult {
    data class Imported(
        val modelId: String,
        val fileName: String,
        val assignedToCatalog: Boolean,
    ) : ModelImportResult

    data class Duplicate(
        val modelId: String,
        val fileName: String,
    ) : ModelImportResult

    data class InsufficientStorage(
        val requiredBytes: Long,
        val availableBytes: Long,
    ) : ModelImportResult

    data object AlreadyRunning : ModelImportResult
    data object InvalidExtension : ModelImportResult
    data object SourceUnreadable : ModelImportResult
    data object SizeUnavailable : ModelImportResult
    data object SourceChanged : ModelImportResult
    data object InvalidGguf : ModelImportResult
    data object Failed : ModelImportResult
    data class TemporaryFileCleanupFailed(
        val cause: ModelImportResult,
    ) : ModelImportResult
}

interface ModelImportService {
    suspend fun import(
        sourceUri: String,
        onProgress: suspend (ModelImportProgress) -> Unit,
    ): ModelImportResult
}
