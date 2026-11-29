package com.onyxmind.app

import com.onyxmind.app.domain.model.DownloadRepository
import com.onyxmind.app.domain.model.DownloadStartResult
import com.onyxmind.app.domain.model.ImportedModel
import com.onyxmind.app.domain.model.ModelDownload
import com.onyxmind.app.domain.model.ModelImportProgress
import com.onyxmind.app.domain.model.ModelImportResult
import com.onyxmind.app.domain.model.ModelImportService
import com.onyxmind.app.domain.model.ModelRepository
import com.onyxmind.app.domain.model.ModelRepositoryState
import com.onyxmind.app.domain.model.ModelSelectionResult
import com.onyxmind.app.domain.model.StorageCheckResult
import com.onyxmind.app.domain.resources.RamPreflight
import com.onyxmind.app.domain.resources.RamPreflightResult
import com.onyxmind.app.domain.resources.RamPreflightStatus
import com.onyxmind.app.ui.models.ModelFilter
import com.onyxmind.app.ui.models.ModelsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ModelsViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun allModelsAreVisibleInitiallyWithoutAnActiveModel() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.visibleModels.size)
        assertEquals(null, viewModel.uiState.value.activeModelId)
        assertTrue(viewModel.uiState.value.downloadedModelIds.isEmpty())
    }

    @Test
    fun filtersMatchTheApprovedCatalogRules() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.selectFilter(ModelFilter.Recommended)
        assertEquals(
            listOf("qwen25_15b_q4km", "huihui_qwen3_4b_q4km"),
            viewModel.uiState.value.visibleModels.map { it.id },
        )

        viewModel.selectFilter(ModelFilter.Small)
        assertEquals(listOf("qwen25_15b_q4km"), viewModel.uiState.value.visibleModels.map { it.id })

        viewModel.selectFilter(ModelFilter.Fast)
        assertEquals(
            listOf("qwen25_15b_q4km", "huihui_qwen3_4b_q4km"),
            viewModel.uiState.value.visibleModels.map { it.id },
        )

        viewModel.selectFilter(ModelFilter.Downloaded)
        assertTrue(viewModel.uiState.value.visibleModels.isEmpty())
    }

    @Test
    fun onlyAnAvailableModelCanBeSelected() = runTest(dispatcher) {
        val repository = FakeModelRepository(
            ModelRepositoryState(downloadedModelIds = setOf("qwen25_15b_q4km")),
        )
        val viewModel = createViewModel(repository = repository)
        advanceUntilIdle()

        assertEquals(
            ModelSelectionResult.Selected,
            viewModel.selectActiveModel("qwen25_15b_q4km"),
        )
        assertEquals(
            ModelSelectionResult.NotAvailable,
            viewModel.selectActiveModel("huihui_qwen3_4b_q4km"),
        )
        assertEquals(ModelSelectionResult.UnknownModel, viewModel.selectActiveModel("unknown"))
        advanceUntilIdle()

        assertEquals("qwen25_15b_q4km", viewModel.uiState.value.activeModelId)
        viewModel.selectFilter(ModelFilter.Downloaded)
        assertEquals(1, viewModel.uiState.value.visibleModels.size)
    }

    @Test
    fun importedModelsAreVisibleOnlyInAllAndDownloaded() = runTest(dispatcher) {
        val imported = ImportedModel(
            id = "import_${"1".repeat(64)}",
            fileName = "local.gguf",
            sizeBytes = 24L,
            sha256 = "1".repeat(64),
        )
        val repository = FakeModelRepository(
            ModelRepositoryState(
                downloadedModelIds = setOf(imported.id),
                importedModels = listOf(imported),
            ),
        )
        val viewModel = createViewModel(repository = repository)
        advanceUntilIdle()

        assertEquals(listOf(imported), viewModel.uiState.value.visibleImportedModels)
        viewModel.selectFilter(ModelFilter.Downloaded)
        assertEquals(listOf(imported), viewModel.uiState.value.visibleImportedModels)
        viewModel.selectFilter(ModelFilter.Small)
        assertTrue(viewModel.uiState.value.visibleImportedModels.isEmpty())

        assertEquals(ModelSelectionResult.Selected, viewModel.selectActiveModel(imported.id))
    }

    @Test
    fun importPublishesRealProgressAndClearsRunningState() = runTest(dispatcher) {
        val result = ModelImportResult.Imported("import_1", "local.gguf", false)
        val importer = FakeModelImportService(result)
        val viewModel = createViewModel(modelImporter = importer)
        advanceUntilIdle()

        assertEquals(result, viewModel.importModel("content://test/local.gguf"))
        assertEquals("content://test/local.gguf", importer.sourceUri)
        assertEquals(ModelImportProgress("local.gguf", 24L, 24L), viewModel.uiState.value.importProgress)
        assertFalse(viewModel.uiState.value.isImporting)
    }

    @Test
    fun ramCheckDefaultsToTheActiveModel() = runTest(dispatcher) {
        val repository = FakeModelRepository(
            ModelRepositoryState(
                activeModelId = "qwen25_15b_q4km",
                downloadedModelIds = setOf("qwen25_15b_q4km"),
            ),
        )
        val ramPreflight = FakeRamPreflight()
        val viewModel = createViewModel(repository = repository, ramPreflight = ramPreflight)
        advanceUntilIdle()

        val result = viewModel.checkRam()

        assertEquals("qwen25_15b_q4km", ramPreflight.requestedModelId)
        assertEquals(RamPreflightStatus.Unverified, result.status)
    }

    private fun createViewModel(
        repository: ModelRepository = FakeModelRepository(),
        modelImporter: ModelImportService = FakeModelImportService(ModelImportResult.Failed),
        ramPreflight: RamPreflight = FakeRamPreflight(),
    ) = ModelsViewModel(
        repository = repository,
        downloadRepository = FakeDownloadRepository(),
        modelImporter = modelImporter,
        ramPreflight = ramPreflight,
    )

    private class FakeModelRepository(
        initialState: ModelRepositoryState = ModelRepositoryState(),
    ) : ModelRepository {
        private val mutableState = MutableStateFlow(initialState)
        override val state: StateFlow<ModelRepositoryState> = mutableState.asStateFlow()

        override suspend fun refresh() = Unit

        override suspend fun selectActiveModel(modelId: String): ModelSelectionResult {
            val catalogIds = setOf(
                "qwen25_15b_q4km",
                "huihui_qwen3_4b_q4km",
                "qwen_sealion_4b_vl_q4km",
            )
            val knownIds = catalogIds + state.value.importedModels.map { it.id }
            if (modelId !in knownIds) return ModelSelectionResult.UnknownModel
            if (modelId !in state.value.downloadedModelIds) return ModelSelectionResult.NotAvailable
            mutableState.value = state.value.copy(activeModelId = modelId)
            return ModelSelectionResult.Selected
        }
    }

    private class FakeDownloadRepository : DownloadRepository {
        override val downloadableModelIds = setOf(
            "qwen25_15b_q4km",
            "huihui_qwen3_4b_q4km",
            "qwen_sealion_4b_vl_q4km",
        )

        override fun observeDownload(modelId: String): Flow<ModelDownload?> = flowOf(null)
        override fun observeActiveDownload(): Flow<ModelDownload?> = flowOf(null)
        override suspend fun checkStorage(modelId: String) = StorageCheckResult(sourceAvailable = true)
        override suspend fun startDownload(modelId: String): DownloadStartResult =
            DownloadStartResult.Scheduled
        override suspend fun cancelDownload(modelId: String) = Unit
    }

    private class FakeModelImportService(
        private val result: ModelImportResult,
    ) : ModelImportService {
        var sourceUri: String? = null

        override suspend fun import(
            sourceUri: String,
            onProgress: suspend (ModelImportProgress) -> Unit,
        ): ModelImportResult {
            this.sourceUri = sourceUri
            onProgress(ModelImportProgress("local.gguf", 0L, 24L))
            onProgress(ModelImportProgress("local.gguf", 24L, 24L))
            return result
        }
    }

    private class FakeRamPreflight : RamPreflight {
        var requestedModelId: String? = null

        override suspend fun check(modelId: String?): RamPreflightResult {
            requestedModelId = modelId
            return RamPreflightResult(RamPreflightStatus.Unverified)
        }
    }
}
