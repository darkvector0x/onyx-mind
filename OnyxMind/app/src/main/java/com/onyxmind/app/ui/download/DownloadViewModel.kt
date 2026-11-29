package com.onyxmind.app.ui.download

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.onyxmind.app.domain.model.CatalogModel
import com.onyxmind.app.domain.model.DownloadRepository
import com.onyxmind.app.domain.model.DownloadStartResult
import com.onyxmind.app.domain.model.ModelCatalog
import com.onyxmind.app.domain.model.ModelDownload
import com.onyxmind.app.domain.model.ModelRepository
import com.onyxmind.app.domain.model.StorageCheckResult
import com.onyxmind.app.ui.navigation.OnyxRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class DownloadUiState(
    val model: CatalogModel?,
    val download: ModelDownload? = null,
    val locallyAvailable: Boolean = false,
    val sourceAvailable: Boolean = false,
    val storageCheck: StorageCheckResult = StorageCheckResult(sourceAvailable = false),
)

class DownloadViewModel(
    savedStateHandle: SavedStateHandle,
    private val downloadRepository: DownloadRepository,
    private val modelRepository: ModelRepository,
) : ViewModel() {
    private val modelId: String = checkNotNull(savedStateHandle[OnyxRoute.Download.MODEL_ID])

    private val _uiState = MutableStateFlow(
        DownloadUiState(
            model = ModelCatalog.findById(modelId),
            sourceAvailable = modelId in downloadRepository.downloadableModelIds,
            storageCheck = StorageCheckResult(
                sourceAvailable = modelId in downloadRepository.downloadableModelIds,
            ),
        ),
    )
    val uiState: StateFlow<DownloadUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                downloadRepository.observeDownload(modelId),
                modelRepository.state,
            ) { download, models ->
                Pair(download, modelId in models.downloadedModelIds)
            }.collect { (download, locallyAvailable) ->
                _uiState.value = _uiState.value.copy(
                    download = download,
                    locallyAvailable = locallyAvailable,
                )
            }
        }
        viewModelScope.launch { refreshStorage() }
    }

    suspend fun startDownload(): DownloadStartResult {
        val result = downloadRepository.startDownload(modelId)
        if (result != DownloadStartResult.Scheduled) refreshStorage()
        return result
    }

    suspend fun cancelDownload() {
        downloadRepository.cancelDownload(modelId)
        refreshStorage()
    }

    private suspend fun refreshStorage() {
        val storage = downloadRepository.checkStorage(modelId)
        _uiState.value = _uiState.value.copy(storageCheck = storage)
    }
}
