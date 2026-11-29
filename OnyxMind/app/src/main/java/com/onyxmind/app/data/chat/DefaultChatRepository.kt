package com.onyxmind.app.data.chat

import com.onyxmind.app.domain.chat.Chat
import com.onyxmind.app.domain.chat.ChatMessage
import com.onyxmind.app.domain.chat.ChatMessageRole
import com.onyxmind.app.domain.chat.ChatMessageStatus
import com.onyxmind.app.domain.chat.ChatRepository
import com.onyxmind.app.domain.chat.ChatSnapshot
import com.onyxmind.app.domain.chat.ChatStatus
import com.onyxmind.app.domain.chat.ChatStore
import com.onyxmind.app.domain.chat.DEFAULT_CHAT_TITLE
import com.onyxmind.app.domain.chat.deriveChatTitle
import kotlinx.coroutines.flow.Flow

class DefaultChatRepository(
    private val store: ChatStore,
) : ChatRepository {
    override fun observeChats(): Flow<List<Chat>> = store.observeChats()

    override fun observeMessages(chatId: Long): Flow<List<ChatMessage>> =
        store.observeMessages(chatId)

    override suspend fun getChat(chatId: Long): Chat? = store.getChat(chatId)

    override suspend fun getLatestChat(): Chat? = store.getLatestChat()

    override suspend fun getMessages(chatId: Long): List<ChatMessage> =
        store.getMessages(chatId)

    override suspend fun createChat(snapshot: ChatSnapshot, nowEpochMillis: Long): Chat =
        store.createChat(
            Chat(
                id = 0L,
                title = DEFAULT_CHAT_TITLE,
                createdAtEpochMillis = nowEpochMillis,
                updatedAtEpochMillis = nowEpochMillis,
                snapshot = snapshot,
                status = ChatStatus.Active,
                lastErrorCode = null,
            ),
        )

    override suspend fun appendUserMessage(
        chatId: Long,
        content: String,
        nowEpochMillis: Long,
    ): ChatMessage {
        require(content.isNotBlank()) { "A user message must not be blank" }
        return store.appendUserMessage(
            chatId = chatId,
            content = content,
            title = deriveChatTitle(content),
            nowEpochMillis = nowEpochMillis,
        )
    }

    override suspend fun startAssistantMessage(chatId: Long, nowEpochMillis: Long): ChatMessage =
        store.startAssistantMessage(chatId, nowEpochMillis)

    override suspend fun updateStreamingMessage(
        messageId: Long,
        content: String,
        nowEpochMillis: Long,
    ): Boolean = store.updateStreamingMessage(messageId, content, nowEpochMillis)

    override suspend fun finishAssistantMessage(
        messageId: Long,
        content: String,
        status: ChatMessageStatus,
        tokenCount: Int?,
        errorCode: String?,
        nowEpochMillis: Long,
    ): Boolean {
        require(status in TERMINAL_ASSISTANT_STATUSES) {
            "Assistant completion requires a terminal status"
        }
        require(tokenCount == null || tokenCount >= 0) { "Token count must not be negative" }
        require(status == ChatMessageStatus.Failed || errorCode == null) {
            "Only failed messages may carry an error code"
        }
        return store.finishAssistantMessage(
            messageId = messageId,
            content = content,
            status = status,
            tokenCount = tokenCount,
            errorCode = errorCode,
            nowEpochMillis = nowEpochMillis,
        )
    }

    override suspend fun reconcileInterrupted(nowEpochMillis: Long): Int =
        store.reconcileInterrupted(nowEpochMillis)

    private companion object {
        val TERMINAL_ASSISTANT_STATUSES = setOf(
            ChatMessageStatus.Completed,
            ChatMessageStatus.Stopped,
            ChatMessageStatus.Failed,
        )
    }
}
