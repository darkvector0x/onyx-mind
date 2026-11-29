package com.onyxmind.app.domain.model

import kotlinx.coroutines.flow.StateFlow

data class ImportedModel(
    val id: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
)

data class ModelRepositoryState(
    val activeModelId: String? = null,
    val downloadedModelIds: Set<String> = emptySet(),
    val importedModels: List<ImportedModel> = emptyList(),
)

enum class ModelSelectionResult {
    Selected,
    UnknownModel,
    NotAvailable,
}

interface ModelRepository {
    val state: StateFlow<ModelRepositoryState>

    suspend fun refresh()

    suspend fun selectActiveModel(modelId: String): ModelSelectionResult
}
