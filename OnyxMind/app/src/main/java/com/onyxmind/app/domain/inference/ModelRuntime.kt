package com.onyxmind.app.domain.inference

import com.onyxmind.app.domain.resources.RamPreflightStatus
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class ModelRuntimeStatus {
    NotLoaded,
    CheckingResources,
    Loading,
    Ready,
    Generating,
    Unloading,
    Error,
}

enum class ModelRuntimeError {
    NoModelSelected,
    ModelUnavailable,
    ModelNotReady,
    MeasurementUnavailable,
    LowMemory,
    InsufficientRam,
    PreflightFailed,
    NativeLibraryUnavailable,
    NativeInvalidArgument,
    NativeLoadFailed,
    NativeAllocationFailed,
    NativeUnknownError,
    UnloadFailed,
    GenerationInProgress,
    GenerationNotFound,
    ChatTemplateUnavailable,
    ContextOverflow,
    TokenizationFailed,
    GenerationFailed,
    InvalidUtf8,
    GenerationCleanupFailed,
}

data class ModelRuntimeState(
    val status: ModelRuntimeStatus = ModelRuntimeStatus.NotLoaded,
    val modelId: String? = null,
    val error: ModelRuntimeError? = null,
    val ramPreflightStatus: RamPreflightStatus? = null,
)

sealed interface ModelRuntimeResult {
    data class Ready(
        val modelId: String,
        val reused: Boolean,
    ) : ModelRuntimeResult

    data class Unloaded(
        val previousModelId: String?,
    ) : ModelRuntimeResult

    data class Failure(
        val error: ModelRuntimeError,
    ) : ModelRuntimeResult
}

enum class ChatRole {
    User,
    Assistant,
}

data class ChatMessage(
    val role: ChatRole,
    val content: String,
)

data class GenerationRequest(
    val systemPrompt: String? = null,
    val history: List<ChatMessage> = emptyList(),
    val userMessage: String,
    val contextLength: Int,
    val maxTokens: Int,
    val temperature: Float,
    val topP: Float,
    val seed: Long = 0xFFFFFFFFL,
)

sealed interface GenerationEvent {
    val generationId: Long

    data class Started(
        override val generationId: Long,
    ) : GenerationEvent

    data class HistoryTruncated(
        override val generationId: Long,
        val removedMessages: Int,
    ) : GenerationEvent

    data class Text(
        override val generationId: Long,
        val text: String,
    ) : GenerationEvent

    data class Completed(
        override val generationId: Long,
        val response: String,
    ) : GenerationEvent

    data class Stopped(
        override val generationId: Long,
        val partialResponse: String,
    ) : GenerationEvent

    data class Failed(
        override val generationId: Long,
        val error: ModelRuntimeError,
        val partialResponse: String,
    ) : GenerationEvent
}

class NativeGenerationStep(
    val status: Int,
    val bytes: ByteArray,
) {
    companion object {
        const val TEXT = 0
        const val COMPLETED = 1
        const val STOPPED = 2
    }
}

interface ModelRuntime {
    val state: StateFlow<ModelRuntimeState>

    suspend fun load(modelId: String? = null): ModelRuntimeResult

    fun generate(request: GenerationRequest): Flow<GenerationEvent>

    suspend fun stopGeneration()

    suspend fun unload(): ModelRuntimeResult
}

interface AvailableModelFileResolver {
    fun resolve(modelId: String): File?
}

interface NativeModelRuntime {
    fun loadModel(path: String): Long

    fun unloadModel(handle: Long): Boolean

    fun startGeneration(
        handle: Long,
        generationId: Long,
        request: GenerationRequest,
    ): Int

    fun nextGeneration(handle: Long, generationId: Long): NativeGenerationStep

    fun stopGeneration(handle: Long, generationId: Long): Boolean

    fun finishGeneration(handle: Long, generationId: Long): Boolean
}
