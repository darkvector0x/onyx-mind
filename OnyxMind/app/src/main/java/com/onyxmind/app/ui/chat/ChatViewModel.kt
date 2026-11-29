package com.onyxmind.app.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.onyxmind.app.domain.chat.Chat
import com.onyxmind.app.domain.chat.ChatMessage as StoredChatMessage
import com.onyxmind.app.domain.chat.ChatMessageRole
import com.onyxmind.app.domain.chat.ChatMessageStatus
import com.onyxmind.app.domain.chat.ChatRepository
import com.onyxmind.app.domain.chat.ChatSnapshot
import com.onyxmind.app.domain.chat.ChatStatus
import com.onyxmind.app.domain.chat.DEFAULT_CHAT_TITLE
import com.onyxmind.app.domain.chat.GenerationSnapshot
import com.onyxmind.app.domain.chat.deriveChatTitle
import com.onyxmind.app.domain.inference.ChatMessage
import com.onyxmind.app.domain.inference.GenerationEvent
import com.onyxmind.app.domain.inference.GenerationRequest
import com.onyxmind.app.domain.inference.ModelRuntime
import com.onyxmind.app.domain.inference.ModelRuntimeError
import com.onyxmind.app.domain.inference.ModelRuntimeResult
import com.onyxmind.app.domain.inference.ModelRuntimeStatus
import com.onyxmind.app.domain.model.ModelCatalog
import com.onyxmind.app.domain.model.ModelRepository
import com.onyxmind.app.domain.settings.AppSettings
import com.onyxmind.app.domain.settings.SettingsRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class ChatRole {
    Assistant,
    User,
}

data class ChatMessageUi(
    val id: Long,
    val role: ChatRole,
    val text: String,
    val time: String,
    val status: ChatMessageStatus = ChatMessageStatus.Completed,
)

data class ChatHistoryItemUi(
    val id: Long,
    val title: String,
    val updatedAtEpochMillis: Long,
    val status: ChatStatus,
)

data class ChatUiState(
    val activeModelId: String? = null,
    val activeModelName: String? = null,
    val runtimeModelId: String? = null,
    val runtimeStatus: ModelRuntimeStatus = ModelRuntimeStatus.NotLoaded,
    val hasStartedGeneration: Boolean = false,
    val title: String = DEFAULT_CHAT_TITLE,
    val currentChatId: Long? = null,
    val chats: List<ChatHistoryItemUi> = emptyList(),
    val messages: List<ChatMessageUi> = emptyList(),
    val input: String = "",
    val isRestoring: Boolean = true,
    val isGenerating: Boolean = false,
    val isStopping: Boolean = false,
    val isHistoryOpen: Boolean = false,
)

enum class ChatFeedbackType {
    ModelRequired,
    ModelChanged,
    ModelUnavailable,
    MeasurementUnavailable,
    LowMemory,
    InsufficientRam,
    PreflightFailed,
    NativeLibraryUnavailable,
    LoadFailed,
    GenerationFailed,
    PersistenceFailed,
    SettingsUnavailable,
    ChatUnavailable,
    StopRequested,
    Stopped,
    StoppedEmpty,
    EmptyResponse,
    HistoryTruncated,
}

data class ChatFeedback(
    val type: ChatFeedbackType,
    val removedMessages: Int = 0,
)

private data class ChatGenerationSession(
    var assistantMessageId: Long? = null,
    var nativeGenerationId: Long? = null,
    var acceptEvents: Boolean = true,
    var completed: Boolean = false,
    var terminalPersisted: Boolean = false,
    var outcome: ChatMessageStatus? = null,
    var errorCode: String? = null,
    var content: String = "",
)

private class ChatPersistenceException(cause: Throwable) : RuntimeException(cause)

class ChatViewModel(
    private val modelRepository: ModelRepository,
    private val modelRuntime: ModelRuntime,
    private val chatRepository: ChatRepository,
    private val settingsRepository: SettingsRepository,
    private val modelRevisionProvider: (String) -> String? = { null },
    private val streamingIntervalMillis: Long = DEFAULT_STREAMING_INTERVAL_MS,
    private val timeMillis: () -> Long = { System.nanoTime() / NANOS_PER_MILLI },
    private val epochMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        ChatUiState(
            activeModelId = modelRepository.state.value.activeModelId,
            runtimeModelId = modelRuntime.state.value.modelId,
            runtimeStatus = modelRuntime.state.value.status,
        ),
    )
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val feedbackChannel = Channel<ChatFeedback>(Channel.BUFFERED)
    val feedback = feedbackChannel.receiveAsFlow()

    private var selectedModelId: String? = modelRepository.state.value.activeModelId
    private var currentSettings = AppSettings()
    private var settingsInitialized = false
    private var activeSnapshot: ChatSnapshot? = null
    private var activeSession: ChatGenerationSession? = null
    private var generationJob: Job? = null
    private var resetJob: Job? = null

    init {
        updateActiveModel(modelRepository.state.value)
        viewModelScope.launch {
            initializeSettingsAndRestore()
        }
        viewModelScope.launch {
            chatRepository.observeChats().collect { chats ->
                _uiState.update { state ->
                    state.copy(chats = chats.map { it.toHistoryItem() })
                }
            }
        }
        viewModelScope.launch {
            modelRuntime.state.collect { runtimeState ->
                _uiState.update {
                    it.copy(
                        runtimeModelId = runtimeState.modelId,
                        runtimeStatus = runtimeState.status,
                    )
                }
            }
        }
        viewModelScope.launch {
            modelRepository.state.collect { repositoryState ->
                val previousModelId = selectedModelId
                selectedModelId = repositoryState.activeModelId
                updateActiveModel(repositoryState)
                if (previousModelId != selectedModelId && activeSession != null) {
                    interruptForModelChange()
                }
            }
        }
    }

    fun updateInput(value: String) {
        _uiState.update { it.copy(input = value.take(MAX_INPUT_LENGTH)) }
    }

    fun openHistory() {
        _uiState.update { it.copy(isHistoryOpen = true) }
    }

    fun closeHistory() {
        _uiState.update { it.copy(isHistoryOpen = false) }
    }

    fun sendMessage() {
        val current = _uiState.value
        val userText = current.input.trim()
        val selectedAtStart = selectedModelId
        if (
            userText.isEmpty() || current.isRestoring || activeSession != null ||
            resetJob?.isActive == true
        ) return
        if (selectedAtStart == null) {
            feedbackChannel.trySend(ChatFeedback(ChatFeedbackType.ModelRequired))
            return
        }
        if (current.currentChatId != null && activeSnapshot == null) return

        val history = current.messages.mapNotNull { message ->
            message.text.takeIf { it.isNotEmpty() }?.let {
                ChatMessage(
                    role = when (message.role) {
                        ChatRole.User -> com.onyxmind.app.domain.inference.ChatRole.User
                        ChatRole.Assistant -> com.onyxmind.app.domain.inference.ChatRole.Assistant
                    },
                    content = it,
                )
            }
        }
        val snapshot = activeSnapshot ?: defaultSnapshot(selectedAtStart)
        val request = snapshot.toGenerationRequest(history, userText)
        val session = ChatGenerationSession()
        activeSession = session
        _uiState.update { state ->
            state.copy(
                input = "",
                isGenerating = true,
                isStopping = false,
                hasStartedGeneration = false,
            )
        }
        generationJob = viewModelScope.launch {
            runGeneration(session, snapshot, request, selectedAtStart)
        }
    }

    fun stopGeneration() {
        val session = activeSession ?: return
        if (!_uiState.value.isStopping) {
            feedbackChannel.trySend(ChatFeedback(ChatFeedbackType.StopRequested))
        }
        _uiState.update { it.copy(isStopping = true) }
        if (session.nativeGenerationId == null) {
            generationJob?.cancel()
        }
        viewModelScope.launch {
            modelRuntime.stopGeneration()
        }
    }

    fun onAppBackground() {
        if (activeSession != null) stopGeneration()
    }

    fun startNewChat(): Boolean {
        val current = _uiState.value
        if (resetJob?.isActive == true || current.isRestoring) return false
        val hasContent = current.currentChatId != null ||
            current.messages.isNotEmpty() || current.input.isNotEmpty()
        if (!hasContent && activeSession == null) return false
        switchChat(null)
        return true
    }

    fun openChat(chatId: Long): Boolean {
        val current = _uiState.value
        if (resetJob?.isActive == true || current.isRestoring) return false
        if (current.currentChatId == chatId && activeSession == null) {
            closeHistory()
            return true
        }
        switchChat(chatId)
        return true
    }

    private fun switchChat(targetChatId: Long?) {
        val runningGeneration = generationJob
        if (activeSession != null && runningGeneration != null) {
            activeSession?.acceptEvents = false
            _uiState.update { it.copy(isStopping = true) }
            runningGeneration.cancel()
            viewModelScope.launch { modelRuntime.stopGeneration() }
        }
        if (runningGeneration == null && targetChatId == null) {
            clearChat()
            return
        }
        resetJob = viewModelScope.launch {
            runningGeneration?.join()
            if (targetChatId == null) {
                clearChat()
            } else {
                loadChat(targetChatId)
            }
            resetJob = null
        }
    }

    private suspend fun initializeSettingsAndRestore() {
        try {
            settingsRepository.settings.collect { settings ->
                currentSettings = settings
                if (!settingsInitialized) {
                    settingsInitialized = true
                    restoreLatestChat()
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            if (!settingsInitialized) {
                currentSettings = AppSettings()
                settingsInitialized = true
                restoreLatestChat()
            }
            feedbackChannel.trySend(ChatFeedback(ChatFeedbackType.SettingsUnavailable))
        }
    }

    private suspend fun restoreLatestChat() {
        try {
            chatRepository.reconcileInterrupted(epochMillis())
            val latest = chatRepository.getLatestChat()
            if (latest != null) showChat(latest, chatRepository.getMessages(latest.id))
        } catch (_: RuntimeException) {
            feedbackChannel.trySend(ChatFeedback(ChatFeedbackType.PersistenceFailed))
        } finally {
            _uiState.update { it.copy(isRestoring = false) }
        }
    }

    private suspend fun loadChat(chatId: Long) {
        try {
            val chat = chatRepository.getChat(chatId)
            if (chat == null) {
                clearChat()
                feedbackChannel.trySend(ChatFeedback(ChatFeedbackType.ChatUnavailable))
            } else {
                showChat(chat, chatRepository.getMessages(chatId))
            }
        } catch (_: RuntimeException) {
            feedbackChannel.trySend(ChatFeedback(ChatFeedbackType.PersistenceFailed))
        }
    }

    private fun showChat(chat: Chat, messages: List<StoredChatMessage>) {
        activeSnapshot = chat.snapshot
        _uiState.update {
            it.copy(
                title = chat.title,
                currentChatId = chat.id,
                messages = messages.mapNotNull { it.toVisibleUi() },
                input = "",
                isGenerating = false,
                isStopping = false,
                isHistoryOpen = false,
            )
        }
    }

    private suspend fun runGeneration(
        session: ChatGenerationSession,
        snapshot: ChatSnapshot,
        request: GenerationRequest,
        selectedAtStart: String,
    ) {
        val pendingText = StringBuilder()
        try {
            preparePersistentMessages(session, snapshot, request.userMessage)
            when (val loadResult = modelRuntime.load(snapshot.modelId)) {
                is ModelRuntimeResult.Ready -> {
                    if (loadResult.modelId != snapshot.modelId || selectedModelId != selectedAtStart) {
                        session.outcome = ChatMessageStatus.Stopped
                        feedbackChannel.trySend(ChatFeedback(ChatFeedbackType.ModelChanged))
                        return
                    }
                }
                is ModelRuntimeResult.Failure -> {
                    session.outcome = ChatMessageStatus.Failed
                    session.errorCode = loadResult.error.name
                    feedbackChannel.trySend(ChatFeedback(loadResult.error.toFeedbackType()))
                    return
                }
                is ModelRuntimeResult.Unloaded -> {
                    session.outcome = ChatMessageStatus.Failed
                    session.errorCode = "ModelUnloaded"
                    feedbackChannel.trySend(ChatFeedback(ChatFeedbackType.LoadFailed))
                    return
                }
            }
            collectGeneration(session, request, pendingText)
        } catch (cancellation: CancellationException) {
            session.outcome = ChatMessageStatus.Stopped
            session.errorCode = null
            throw cancellation
        } catch (_: ChatPersistenceException) {
            session.outcome = ChatMessageStatus.Failed
            session.errorCode = "Persistence"
            feedbackChannel.trySend(ChatFeedback(ChatFeedbackType.PersistenceFailed))
        } catch (_: RuntimeException) {
            session.outcome = ChatMessageStatus.Failed
            session.errorCode = "GenerationFailed"
            if (session.acceptEvents) {
                feedbackChannel.trySend(ChatFeedback(ChatFeedbackType.GenerationFailed))
            }
        } finally {
            persistTerminalIfNeeded(session)
            if (activeSession === session) {
                if (session.acceptEvents) {
                    if (session.content.isEmpty()) {
                        removeEmptyAssistant(session.assistantMessageId)
                    } else {
                        replaceAssistantText(
                            session.assistantMessageId,
                            session.content,
                            session.outcome ?: ChatMessageStatus.Failed,
                        )
                    }
                }
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        isStopping = false,
                        hasStartedGeneration = false,
                    )
                }
                activeSession = null
                generationJob = null
            }
        }
    }

    private suspend fun preparePersistentMessages(
        session: ChatGenerationSession,
        snapshot: ChatSnapshot,
        userText: String,
    ) {
        val now = epochMillis()
        val chatId = _uiState.value.currentChatId ?: persist {
            chatRepository.createChat(snapshot, now)
        }.also { chat ->
            activeSnapshot = chat.snapshot
            _uiState.update { it.copy(currentChatId = chat.id, title = chat.title) }
        }.id
        val userMessage = persist {
            chatRepository.appendUserMessage(chatId, userText, now)
        }
        _uiState.update { state ->
            state.copy(
                title = if (state.title == DEFAULT_CHAT_TITLE) {
                    deriveChatTitle(userText)
                } else {
                    state.title
                },
                messages = state.messages + userMessage.toUi(),
            )
        }
        val assistantMessage = persist {
            chatRepository.startAssistantMessage(chatId, epochMillis())
        }
        session.assistantMessageId = assistantMessage.id
        _uiState.update { state ->
            state.copy(messages = state.messages + assistantMessage.toUi())
        }
    }

    private suspend fun collectGeneration(
        session: ChatGenerationSession,
        request: GenerationRequest,
        pendingText: StringBuilder,
    ) {
        val events = Channel<GenerationEvent>(capacity = STREAMING_CHANNEL_CAPACITY)
        val producer = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.currentCoroutineContext()).launch {
            try {
                modelRuntime.generate(request).collect { event -> events.send(event) }
                events.close()
            } catch (throwable: Throwable) {
                events.close(throwable)
            }
        }
        var lastFlushAt = timeMillis()
        try {
            while (
                kotlinx.coroutines.currentCoroutineContext().isActive &&
                session.acceptEvents && !session.completed
            ) {
                val elapsed = (timeMillis() - lastFlushAt).coerceAtLeast(0L)
                val remaining = streamingIntervalMillis - elapsed
                val result = if (pendingText.isNotEmpty() && remaining <= 0L) {
                    flushPendingText(session, pendingText)
                    lastFlushAt = timeMillis()
                    continue
                } else if (pendingText.isNotEmpty()) {
                    withTimeoutOrNull(remaining) { events.receiveCatching() }
                } else {
                    events.receiveCatching()
                }

                if (result == null) {
                    flushPendingText(session, pendingText)
                    lastFlushAt = timeMillis()
                    continue
                }
                if (result.isClosed) {
                    result.exceptionOrNull()?.let { throw it }
                    break
                }
                when (val event = result.getOrThrow()) {
                    is GenerationEvent.Started -> {
                        if (session.nativeGenerationId == null) {
                            session.nativeGenerationId = event.generationId
                            _uiState.update { it.copy(hasStartedGeneration = true) }
                        }
                    }
                    else -> {
                        if (event.generationId != session.nativeGenerationId) continue
                        if (event !is GenerationEvent.Text) {
                            flushPendingText(session, pendingText)
                            lastFlushAt = timeMillis()
                        }
                        when (event) {
                            is GenerationEvent.HistoryTruncated -> feedbackChannel.trySend(
                                ChatFeedback(ChatFeedbackType.HistoryTruncated, event.removedMessages),
                            )
                            is GenerationEvent.Text -> {
                                session.content += event.text
                                pendingText.append(event.text)
                                if (timeMillis() - lastFlushAt >= streamingIntervalMillis) {
                                    flushPendingText(session, pendingText)
                                    lastFlushAt = timeMillis()
                                }
                            }
                            is GenerationEvent.Completed -> {
                                session.completed = true
                                session.content = event.response
                                session.outcome = ChatMessageStatus.Completed
                                session.errorCode = null
                                persistTerminalIfNeeded(session)
                                if (event.response.isEmpty()) {
                                    feedbackChannel.trySend(ChatFeedback(ChatFeedbackType.EmptyResponse))
                                }
                            }
                            is GenerationEvent.Stopped -> {
                                session.completed = true
                                session.content = event.partialResponse
                                session.outcome = ChatMessageStatus.Stopped
                                session.errorCode = null
                                persistTerminalIfNeeded(session)
                                feedbackChannel.trySend(
                                    ChatFeedback(
                                        if (event.partialResponse.isEmpty()) ChatFeedbackType.StoppedEmpty
                                        else ChatFeedbackType.Stopped,
                                    ),
                                )
                            }
                            is GenerationEvent.Failed -> {
                                session.completed = true
                                session.content = event.partialResponse
                                session.outcome = ChatMessageStatus.Failed
                                session.errorCode = event.error.name
                                persistTerminalIfNeeded(session)
                                feedbackChannel.trySend(ChatFeedback(event.error.toFeedbackType()))
                            }
                            is GenerationEvent.Started -> Unit
                        }
                    }
                }
            }
        } finally {
            producer.cancel()
            events.cancel()
        }
    }

    private suspend fun flushPendingText(
        session: ChatGenerationSession,
        pendingText: StringBuilder,
    ) {
        if (pendingText.isEmpty()) return
        val messageId = session.assistantMessageId ?: return
        persist {
            chatRepository.updateStreamingMessage(messageId, session.content, epochMillis())
        }
        replaceAssistantText(messageId, session.content)
        pendingText.clear()
    }

    private suspend fun persistTerminalIfNeeded(session: ChatGenerationSession) {
        val messageId = session.assistantMessageId ?: return
        if (session.terminalPersisted) return
        val status = session.outcome ?: ChatMessageStatus.Failed
        val errorCode = if (status == ChatMessageStatus.Failed) {
            session.errorCode ?: "MissingTerminalEvent"
        } else {
            null
        }
        try {
            withContext(NonCancellable) {
                persist {
                    chatRepository.finishAssistantMessage(
                        messageId = messageId,
                        content = session.content,
                        status = status,
                        tokenCount = null,
                        errorCode = errorCode,
                        nowEpochMillis = epochMillis(),
                    )
                }
            }
            session.terminalPersisted = true
        } catch (_: ChatPersistenceException) {
            feedbackChannel.trySend(ChatFeedback(ChatFeedbackType.PersistenceFailed))
        }
    }

    private fun interruptForModelChange() {
        val session = activeSession ?: return
        session.acceptEvents = false
        session.outcome = ChatMessageStatus.Stopped
        generationJob?.cancel()
        feedbackChannel.trySend(ChatFeedback(ChatFeedbackType.ModelChanged))
        viewModelScope.launch { modelRuntime.stopGeneration() }
    }

    private fun updateActiveModel(repositoryState: com.onyxmind.app.domain.model.ModelRepositoryState) {
        val activeId = repositoryState.activeModelId
        val displayName = activeId?.let { id ->
            ModelCatalog.findById(id)?.name
                ?: repositoryState.importedModels.firstOrNull { it.id == id }?.fileName
        }
        _uiState.update { it.copy(activeModelId = activeId, activeModelName = displayName) }
    }

    private fun replaceAssistantText(
        messageId: Long?,
        text: String,
        status: ChatMessageStatus? = null,
    ) {
        if (messageId == null) return
        _uiState.update { state ->
            state.copy(
                messages = state.messages.map { message ->
                    if (message.id == messageId) {
                        message.copy(text = text, status = status ?: message.status)
                    } else {
                        message
                    }
                },
            )
        }
    }

    private fun removeEmptyAssistant(messageId: Long?) {
        if (messageId == null) return
        _uiState.update { state ->
            state.copy(
                messages = state.messages.filterNot {
                    it.id == messageId && it.role == ChatRole.Assistant && it.text.isEmpty()
                },
            )
        }
    }

    private fun clearChat() {
        activeSnapshot = null
        _uiState.update {
            it.copy(
                title = DEFAULT_CHAT_TITLE,
                currentChatId = null,
                messages = emptyList(),
                input = "",
                isGenerating = false,
                isStopping = false,
                isHistoryOpen = false,
            )
        }
    }

    private fun defaultSnapshot(modelId: String) = ChatSnapshot(
        modelId = modelId,
        modelRevision = modelRevisionProvider(modelId),
        systemPrompt = currentSettings.systemPromptOverride ?: AppSettings.DEFAULT_SYSTEM_PROMPT,
        generation = GenerationSnapshot(
            contextLength = currentSettings.contextLength,
            maxTokens = currentSettings.maxTokens,
            temperature = currentSettings.temperature,
            topP = currentSettings.topP,
            seed = 0xFFFFFFFFL,
        ),
    )

    private fun ChatSnapshot.toGenerationRequest(
        history: List<ChatMessage>,
        userMessage: String,
    ) = GenerationRequest(
        systemPrompt = systemPrompt,
        history = history,
        userMessage = userMessage,
        contextLength = generation.contextLength,
        maxTokens = generation.maxTokens,
        temperature = generation.temperature,
        topP = generation.topP,
        seed = generation.seed,
    )

    private fun StoredChatMessage.toVisibleUi(): ChatMessageUi? {
        if (role == ChatMessageRole.Assistant && content.isEmpty()) return null
        return toUi()
    }

    private fun StoredChatMessage.toUi() = ChatMessageUi(
        id = id,
        role = when (role) {
            ChatMessageRole.Assistant -> ChatRole.Assistant
            ChatMessageRole.User -> ChatRole.User
        },
        text = content,
        time = formatTime(createdAtEpochMillis),
        status = status,
    )

    private fun Chat.toHistoryItem() = ChatHistoryItemUi(
        id = id,
        title = title,
        updatedAtEpochMillis = updatedAtEpochMillis,
        status = status,
    )

    private fun formatTime(timestamp: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))

    private suspend fun <T> persist(block: suspend () -> T): T = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (runtime: RuntimeException) {
        throw ChatPersistenceException(runtime)
    }

    private fun ModelRuntimeError.toFeedbackType(): ChatFeedbackType = when (this) {
        ModelRuntimeError.NoModelSelected -> ChatFeedbackType.ModelRequired
        ModelRuntimeError.ModelUnavailable,
        ModelRuntimeError.ModelNotReady,
        -> ChatFeedbackType.ModelUnavailable
        ModelRuntimeError.MeasurementUnavailable -> ChatFeedbackType.MeasurementUnavailable
        ModelRuntimeError.LowMemory -> ChatFeedbackType.LowMemory
        ModelRuntimeError.InsufficientRam -> ChatFeedbackType.InsufficientRam
        ModelRuntimeError.PreflightFailed -> ChatFeedbackType.PreflightFailed
        ModelRuntimeError.NativeLibraryUnavailable -> ChatFeedbackType.NativeLibraryUnavailable
        ModelRuntimeError.NativeInvalidArgument,
        ModelRuntimeError.NativeLoadFailed,
        ModelRuntimeError.NativeAllocationFailed,
        ModelRuntimeError.NativeUnknownError,
        ModelRuntimeError.UnloadFailed,
        -> ChatFeedbackType.LoadFailed
        ModelRuntimeError.GenerationInProgress,
        ModelRuntimeError.GenerationNotFound,
        ModelRuntimeError.ChatTemplateUnavailable,
        ModelRuntimeError.ContextOverflow,
        ModelRuntimeError.TokenizationFailed,
        ModelRuntimeError.GenerationFailed,
        ModelRuntimeError.InvalidUtf8,
        ModelRuntimeError.GenerationCleanupFailed,
        -> ChatFeedbackType.GenerationFailed
    }

    companion object {
        const val MAX_INPUT_LENGTH = 1200
        private const val DEFAULT_STREAMING_INTERVAL_MS = 50L
        private const val STREAMING_CHANNEL_CAPACITY = 64
        private const val NANOS_PER_MILLI = 1_000_000L
    }
}
