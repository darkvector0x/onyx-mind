package com.onyxmind.app

import com.onyxmind.app.domain.chat.ChatMessageStatus
import com.onyxmind.app.domain.chat.ChatRepository
import com.onyxmind.app.domain.chat.ChatSnapshot
import com.onyxmind.app.domain.chat.ChatStatus
import com.onyxmind.app.domain.chat.GenerationSnapshot
import com.onyxmind.app.domain.inference.ChatRole as DomainChatRole
import com.onyxmind.app.domain.inference.GenerationEvent
import com.onyxmind.app.domain.inference.GenerationRequest
import com.onyxmind.app.domain.inference.ModelRuntime
import com.onyxmind.app.domain.inference.ModelRuntimeError
import com.onyxmind.app.domain.inference.ModelRuntimeResult
import com.onyxmind.app.domain.inference.ModelRuntimeState
import com.onyxmind.app.domain.inference.ModelRuntimeStatus
import com.onyxmind.app.domain.model.ImportedModel
import com.onyxmind.app.domain.model.ModelRepository
import com.onyxmind.app.domain.model.ModelRepositoryState
import com.onyxmind.app.domain.model.ModelSelectionResult
import com.onyxmind.app.domain.settings.AppSettings
import com.onyxmind.app.domain.settings.SettingsRepository
import com.onyxmind.app.ui.chat.ChatFeedback
import com.onyxmind.app.ui.chat.ChatFeedbackType
import com.onyxmind.app.ui.chat.ChatRole
import com.onyxmind.app.ui.chat.ChatViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun firstLaunchHasNoActiveModelOrMessages() = runTest {
        val repository = FakeModelRepository()
        val viewModel = createViewModel(repository, FakeModelRuntime())
        advanceUntilIdle()

        assertEquals(null, viewModel.uiState.value.activeModelName)
        assertTrue(viewModel.uiState.value.messages.isEmpty())
        assertFalse(viewModel.uiState.value.isGenerating)
    }

    @Test
    fun historyAndInputHaveRealUiState() = runTest {
        val viewModel = createViewModel(FakeModelRepository(), FakeModelRuntime())
        advanceUntilIdle()

        viewModel.updateInput("Hallo")
        viewModel.openHistory()
        assertEquals("Hallo", viewModel.uiState.value.input)
        assertTrue(viewModel.uiState.value.isHistoryOpen)

        viewModel.closeHistory()
        assertFalse(viewModel.uiState.value.isHistoryOpen)
        assertTrue(viewModel.startNewChat())
        assertEquals("", viewModel.uiState.value.input)
        assertFalse(viewModel.startNewChat())
    }

    @Test
    fun activeCatalogAndImportedModelsProvideDisplayNames() = runTest {
        val repository = FakeModelRepository(
            ModelRepositoryState(
                activeModelId = "import_local",
                importedModels = listOf(ImportedModel("import_local", "lokal.gguf", 10L, "ab")),
            ),
        )
        val viewModel = createViewModel(repository, FakeModelRuntime())
        advanceUntilIdle()
        assertEquals("lokal.gguf", viewModel.uiState.value.activeModelName)

        repository.mutableState.value = ModelRepositoryState(
            activeModelId = "qwen25_15b_q4km",
            downloadedModelIds = setOf("qwen25_15b_q4km"),
        )
        advanceUntilIdle()
        assertEquals("Qwen2.5-1.5B Instruct Abliterated", viewModel.uiState.value.activeModelName)
    }

    @Test
    fun runtimeStatusAndStartedGenerationAreExposedToTheUi() = runTest {
        val runtime = FakeModelRuntime()
        val viewModel = createViewModel(FakeModelRepository(availableCatalogState()), runtime)
        advanceUntilIdle()
        assertEquals("qwen25_15b_q4km", viewModel.uiState.value.activeModelId)
        assertEquals(ModelRuntimeStatus.NotLoaded, viewModel.uiState.value.runtimeStatus)

        runtime.state.value = ModelRuntimeState(
            status = ModelRuntimeStatus.Ready,
            modelId = "qwen25_15b_q4km",
        )
        advanceUntilIdle()
        assertEquals(ModelRuntimeStatus.Ready, viewModel.uiState.value.runtimeStatus)
        assertEquals("qwen25_15b_q4km", viewModel.uiState.value.runtimeModelId)

        viewModel.updateInput("Status")
        viewModel.sendMessage()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.hasStartedGeneration)
        runtime.emit(GenerationEvent.Started(31L))
        runCurrent()
        assertTrue(viewModel.uiState.value.hasStartedGeneration)
        runtime.emit(GenerationEvent.Completed(31L, "Fertig"))
        runtime.closeGeneration()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.hasStartedGeneration)

        runtime.state.value = ModelRuntimeState(
            status = ModelRuntimeStatus.Error,
            modelId = "qwen25_15b_q4km",
            error = ModelRuntimeError.GenerationFailed,
        )
        advanceUntilIdle()
        assertEquals(ModelRuntimeStatus.Error, viewModel.uiState.value.runtimeStatus)
    }

    @Test
    fun sendLoadsModelAndPassesHistoryAndGenerationDefaults() = runTest {
        val repository = FakeModelRepository(availableCatalogState())
        val runtime = FakeModelRuntime()
        val viewModel = createViewModel(repository, runtime)
        advanceUntilIdle()

        viewModel.updateInput("Erste Frage")
        viewModel.sendMessage()
        advanceUntilIdle()
        assertEquals(listOf("qwen25_15b_q4km"), runtime.loadModelIds)
        assertEquals("Erste Frage", runtime.requests.single().userMessage)
        runtime.emit(GenerationEvent.Started(1L))
        runtime.emit(GenerationEvent.Completed(1L, "Erste Antwort"))
        runtime.closeGeneration()
        advanceUntilIdle()

        viewModel.updateInput("Zweite Frage")
        viewModel.sendMessage()
        advanceUntilIdle()
        val secondRequest = runtime.requests[1]
        assertEquals(
            listOf(DomainChatRole.User, DomainChatRole.Assistant),
            secondRequest.history.map { it.role },
        )
        assertEquals(listOf("Erste Frage", "Erste Antwort"), secondRequest.history.map { it.content })
        assertEquals(4096, secondRequest.contextLength)
        assertEquals(1024, secondRequest.maxTokens)
        assertEquals(0.7f, secondRequest.temperature)
        assertEquals(0.9f, secondRequest.topP)
        assertTrue(secondRequest.systemPrompt?.isNotBlank() == true)
        assertEquals(2, runtime.loadModelIds.size)
    }

    @Test
    fun streamingIsLosslesslyBatchedAtShortIntervals() = runTest {
        val runtime = FakeModelRuntime()
        val viewModel = createViewModel(FakeModelRepository(availableCatalogState()), runtime)
        advanceUntilIdle()
        viewModel.updateInput("Hallo")
        viewModel.sendMessage()
        advanceUntilIdle()
        runtime.emit(GenerationEvent.Started(7L))
        runtime.emit(GenerationEvent.Text(7L, "A"))
        runCurrent()
        assertEquals("", viewModel.uiState.value.messages.last().text)

        advanceTimeBy(20L)
        runtime.emit(GenerationEvent.Text(7L, "B"))
        runCurrent()
        assertEquals("", viewModel.uiState.value.messages.last().text)
        advanceTimeBy(29L)
        runCurrent()
        assertEquals("", viewModel.uiState.value.messages.last().text)

        advanceTimeBy(1L)
        runCurrent()
        assertEquals("AB", viewModel.uiState.value.messages.last().text)
        runtime.emit(GenerationEvent.Completed(7L, "ABC"))
        runtime.closeGeneration()
        advanceUntilIdle()
        assertEquals("ABC", viewModel.uiState.value.messages.last().text)
        assertFalse(viewModel.uiState.value.isGenerating)
    }

    @Test
    fun loadFailureKeepsUserMessageAndDoesNotGenerate() = runTest {
        val runtime = FakeModelRuntime(loadResult = ModelRuntimeResult.Failure(ModelRuntimeError.InsufficientRam))
        val viewModel = createViewModel(FakeModelRepository(availableCatalogState()), runtime)
        val feedback = collectFeedback(viewModel)
        advanceUntilIdle()
        viewModel.updateInput("Hallo")
        viewModel.sendMessage()
        advanceUntilIdle()

        assertTrue(runtime.requests.isEmpty())
        assertEquals(1, viewModel.uiState.value.messages.size)
        assertEquals(ChatRole.User, viewModel.uiState.value.messages.single().role)
        assertFalse(viewModel.uiState.value.isGenerating)
        assertEquals(ChatFeedbackType.InsufficientRam, feedback.single().type)
    }

    @Test
    fun generationFailureKeepsPartialResponse() = runTest {
        val runtime = FakeModelRuntime()
        val chats = inMemoryChatRepository()
        val viewModel = createViewModel(FakeModelRepository(availableCatalogState()), runtime, chats)
        val feedback = collectFeedback(viewModel)
        advanceUntilIdle()
        viewModel.updateInput("Hallo")
        viewModel.sendMessage()
        advanceUntilIdle()
        val chatId = requireNotNull(viewModel.uiState.value.currentChatId)
        runtime.emit(GenerationEvent.Started(3L))
        runtime.emit(GenerationEvent.Text(3L, "Teil"))
        runtime.emit(GenerationEvent.Failed(3L, ModelRuntimeError.InvalidUtf8, "Teil"))
        runtime.closeGeneration()
        advanceUntilIdle()

        assertEquals("Teil", viewModel.uiState.value.messages.last().text)
        assertEquals(ChatMessageStatus.Failed, viewModel.uiState.value.messages.last().status)
        assertEquals(ChatMessageStatus.Failed, chats.getMessages(chatId).last().status)
        assertEquals(ModelRuntimeError.InvalidUtf8.name, chats.getMessages(chatId).last().errorCode)
        assertEquals("Teil", chats.getMessages(chatId).last().content)
        assertFalse(viewModel.uiState.value.isGenerating)
        assertEquals(ChatFeedbackType.GenerationFailed, feedback.single().type)
    }

    @Test
    fun stopRequestsNativeStopAndWaitsForTerminalEvent() = runTest {
        val runtime = FakeModelRuntime()
        val chats = inMemoryChatRepository()
        val viewModel = createViewModel(FakeModelRepository(availableCatalogState()), runtime, chats)
        val feedback = collectFeedback(viewModel)
        advanceUntilIdle()
        viewModel.updateInput("Hallo")
        viewModel.sendMessage()
        advanceUntilIdle()
        val chatId = requireNotNull(viewModel.uiState.value.currentChatId)
        runtime.emit(GenerationEvent.Started(4L))
        runCurrent()

        viewModel.stopGeneration()
        runCurrent()
        assertEquals(1, runtime.stopCalls)
        assertTrue(viewModel.uiState.value.isGenerating)
        assertTrue(viewModel.uiState.value.isStopping)
        assertEquals(ChatFeedbackType.StopRequested, feedback.single().type)

        runtime.emit(GenerationEvent.Stopped(4L, "Teilantwort"))
        runtime.closeGeneration()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isGenerating)
        assertFalse(viewModel.uiState.value.isStopping)
        assertEquals("Teilantwort", viewModel.uiState.value.messages.last().text)
        assertEquals(ChatMessageStatus.Stopped, viewModel.uiState.value.messages.last().status)
        assertEquals(ChatMessageStatus.Stopped, chats.getMessages(chatId).last().status)
        assertEquals("Teilantwort", chats.getMessages(chatId).last().content)
        assertEquals(ChatStatus.Stopped, chats.getChat(chatId)?.status)
        assertEquals(ChatFeedbackType.Stopped, feedback.last().type)
    }

    @Test
    fun stopDuringLoadCancelsBeforeGenerationStarts() = runTest {
        val runtime = FakeModelRuntime()
        runtime.pendingLoad = CompletableDeferred()
        val viewModel = createViewModel(FakeModelRepository(availableCatalogState()), runtime)
        advanceUntilIdle()
        viewModel.updateInput("Hallo")
        viewModel.sendMessage()
        runCurrent()

        viewModel.stopGeneration()
        advanceUntilIdle()
        assertEquals(1, runtime.stopCalls)
        assertTrue(runtime.requests.isEmpty())
        assertFalse(viewModel.uiState.value.isGenerating)
        assertEquals(1, viewModel.uiState.value.messages.size)
    }

    @Test
    fun historyTruncationIsReportedWithoutDeletingVisibleHistory() = runTest {
        val runtime = FakeModelRuntime()
        val viewModel = createViewModel(FakeModelRepository(availableCatalogState()), runtime)
        val feedback = collectFeedback(viewModel)
        advanceUntilIdle()
        viewModel.updateInput("Neu")
        viewModel.sendMessage()
        advanceUntilIdle()
        runtime.emit(GenerationEvent.Started(5L))
        runtime.emit(GenerationEvent.HistoryTruncated(5L, 2))
        runtime.emit(GenerationEvent.Completed(5L, "Antwort"))
        runtime.closeGeneration()
        advanceUntilIdle()

        assertEquals(ChatFeedback(ChatFeedbackType.HistoryTruncated, 2), feedback.single())
        assertEquals(listOf("Neu", "Antwort"), viewModel.uiState.value.messages.map { it.text })
    }

    @Test
    fun largeTokenStreamRemainsLosslessWithBoundedRenderQueue() = runTest {
        val runtime = FakeModelRuntime()
        val viewModel = createViewModel(FakeModelRepository(availableCatalogState()), runtime)
        advanceUntilIdle()
        viewModel.updateInput("Hallo")
        viewModel.sendMessage()
        advanceUntilIdle()
        runtime.emit(GenerationEvent.Started(9L))
        val expected = (1..250).joinToString(separator = "") { "token$it|" }
        (1..250).forEach { index ->
            runtime.emit(GenerationEvent.Text(9L, "token$index|"))
            if (index % 20 == 0) runCurrent()
        }
        advanceTimeBy(51L)
        runCurrent()
        assertEquals(expected, viewModel.uiState.value.messages.last().text)
        runtime.emit(GenerationEvent.Completed(9L, expected))
        runtime.closeGeneration()
        advanceUntilIdle()
        assertEquals(expected, viewModel.uiState.value.messages.last().text)
    }

    @Test
    fun staleGenerationIdsAreIgnored() = runTest {
        val runtime = FakeModelRuntime()
        val viewModel = createViewModel(FakeModelRepository(availableCatalogState()), runtime)
        advanceUntilIdle()
        viewModel.updateInput("Hallo")
        viewModel.sendMessage()
        advanceUntilIdle()
        runtime.emit(GenerationEvent.Started(10L))
        runtime.emit(GenerationEvent.Text(99L, "ALT"))
        runtime.emit(GenerationEvent.Text(10L, "NEU"))
        runtime.emit(GenerationEvent.Completed(10L, "NEU"))
        runtime.closeGeneration()
        advanceUntilIdle()

        assertEquals("NEU", viewModel.uiState.value.messages.last().text)
    }

    @Test
    fun modelChangeCancelsOldGenerationAndRequestsStop() = runTest {
        val repository = FakeModelRepository(availableCatalogState())
        val runtime = FakeModelRuntime()
        val viewModel = createViewModel(repository, runtime)
        val feedback = collectFeedback(viewModel)
        advanceUntilIdle()
        viewModel.updateInput("Hallo")
        viewModel.sendMessage()
        advanceUntilIdle()
        runtime.emit(GenerationEvent.Started(11L))
        runCurrent()

        repository.mutableState.value = ModelRepositoryState(
            activeModelId = "huihui_qwen3_4b_q4km",
            downloadedModelIds = setOf("huihui_qwen3_4b_q4km"),
        )
        advanceUntilIdle()
        assertEquals(1, runtime.stopCalls)
        assertFalse(viewModel.uiState.value.isGenerating)
        assertEquals("Huihui-Qwen3-4B Instruct Abliterated", viewModel.uiState.value.activeModelName)
        assertEquals(ChatFeedbackType.ModelChanged, feedback.single().type)
    }

    @Test
    fun newChatWaitsForOldJobAndDropsLateEvents() = runTest {
        val runtime = FakeModelRuntime()
        val chats = inMemoryChatRepository()
        val viewModel = createViewModel(FakeModelRepository(availableCatalogState()), runtime, chats)
        advanceUntilIdle()
        viewModel.updateInput("Hallo")
        viewModel.sendMessage()
        advanceUntilIdle()
        val oldChatId = requireNotNull(viewModel.uiState.value.currentChatId)
        runtime.emit(GenerationEvent.Started(12L))
        runCurrent()

        assertTrue(viewModel.startNewChat())
        advanceUntilIdle()
        assertEquals(1, runtime.stopCalls)
        assertTrue(viewModel.uiState.value.messages.isEmpty())
        assertFalse(viewModel.uiState.value.isGenerating)
        assertEquals(ChatMessageStatus.Stopped, chats.getMessages(oldChatId).last().status)
        assertEquals(ChatStatus.Stopped, chats.getChat(oldChatId)?.status)
        runtime.emit(GenerationEvent.Text(12L, "ALT"))
        runtime.emit(GenerationEvent.Stopped(12L, "ALT"))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.messages.isEmpty())
        assertFalse(viewModel.startNewChat())
    }

    @Test
    fun appBackgroundUsesTheSameControlledStopPath() = runTest {
        val runtime = FakeModelRuntime()
        val viewModel = createViewModel(FakeModelRepository(availableCatalogState()), runtime)
        advanceUntilIdle()
        viewModel.updateInput("Hallo")
        viewModel.sendMessage()
        advanceUntilIdle()
        runtime.emit(GenerationEvent.Started(13L))
        runCurrent()

        viewModel.onAppBackground()
        runCurrent()
        assertEquals(1, runtime.stopCalls)
        assertTrue(viewModel.uiState.value.isGenerating)
        runtime.emit(GenerationEvent.Stopped(13L, ""))
        runtime.closeGeneration()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isGenerating)
        assertEquals(1, viewModel.uiState.value.messages.size)
    }

    @Test
    fun sendWithoutModelOrBlankInputDoesNotLoadRuntime() = runTest {
        val runtime = FakeModelRuntime()
        val viewModel = createViewModel(FakeModelRepository(), runtime)
        val feedback = collectFeedback(viewModel)
        advanceUntilIdle()
        viewModel.updateInput("Hallo")
        viewModel.sendMessage()
        advanceUntilIdle()
        assertEquals(ChatFeedbackType.ModelRequired, feedback.single().type)
        assertTrue(runtime.loadModelIds.isEmpty())

        viewModel.updateInput("   ")
        viewModel.sendMessage()
        advanceUntilIdle()
        assertEquals(1, feedback.size)
    }

    @Test
    fun streamingAndCompletedResponseSurviveViewModelRecreation() = runTest {
        val chats = inMemoryChatRepository()
        val runtime = FakeModelRuntime()
        val viewModel = createViewModel(FakeModelRepository(availableCatalogState()), runtime, chats)
        advanceUntilIdle()
        viewModel.updateInput("Dauerhafte Frage")
        viewModel.sendMessage()
        advanceUntilIdle()
        val chatId = requireNotNull(viewModel.uiState.value.currentChatId)
        runtime.emit(GenerationEvent.Started(21L))
        runtime.emit(GenerationEvent.Text(21L, "A"))
        advanceTimeBy(51L)
        runCurrent()

        assertEquals("A", chats.getMessages(chatId).last().content)
        assertEquals(ChatMessageStatus.Streaming, chats.getMessages(chatId).last().status)
        runtime.emit(GenerationEvent.Completed(21L, "AB"))
        runtime.closeGeneration()
        advanceUntilIdle()
        assertEquals("AB", chats.getMessages(chatId).last().content)
        assertEquals(ChatMessageStatus.Completed, chats.getMessages(chatId).last().status)
        assertEquals(ChatMessageStatus.Completed, viewModel.uiState.value.messages.last().status)

        val restored = createViewModel(FakeModelRepository(availableCatalogState()), FakeModelRuntime(), chats)
        advanceUntilIdle()
        assertEquals(chatId, restored.uiState.value.currentChatId)
        assertEquals("Dauerhafte Frage", restored.uiState.value.title)
        assertEquals(listOf("Dauerhafte Frage", "AB"), restored.uiState.value.messages.map { it.text })
        assertEquals(ChatMessageStatus.Completed, restored.uiState.value.messages.last().status)
        assertFalse(restored.uiState.value.isRestoring)
    }

    @Test
    fun orphanedStreamingMessageIsInterruptedBeforeItIsRestored() = runTest {
        val chats = inMemoryChatRepository()
        val snapshot = ChatSnapshot(
            modelId = "qwen25_15b_q4km",
            modelRevision = "revision",
            systemPrompt = "System",
            generation = GenerationSnapshot(4096, 1024, 0.7f, 0.9f, 0xFFFFFFFFL),
        )
        val chat = chats.createChat(snapshot, 1L)
        chats.appendUserMessage(chat.id, "Frage", 2L)
        val streaming = chats.startAssistantMessage(chat.id, 3L)
        chats.updateStreamingMessage(streaming.id, "Vor Prozessabbruch", 4L)

        val runtime = FakeModelRuntime()
        val restored = createViewModel(FakeModelRepository(availableCatalogState()), runtime, chats)
        advanceUntilIdle()

        assertEquals(chat.id, restored.uiState.value.currentChatId)
        assertEquals("Vor Prozessabbruch", restored.uiState.value.messages.last().text)
        assertEquals(ChatMessageStatus.Interrupted, restored.uiState.value.messages.last().status)
        assertEquals(ChatStatus.Interrupted, chats.getChat(chat.id)?.status)
        assertEquals("ProcessInterrupted", chats.getChat(chat.id)?.lastErrorCode)
        assertFalse(restored.uiState.value.isGenerating)
        assertTrue(runtime.loadModelIds.isEmpty())
    }

    @Test
    fun newAndReopenedChatsKeepIndependentPersistentHistories() = runTest {
        val chats = inMemoryChatRepository()
        val runtime = FakeModelRuntime()
        val viewModel = createViewModel(FakeModelRepository(availableCatalogState()), runtime, chats)
        advanceUntilIdle()
        viewModel.updateInput("Erster Chat")
        viewModel.sendMessage()
        advanceUntilIdle()
        val firstId = requireNotNull(viewModel.uiState.value.currentChatId)
        runtime.emit(GenerationEvent.Started(22L))
        runtime.emit(GenerationEvent.Completed(22L, "Erste Antwort"))
        runtime.closeGeneration()
        advanceUntilIdle()

        assertTrue(viewModel.startNewChat())
        viewModel.updateInput("Zweiter Chat")
        viewModel.sendMessage()
        advanceUntilIdle()
        val secondId = requireNotNull(viewModel.uiState.value.currentChatId)
        runtime.emit(GenerationEvent.Started(23L))
        runtime.emit(GenerationEvent.Completed(23L, "Zweite Antwort"))
        runtime.closeGeneration()
        advanceUntilIdle()

        assertTrue(firstId != secondId)
        assertEquals(2, viewModel.uiState.value.chats.size)
        assertTrue(viewModel.openChat(firstId))
        advanceUntilIdle()
        assertEquals(firstId, viewModel.uiState.value.currentChatId)
        assertEquals("Erster Chat", viewModel.uiState.value.title)
        assertEquals(listOf("Erster Chat", "Erste Antwort"), viewModel.uiState.value.messages.map { it.text })
        assertEquals(listOf("Zweiter Chat", "Zweite Antwort"), chats.getMessages(secondId).map { it.content })
    }

    @Test
    fun savedSettingsApplyToNewChatsWithoutChangingAnExistingSnapshot() = runTest {
        val initial = AppSettings(
            systemPromptOverride = "Initial system prompt",
            temperature = 0.35f,
            topP = 0.65f,
            maxTokens = 512,
            contextLength = 2048,
            autoLoad = false,
        )
        val updated = AppSettings(
            systemPromptOverride = "Updated system prompt",
            temperature = 1.1f,
            topP = 0.4f,
            maxTokens = 4096,
            contextLength = 8192,
            autoLoad = true,
        )
        val settings = InMemorySettingsRepository(initial)
        val chats = inMemoryChatRepository()
        val runtime = FakeModelRuntime()
        val viewModel = createViewModel(
            FakeModelRepository(availableCatalogState()),
            runtime,
            chats,
            settings,
        )
        advanceUntilIdle()

        viewModel.updateInput("First message")
        viewModel.sendMessage()
        advanceUntilIdle()
        runtime.emit(GenerationEvent.Started(71L))
        runtime.emit(GenerationEvent.Completed(71L, "First answer"))
        runtime.closeGeneration()
        advanceUntilIdle()

        settings.save(updated)
        advanceUntilIdle()
        viewModel.updateInput("Second message")
        viewModel.sendMessage()
        advanceUntilIdle()
        runtime.emit(GenerationEvent.Started(72L))
        runtime.emit(GenerationEvent.Completed(72L, "Second answer"))
        runtime.closeGeneration()
        advanceUntilIdle()

        assertEquals(initial.systemPromptOverride, runtime.requests[0].systemPrompt)
        assertEquals(initial.contextLength, runtime.requests[0].contextLength)
        assertEquals(initial.maxTokens, runtime.requests[0].maxTokens)
        assertEquals(initial.temperature, runtime.requests[0].temperature)
        assertEquals(initial.topP, runtime.requests[0].topP)
        assertEquals(initial.systemPromptOverride, runtime.requests[1].systemPrompt)
        assertEquals(initial.contextLength, runtime.requests[1].contextLength)
        assertEquals(initial.maxTokens, runtime.requests[1].maxTokens)
        val chatId = requireNotNull(viewModel.uiState.value.currentChatId)
        assertEquals(initial.systemPromptOverride, chats.getChat(chatId)?.snapshot?.systemPrompt)

        assertTrue(viewModel.startNewChat())
        viewModel.updateInput("Third message")
        viewModel.sendMessage()
        advanceUntilIdle()
        runtime.emit(GenerationEvent.Started(73L))
        runtime.emit(GenerationEvent.Completed(73L, "Third answer"))
        runtime.closeGeneration()
        advanceUntilIdle()

        val newRequest = runtime.requests[2]
        assertEquals(updated.systemPromptOverride, newRequest.systemPrompt)
        assertEquals(updated.contextLength, newRequest.contextLength)
        assertEquals(updated.maxTokens, newRequest.maxTokens)
        assertEquals(updated.temperature, newRequest.temperature)
        assertEquals(updated.topP, newRequest.topP)
    }

    @Test
    fun reopenedChatUsesItsOriginalModelAndGenerationSnapshot() = runTest {
        val chats = inMemoryChatRepository()
        val snapshot = ChatSnapshot(
            modelId = "huihui_qwen3_4b_q4km",
            modelRevision = "historical-revision",
            systemPrompt = "Historischer System-Prompt",
            generation = GenerationSnapshot(2048, 256, 0.2f, 0.8f, 77L),
        )
        val chat = chats.createChat(snapshot, 1L)
        chats.appendUserMessage(chat.id, "Alt", 2L)
        val runtime = FakeModelRuntime()
        val viewModel = createViewModel(FakeModelRepository(availableCatalogState()), runtime, chats)
        advanceUntilIdle()

        viewModel.updateInput("Neu im alten Chat")
        viewModel.sendMessage()
        advanceUntilIdle()

        assertEquals(listOf("huihui_qwen3_4b_q4km"), runtime.loadModelIds)
        val request = runtime.requests.single()
        assertEquals("Historischer System-Prompt", request.systemPrompt)
        assertEquals(2048, request.contextLength)
        assertEquals(256, request.maxTokens)
        assertEquals(0.2f, request.temperature)
        assertEquals(0.8f, request.topP)
        assertEquals(77L, request.seed)
        assertEquals("historical-revision", chats.getChat(chat.id)?.snapshot?.modelRevision)
    }

    private fun kotlinx.coroutines.test.TestScope.createViewModel(
        repository: FakeModelRepository,
        runtime: FakeModelRuntime,
        chatRepository: ChatRepository = inMemoryChatRepository(),
        settingsRepository: SettingsRepository = InMemorySettingsRepository(),
        modelRevisionProvider: (String) -> String? = { null },
    ): ChatViewModel = ChatViewModel(
        modelRepository = repository,
        modelRuntime = runtime,
        chatRepository = chatRepository,
        settingsRepository = settingsRepository,
        modelRevisionProvider = modelRevisionProvider,
        streamingIntervalMillis = 50L,
        timeMillis = { testScheduler.currentTime },
    )

    private fun kotlinx.coroutines.test.TestScope.collectFeedback(
        viewModel: ChatViewModel,
    ): MutableList<ChatFeedback> {
        val feedback = mutableListOf<ChatFeedback>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.feedback.collect { feedback += it }
        }
        return feedback
    }

    private fun availableCatalogState() = ModelRepositoryState(
        activeModelId = "qwen25_15b_q4km",
        downloadedModelIds = setOf("qwen25_15b_q4km"),
    )
}

private class FakeModelRepository(
    initialState: ModelRepositoryState = ModelRepositoryState(),
) : ModelRepository {
    val mutableState = MutableStateFlow(initialState)
    override val state: StateFlow<ModelRepositoryState> = mutableState

    override suspend fun refresh() = Unit

    override suspend fun selectActiveModel(modelId: String): ModelSelectionResult {
        mutableState.value = mutableState.value.copy(activeModelId = modelId)
        return ModelSelectionResult.Selected
    }
}

private class FakeModelRuntime(
    var loadResult: ModelRuntimeResult? = null,
) : ModelRuntime {
    override val state = MutableStateFlow(ModelRuntimeState())
    val loadModelIds = mutableListOf<String?>()
    val requests = mutableListOf<GenerationRequest>()
    var stopCalls = 0
    var pendingLoad: CompletableDeferred<ModelRuntimeResult>? = null
    private var generationChannel: Channel<GenerationEvent>? = null

    override suspend fun load(modelId: String?): ModelRuntimeResult {
        loadModelIds += modelId
        pendingLoad?.let { return it.await() }
        return loadResult ?: ModelRuntimeResult.Ready(modelId ?: "qwen25_15b_q4km", reused = false)
    }

    override fun generate(request: GenerationRequest): Flow<GenerationEvent> {
        requests += request
        return Channel<GenerationEvent>(Channel.UNLIMITED).also {
            generationChannel = it
        }.receiveAsFlow()
    }

    override suspend fun stopGeneration() {
        stopCalls++
    }

    override suspend fun unload(): ModelRuntimeResult = ModelRuntimeResult.Unloaded(null)

    fun emit(event: GenerationEvent) {
        check(generationChannel?.trySend(event)?.isSuccess == true)
    }

    fun closeGeneration() {
        generationChannel?.close()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule : TestWatcher() {
    private val dispatcher = StandardTestDispatcher()

    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
