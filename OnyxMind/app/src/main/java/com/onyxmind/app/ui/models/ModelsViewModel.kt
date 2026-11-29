package com.onyxmind.app.ui.models

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.onyxmind.app.domain.model.CatalogModel
import com.onyxmind.app.domain.model.DownloadRepository
import com.onyxmind.app.domain.model.ImportedModel
import com.onyxmind.app.domain.model.ModelCatalog
import com.onyxmind.app.domain.model.ModelDownload
import com.onyxmind.app.domain.model.ModelImportProgress
import com.onyxmind.app.domain.model.ModelImportResult
import com.onyxmind.app.domain.model.ModelImportService
import com.onyxmind.app.domain.model.ModelRepository
import com.onyxmind.app.domain.model.ModelSelectionResult
import com.onyxmind.app.domain.model.ModelTag
import com.onyxmind.app.domain.resources.RamPreflight
import com.onyxmind.app.domain.resources.RamPreflightResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ModelFilter {
    All,
    Recommended,
    Small,
    Fast,
    Downloaded,
}

data class ModelsUiState(
    val filter: ModelFilter = ModelFilter.All,
    val activeModelId: String? = null,
    val downloadedModelIds: Set<String> = emptySet(),
    val downloadableModelIds: Set<String> = emptySet(),
    val activeDownload: ModelDownload? = null,
    val importedModels: List<ImportedModel> = emptyList(),
    val isImporting: Boolean = false,
    val importProgress: ModelImportProgress? = null,
) {
    val visibleModels: List<CatalogModel>
        get() = ModelCatalog.models.filter { model ->
            when (filter) {
                ModelFilter.All -> true
                ModelFilter.Recommended -> model.recommended
                ModelFilter.Small -> ModelTag.Small in model.tags
                ModelFilter.Fast -> ModelTag.Fast in model.tags
                ModelFilter.Downloaded -> model.id in downloadedModelIds
            }
        }

    val visibleImportedModels: List<ImportedModel>
        get() = when (filter) {
            ModelFilter.All, ModelFilter.Downloaded -> importedModels
            else -> emptyList()
        }
}

class ModelsViewModel(
    private val repository: ModelRepository,
    private val downloadRepository: DownloadRepository,
    private val modelImporter: ModelImportService,
    private val ramPreflight: RamPreflight,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        ModelsUiState(downloadableModelIds = downloadRepository.downloadableModelIds),
    )
    val uiState: StateFlow<ModelsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.state.collect { repositoryState ->
                _uiState.update {
                    it.copy(
                        activeModelId = repositoryState.activeModelId,
                        downloadedModelIds = repositoryState.downloadedModelIds,
                        importedModels = repositoryState.importedModels,
                    )
                }
            }
        }
        viewModelScope.launch {
            downloadRepository.observeActiveDownload().collect { activeDownload ->
                _uiState.update { it.copy(activeDownload = activeDownload) }
            }
        }
    }

    fun selectFilter(filter: ModelFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    suspend fun selectActiveModel(modelId: String): ModelSelectionResult =
        repository.selectActiveModel(modelId)

    suspend fun importModel(sourceUri: String): ModelImportResult {
        if (_uiState.value.isImporting) return ModelImportResult.AlreadyRunning
        _uiState.update { it.copy(isImporting = true, importProgress = null) }
        return try {
            modelImporter.import(sourceUri) { progress ->
                _uiState.update { it.copy(importProgress = progress) }
            }
        } finally {
            _uiState.update { it.copy(isImporting = false) }
        }
    }

    suspend fun checkRam(modelId: String? = null): RamPreflightResult =
        ramPreflight.check(modelId ?: _uiState.value.activeModelId)
}
