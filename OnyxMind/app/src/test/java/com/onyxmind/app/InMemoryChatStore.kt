package com.onyxmind.app

import com.onyxmind.app.data.chat.DefaultChatRepository
import com.onyxmind.app.domain.chat.Chat
import com.onyxmind.app.domain.chat.ChatMessage
import com.onyxmind.app.domain.chat.ChatMessageRole
import com.onyxmind.app.domain.chat.ChatMessageStatus
import com.onyxmind.app.domain.chat.ChatStatus
import com.onyxmind.app.domain.chat.ChatStore
import com.onyxmind.app.domain.chat.DEFAULT_CHAT_TITLE
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

internal fun inMemoryChatRepository() = DefaultChatRepository(InMemoryChatStore())

internal class InMemoryChatStore : ChatStore {
    private val chats = MutableStateFlow<List<Chat>>(emptyList())
    private val messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    private var nextChatId = 1L
    private var nextMessageId = 1L

    override fun observeChats(): Flow<List<Chat>> = chats

    override fun observeMessages(chatId: Long): Flow<List<ChatMessage>> =
        messages.map { all -> all.filter { it.chatId == chatId }.sortedBy { it.sequenceNumber } }

    override suspend fun getChat(chatId: Long): Chat? = chats.value.firstOrNull { it.id == chatId }

    override suspend fun getLatestChat(): Chat? = chats.value.firstOrNull()

    override suspend fun getMessages(chatId: Long): List<ChatMessage> =
        messages.value.filter { it.chatId == chatId }.sortedBy { it.sequenceNumber }

    override suspend fun createChat(chat: Chat): Chat {
        val stored = chat.copy(id = nextChatId++)
        chats.update { current -> listOf(stored) + current }
        return stored
    }

    override suspend fun appendUserMessage(
        chatId: Long,
        content: String,
        title: String,
        nowEpochMillis: Long,
    ): ChatMessage {
        val chat = requireNotNull(getChat(chatId))
        val message = newMessage(
            chatId, content, nowEpochMillis, ChatMessageRole.User, ChatMessageStatus.Completed,
        )
        messages.update { it + message }
        chats.update { current ->
            current.map {
                if (it.id == chatId) it.copy(
                    title = if (chat.title == DEFAULT_CHAT_TITLE) title else chat.title,
                    status = ChatStatus.Active,
                    lastErrorCode = null,
                    updatedAtEpochMillis = nowEpochMillis,
                ) else it
            }.sorted()
        }
        return message
    }

    override suspend fun startAssistantMessage(chatId: Long, nowEpochMillis: Long): ChatMessage {
        requireNotNull(getChat(chatId))
        val message = newMessage(
            chatId, "", nowEpochMillis, ChatMessageRole.Assistant, ChatMessageStatus.Streaming,
        )
        messages.update { it + message }
        chats.update { current ->
            current.map {
                if (it.id == chatId) it.copy(
                    status = ChatStatus.Generating,
                    lastErrorCode = null,
                    updatedAtEpochMillis = nowEpochMillis,
                ) else it
            }.sorted()
        }
        return message
    }

    override suspend fun updateStreamingMessage(
        messageId: Long,
        content: String,
        nowEpochMillis: Long,
    ): Boolean {
        val existing = messages.value.firstOrNull { it.id == messageId }
            ?: return false
        if (existing.status != ChatMessageStatus.Streaming) return false
        messages.update { current ->
            current.map { if (it.id == messageId) it.copy(content = content) else it }
        }
        touch(existing.chatId, nowEpochMillis)
        return true
    }

    override suspend fun finishAssistantMessage(
        messageId: Long,
        content: String,
        status: ChatMessageStatus,
        tokenCount: Int?,
        errorCode: String?,
        nowEpochMillis: Long,
    ): Boolean {
        val existing = messages.value.firstOrNull { it.id == messageId }
            ?: return false
        if (existing.status != ChatMessageStatus.Streaming) return false
        messages.update { current ->
            current.map {
                if (it.id == messageId) it.copy(
                    content = content,
                    status = status,
                    errorCode = errorCode,
                    tokenCount = tokenCount,
                ) else it
            }
        }
        chats.update { current ->
            current.map {
                if (it.id == existing.chatId) it.copy(
                    status = when (status) {
                        ChatMessageStatus.Streaming -> ChatStatus.Generating
                        ChatMessageStatus.Completed -> ChatStatus.Completed
                        ChatMessageStatus.Stopped -> ChatStatus.Stopped
                        ChatMessageStatus.Interrupted -> ChatStatus.Interrupted
                        ChatMessageStatus.Failed -> ChatStatus.Failed
                    },
                    lastErrorCode = errorCode,
                    updatedAtEpochMillis = nowEpochMillis,
                ) else it
            }.sorted()
        }
        return true
    }

    override suspend fun reconcileInterrupted(nowEpochMillis: Long): Int {
        val count = messages.value.count { it.status == ChatMessageStatus.Streaming }
        messages.update { current ->
            current.map {
                if (it.status == ChatMessageStatus.Streaming) it.copy(
                    status = ChatMessageStatus.Interrupted,
                    errorCode = "ProcessInterrupted",
                ) else it
            }
        }
        chats.update { current ->
            current.map {
                if (it.status == ChatStatus.Generating) it.copy(
                    status = ChatStatus.Interrupted,
                    lastErrorCode = "ProcessInterrupted",
                    updatedAtEpochMillis = nowEpochMillis,
                ) else it
            }.sorted()
        }
        return count
    }

    private fun newMessage(
        chatId: Long,
        content: String,
        now: Long,
        role: ChatMessageRole,
        status: ChatMessageStatus,
    ) = ChatMessage(
        id = nextMessageId++,
        chatId = chatId,
        role = role,
        content = content,
        createdAtEpochMillis = now,
        sequenceNumber = messages.value.count { it.chatId == chatId }.toLong(),
        status = status,
        errorCode = null,
        tokenCount = null,
    )

    private fun touch(chatId: Long, now: Long) {
        chats.update { current ->
            current.map {
                if (it.id == chatId) it.copy(updatedAtEpochMillis = now) else it
            }.sorted()
        }
    }

    private fun List<Chat>.sorted(): List<Chat> =
        sortedWith(compareByDescending<Chat> { it.updatedAtEpochMillis }.thenByDescending { it.id })
}
