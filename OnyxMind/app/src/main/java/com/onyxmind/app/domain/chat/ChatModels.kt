package com.onyxmind.app.domain.chat

const val DEFAULT_CHAT_TITLE = "Neues Gespräch"
private const val MAX_TITLE_CODE_POINTS = 48
private val titleWhitespace = Regex("\\s+")

enum class ChatStatus {
    Active,
    Generating,
    Completed,
    Stopped,
    Interrupted,
    Failed,
}

enum class ChatMessageRole {
    User,
    Assistant,
}

enum class ChatMessageStatus {
    Streaming,
    Completed,
    Stopped,
    Interrupted,
    Failed,
}

data class GenerationSnapshot(
    val contextLength: Int,
    val maxTokens: Int,
    val temperature: Float,
    val topP: Float,
    val seed: Long,
) {
    init {
        require(contextLength > 0) { "Context length must be positive" }
        require(maxTokens > 0) { "Maximum token count must be positive" }
        require(temperature.isFinite() && temperature >= 0f) { "Invalid temperature" }
        require(topP.isFinite() && topP > 0f && topP <= 1f) { "Invalid top-p value" }
    }
}

data class ChatSnapshot(
    val modelId: String,
    val modelRevision: String?,
    val systemPrompt: String?,
    val generation: GenerationSnapshot,
) {
    init {
        require(modelId.isNotBlank()) { "Model ID must not be blank" }
        require(modelRevision == null || modelRevision.isNotBlank()) {
            "A supplied model revision must not be blank"
        }
    }
}

data class Chat(
    val id: Long,
    val title: String,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val snapshot: ChatSnapshot,
    val status: ChatStatus,
    val lastErrorCode: String?,
)

data class ChatMessage(
    val id: Long,
    val chatId: Long,
    val role: ChatMessageRole,
    val content: String,
    val createdAtEpochMillis: Long,
    val sequenceNumber: Long,
    val status: ChatMessageStatus,
    val errorCode: String?,
    val tokenCount: Int?,
)

fun deriveChatTitle(firstUserMessage: String): String {
    val normalized = firstUserMessage.trim().replace(titleWhitespace, " ")
    if (normalized.isEmpty()) return DEFAULT_CHAT_TITLE
    if (normalized.codePointCount(0, normalized.length) <= MAX_TITLE_CODE_POINTS) {
        return normalized
    }
    val end = normalized.offsetByCodePoints(0, MAX_TITLE_CODE_POINTS - 1)
    return normalized.substring(0, end).trimEnd() + "…"
}
