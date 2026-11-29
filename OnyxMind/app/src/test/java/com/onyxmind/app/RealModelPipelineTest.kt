package com.onyxmind.app

import com.onyxmind.app.data.inference.LlamaJniBridge
import com.onyxmind.app.data.inference.ModelRuntimeManager
import com.onyxmind.app.domain.inference.AvailableModelFileResolver
import com.onyxmind.app.domain.inference.GenerationEvent
import com.onyxmind.app.domain.inference.GenerationRequest
import com.onyxmind.app.domain.inference.ModelRuntimeResult
import com.onyxmind.app.domain.inference.ModelRuntimeStatus
import com.onyxmind.app.domain.inference.NativeGenerationStep
import com.onyxmind.app.domain.inference.NativeModelRuntime
import com.onyxmind.app.domain.model.ModelRepository
import com.onyxmind.app.domain.model.ModelRepositoryState
import com.onyxmind.app.domain.model.ModelSelectionResult
import com.onyxmind.app.domain.resources.RamPreflight
import com.onyxmind.app.domain.resources.RamPreflightResult
import com.onyxmind.app.domain.resources.RamPreflightStatus
import com.onyxmind.app.ui.chat.ChatRole
import com.onyxmind.app.ui.chat.ChatViewModel
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test

/**
 * Opt-in host integration test for a real GGUF file and the production JNI/runtime/chat path.
 * Run with -Donyxmind.test.model=/absolute/path/to/model.gguf and the host library on java.library.path.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RealModelPipelineTest {
    @Test
    fun realGgufLoadsStreamsUsesHistoryTruncatesContextAndStops() {
        val modelPath = System.getProperty("onyxmind.test.model")
        Assume.assumeTrue("No real GGUF integration model configured", !modelPath.isNullOrBlank())

        val mainDispatcher = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "OnyxMind-Real-Test-Main")
        }.asCoroutineDispatcher()
        val nativeDispatcher = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "OnyxMind-Real-Test-Native")
        }.asCoroutineDispatcher()
        val stopDispatcher = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "OnyxMind-Real-Test-Stop")
        }.asCoroutineDispatcher()

        Dispatchers.setMain(mainDispatcher)
        try {
            runBlocking {
                verifyRealPipeline(File(modelPath!!), nativeDispatcher, stopDispatcher)
            }
        } finally {
            Dispatchers.resetMain()
            mainDispatcher.close()
            nativeDispatcher.close()
            stopDispatcher.close()
        }
    }

    private suspend fun verifyRealPipeline(
        modelFile: File,
        nativeDispatcher: kotlinx.coroutines.CoroutineDispatcher,
        stopDispatcher: kotlinx.coroutines.CoroutineDispatcher,
    ) {
        assertTrue("Configured GGUF file is missing", modelFile.isFile)
        assertTrue("Configured GGUF file is empty", modelFile.length() > 0L)

        val repository = RealTestModelRepository()
        val recordingNative = RecordingNativeRuntime(LlamaJniBridge)
        val runtime = ModelRuntimeManager(
            modelRepository = repository,
            modelFileResolver = object : AvailableModelFileResolver {
                override fun resolve(modelId: String): File? =
                    modelFile.takeIf { modelId == MODEL_ID }
            },
            ramPreflight = object : RamPreflight {
                override suspend fun check(modelId: String?): RamPreflightResult =
                    RamPreflightResult(RamPreflightStatus.Unverified, modelFileBytes = modelFile.length())
            },
            nativeRuntime = recordingNative,
            nativeDispatcher = nativeDispatcher,
            stopDispatcher = stopDispatcher,
        )

        try {
            assertTrue(LlamaJniBridge.selfTest().contains("scope=library-linkage-only"))
            assertEquals(
                ModelRuntimeResult.Ready(MODEL_ID, reused = false),
                runtime.load(MODEL_ID),
            )
            val directEvents = runtime.generate(
                GenerationRequest(
                    systemPrompt = "Answer briefly in German.",
                    userMessage = "Was ist zwei plus zwei?",
                    contextLength = 512,
                    maxTokens = 12,
                    temperature = 0.0f,
                    topP = 1.0f,
                    seed = 1L,
                ),
            ).toList()
            val streamedDirectText = directEvents.filterIsInstance<GenerationEvent.Text>()
                .joinToString(separator = "") { it.text }
            val completed = directEvents.filterIsInstance<GenerationEvent.Completed>().single()
            assertTrue("Real model emitted no text", streamedDirectText.isNotBlank())
            assertEquals(streamedDirectText, completed.response)
            assertEquals(ModelRuntimeStatus.Ready, runtime.state.value.status)

            val viewModel = ChatViewModel(
                modelRepository = repository,
                modelRuntime = runtime,
                chatRepository = inMemoryChatRepository(),
                settingsRepository = InMemorySettingsRepository(),
                streamingIntervalMillis = 1L,
            )
            val firstPartial = sendAndStopAfterVisibleText(viewModel, assistantIndex = 1, "Nenne drei Farben.")
            assertTrue(firstPartial.isNotBlank())
            assertEquals(ModelRuntimeStatus.Ready, runtime.state.value.status)

            val secondPartial = sendAndStopAfterVisibleText(
                viewModel,
                assistantIndex = 3,
                "Nenne anschließend eine Zahl.",
            )
            assertTrue(secondPartial.isNotBlank())
            val chatRequest = recordingNative.requests.last()
            assertEquals("Nenne anschließend eine Zahl.", chatRequest.userMessage)
            assertEquals(listOf("Nenne drei Farben.", firstPartial), chatRequest.history.map { it.content })
            assertTrue(chatRequest.contextLength >= chatRequest.maxTokens)

            val longHistory = buildList {
                repeat(24) { index ->
                    add(
                        com.onyxmind.app.domain.inference.ChatMessage(
                            role = com.onyxmind.app.domain.inference.ChatRole.User,
                            content = "Frage $index: " + "lokale Verlaufsinformation ".repeat(12),
                        ),
                    )
                    add(
                        com.onyxmind.app.domain.inference.ChatMessage(
                            role = com.onyxmind.app.domain.inference.ChatRole.Assistant,
                            content = "Antwort $index: " + "frühere Modellantwort ".repeat(12),
                        ),
                    )
                }
            }
            val truncatedEvents = runtime.generate(
                GenerationRequest(
                    systemPrompt = "Answer briefly in German.",
                    history = longHistory,
                    userMessage = "Sage nur OK.",
                    contextLength = 256,
                    maxTokens = 4,
                    temperature = 0.0f,
                    topP = 1.0f,
                    seed = 2L,
                ),
            ).toList()
            val truncation = truncatedEvents.filterIsInstance<GenerationEvent.HistoryTruncated>().single()
            assertTrue("Context overflow did not remove old history", truncation.removedMessages > 0)
            assertTrue(truncatedEvents.any { it is GenerationEvent.Completed })
            assertEquals(ModelRuntimeStatus.Ready, runtime.state.value.status)

            repeat(RELOAD_CYCLES) {
                assertEquals(ModelRuntimeResult.Unloaded(MODEL_ID), runtime.unload())
                assertEquals(ModelRuntimeStatus.NotLoaded, runtime.state.value.status)
                assertEquals(
                    ModelRuntimeResult.Ready(MODEL_ID, reused = false),
                    runtime.load(MODEL_ID),
                )
            }

            println("REAL_MODEL_DIRECT_RESPONSE=${completed.response}")
            println("REAL_MODEL_CHAT_PARTIAL_1=$firstPartial")
            println("REAL_MODEL_CHAT_PARTIAL_2=$secondPartial")
            println("REAL_MODEL_REMOVED_HISTORY=${truncation.removedMessages}")
            println("REAL_MODEL_RELOAD_CYCLES=$RELOAD_CYCLES")
            println("REAL_MODEL_PIPELINE=passed")
        } finally {
            if (runtime.state.value.status != ModelRuntimeStatus.NotLoaded) {
                runtime.stopGeneration()
                runtime.unload()
            }
            assertEquals(ModelRuntimeStatus.NotLoaded, runtime.state.value.status)
        }
    }

    private suspend fun sendAndStopAfterVisibleText(
        viewModel: ChatViewModel,
        assistantIndex: Int,
        text: String,
    ): String {
        viewModel.uiState.first { !it.isRestoring }
        viewModel.updateInput(text)
        viewModel.sendMessage()
        withTimeout(GENERATION_TIMEOUT_MS) {
            viewModel.uiState.first { state ->
                state.isGenerating &&
                    state.messages.getOrNull(assistantIndex)?.role == ChatRole.Assistant &&
                    state.messages[assistantIndex].text.isNotBlank()
            }
        }
        viewModel.stopGeneration()
        val stoppedState = withTimeout(STOP_TIMEOUT_MS) {
            viewModel.uiState.first { state ->
                !state.isGenerating && state.messages.getOrNull(assistantIndex) != null
            }
        }
        val partial = stoppedState.messages[assistantIndex].text
        assertFalse(stoppedState.isStopping)
        delay(150L)
        assertEquals("A stopped generation emitted more visible text", partial, viewModel.uiState.value.messages[assistantIndex].text)
        return partial
    }

    private class RealTestModelRepository : ModelRepository {
        override val state = kotlinx.coroutines.flow.MutableStateFlow(
            ModelRepositoryState(activeModelId = MODEL_ID, downloadedModelIds = setOf(MODEL_ID)),
        )

        override suspend fun refresh() = Unit

        override suspend fun selectActiveModel(modelId: String): ModelSelectionResult =
            ModelSelectionResult.Selected
    }

    private class RecordingNativeRuntime(
        private val delegate: NativeModelRuntime,
    ) : NativeModelRuntime {
        val requests = mutableListOf<GenerationRequest>()

        override fun loadModel(path: String): Long = delegate.loadModel(path)

        override fun unloadModel(handle: Long): Boolean = delegate.unloadModel(handle)

        override fun startGeneration(handle: Long, generationId: Long, request: GenerationRequest): Int {
            requests += request
            return delegate.startGeneration(handle, generationId, request)
        }

        override fun nextGeneration(handle: Long, generationId: Long): NativeGenerationStep =
            delegate.nextGeneration(handle, generationId)

        override fun stopGeneration(handle: Long, generationId: Long): Boolean =
            delegate.stopGeneration(handle, generationId)

        override fun finishGeneration(handle: Long, generationId: Long): Boolean =
            delegate.finishGeneration(handle, generationId)
    }

    companion object {
        private const val MODEL_ID = "qwen25_15b_q4km"
        private const val GENERATION_TIMEOUT_MS = 180_000L
        private const val STOP_TIMEOUT_MS = 30_000L
        private const val RELOAD_CYCLES = 2
    }
}
