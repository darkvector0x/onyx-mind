package com.onyxmind.app

import com.onyxmind.app.domain.inference.GenerationRequest
import com.onyxmind.app.domain.inference.GenerationEvent
import com.onyxmind.app.domain.inference.ModelRuntime
import com.onyxmind.app.domain.inference.ModelRuntimeError
import com.onyxmind.app.domain.inference.ModelRuntimeResult
import com.onyxmind.app.domain.inference.ModelRuntimeState
import com.onyxmind.app.domain.inference.ModelRuntimeStatus
import com.onyxmind.app.domain.model.ModelRepository
import com.onyxmind.app.domain.model.ModelRepositoryState
import com.onyxmind.app.domain.model.ModelSelectionResult
import com.onyxmind.app.domain.settings.AppSettings
import com.onyxmind.app.domain.settings.AutoLoadController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoLoadControllerTest {
    @Test
    fun enabledSettingLoadsTheLastSelectedModelOnlyOnce() = runTest {
        val settings = InMemorySettingsRepository(AppSettings(autoLoad = true))
        val models = RecordingModelRepository(ModelRepositoryState(activeModelId = MODEL_ID))
        val runtime = RecordingModelRuntime()
        val controller = AutoLoadController(settings, models, runtime)

        val first = controller.loadOnVisibleStart()
        val second = controller.loadOnVisibleStart()

        assertEquals(ModelRuntimeResult.Ready(MODEL_ID, reused = false), first)
        assertNull(second)
        assertEquals(listOf(MODEL_ID), runtime.loadModelIds)
        assertEquals(1, models.refreshCount)
    }

    @Test
    fun disabledSettingOrMissingSelectionDoesNotLoad() = runTest {
        val disabledRuntime = RecordingModelRuntime()
        val disabled = AutoLoadController(
            InMemorySettingsRepository(AppSettings(autoLoad = false)),
            RecordingModelRepository(ModelRepositoryState(activeModelId = MODEL_ID)),
            disabledRuntime,
        )
        assertNull(disabled.loadOnVisibleStart())
        assertTrue(disabledRuntime.loadModelIds.isEmpty())

        val noSelectionRuntime = RecordingModelRuntime()
        val noSelection = AutoLoadController(
            InMemorySettingsRepository(AppSettings(autoLoad = true)),
            RecordingModelRepository(ModelRepositoryState()),
            noSelectionRuntime,
        )
        assertNull(noSelection.loadOnVisibleStart())
        assertTrue(noSelectionRuntime.loadModelIds.isEmpty())
    }

    @Test
    fun anExistingRuntimeOperationIsNotInterruptedOrRetried() = runTest {
        val runtime = RecordingModelRuntime(
            initialState = ModelRuntimeState(
                status = ModelRuntimeStatus.Generating,
                modelId = MODEL_ID,
            ),
        )
        val controller = AutoLoadController(
            InMemorySettingsRepository(AppSettings(autoLoad = true)),
            RecordingModelRepository(ModelRepositoryState(activeModelId = MODEL_ID)),
            runtime,
        )

        assertNull(controller.loadOnVisibleStart())
        assertNull(controller.loadOnVisibleStart())
        assertTrue(runtime.loadModelIds.isEmpty())
    }

    @Test
    fun aLoadFailureIsReturnedWithoutAnAutomaticRetry() = runTest {
        val runtime = RecordingModelRuntime(
            loadResult = ModelRuntimeResult.Failure(ModelRuntimeError.InsufficientRam),
        )
        val controller = AutoLoadController(
            InMemorySettingsRepository(AppSettings(autoLoad = true)),
            RecordingModelRepository(ModelRepositoryState(activeModelId = MODEL_ID)),
            runtime,
        )

        assertEquals(
            ModelRuntimeResult.Failure(ModelRuntimeError.InsufficientRam),
            controller.loadOnVisibleStart(),
        )
        assertNull(controller.loadOnVisibleStart())
        assertEquals(listOf(MODEL_ID), runtime.loadModelIds)
    }

    private class RecordingModelRepository(initialState: ModelRepositoryState) : ModelRepository {
        override val state = MutableStateFlow(initialState)
        var refreshCount = 0

        override suspend fun refresh() {
            refreshCount++
        }

        override suspend fun selectActiveModel(modelId: String): ModelSelectionResult {
            state.value = state.value.copy(activeModelId = modelId)
            return ModelSelectionResult.Selected
        }
    }

    private class RecordingModelRuntime(
        initialState: ModelRuntimeState = ModelRuntimeState(),
        private val loadResult: ModelRuntimeResult? = null,
    ) : ModelRuntime {
        override val state = MutableStateFlow(initialState)
        val loadModelIds = mutableListOf<String?>()

        override suspend fun load(modelId: String?): ModelRuntimeResult {
            loadModelIds += modelId
            return loadResult ?: ModelRuntimeResult.Ready(requireNotNull(modelId), reused = false)
        }

        override fun generate(request: GenerationRequest): Flow<GenerationEvent> = emptyFlow()

        override suspend fun stopGeneration() = Unit

        override suspend fun unload(): ModelRuntimeResult =
            ModelRuntimeResult.Unloaded(state.value.modelId)
    }

    private companion object {
        const val MODEL_ID = "qwen25_15b_q4km"
    }
}
