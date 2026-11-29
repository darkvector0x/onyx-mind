package com.onyxmind.app.data.models

import com.onyxmind.app.data.settings.ModelSelectionStore
import com.onyxmind.app.domain.model.ModelCatalog
import com.onyxmind.app.domain.model.ModelRepository
import com.onyxmind.app.domain.model.ModelRepositoryState
import com.onyxmind.app.domain.model.ModelSelectionResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DefaultModelRepository(
    applicationScope: CoroutineScope,
    private val selectionStore: ModelSelectionStore,
    private val fileStorage: ModelFileStorage,
) : ModelRepository {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(ModelRepositoryState())
    override val state: StateFlow<ModelRepositoryState> = _state.asStateFlow()

    init {
        applicationScope.launch {
            selectionStore.activeModelId.collect { selectedModelId ->
                reconcile(selectedModelId)
            }
        }
    }

    override suspend fun refresh() {
        reconcile(selectionStore.activeModelId.first())
    }

    override suspend fun selectActiveModel(modelId: String): ModelSelectionResult {
        if (ModelCatalog.findById(modelId) == null && !modelId.startsWith("import_")) {
            return ModelSelectionResult.UnknownModel
        }
        if (!fileStorage.isModelAvailable(modelId)) return ModelSelectionResult.NotAvailable

        selectionStore.setActiveModelId(modelId)
        _state.value = _state.value.copy(
            activeModelId = modelId,
            downloadedModelIds = _state.value.downloadedModelIds + modelId,
        )
        return ModelSelectionResult.Selected
    }

    private suspend fun reconcile(selectedModelId: String?) {
        mutex.withLock {
            val importedModels = fileStorage.availableImportedModels()
            val downloadedModelIds = fileStorage.availableCatalogModelIds() +
                importedModels.mapTo(mutableSetOf()) { it.id }
            val validSelection = selectedModelId?.takeIf(downloadedModelIds::contains)
            if (selectedModelId != null && validSelection == null) {
                selectionStore.clearActiveModelId()
            }
            _state.value = ModelRepositoryState(
                activeModelId = validSelection,
                downloadedModelIds = downloadedModelIds,
                importedModels = importedModels,
            )
        }
    }
}
