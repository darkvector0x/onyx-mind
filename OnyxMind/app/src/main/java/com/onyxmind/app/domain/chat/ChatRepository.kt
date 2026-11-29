package com.onyxmind.app.domain.chat

import kotlinx.coroutines.flow.Flow

interface ChatRepository {
    fun observeChats(): Flow<List<Chat>>

    fun observeMessages(chatId: Long): Flow<List<ChatMessage>>

    suspend fun getChat(chatId: Long): Chat?

    suspend fun getLatestChat(): Chat?

    suspend fun getMessages(chatId: Long): List<ChatMessage>

    suspend fun createChat(snapshot: ChatSnapshot, nowEpochMillis: Long): Chat

    suspend fun appendUserMessage(
        chatId: Long,
        content: String,
        nowEpochMillis: Long,
    ): ChatMessage

    suspend fun startAssistantMessage(chatId: Long, nowEpochMillis: Long): ChatMessage

    suspend fun updateStreamingMessage(
        messageId: Long,
        content: String,
        nowEpochMillis: Long,
    ): Boolean

    suspend fun finishAssistantMessage(
        messageId: Long,
        content: String,
        status: ChatMessageStatus,
        tokenCount: Int? = null,
        errorCode: String? = null,
        nowEpochMillis: Long,
    ): Boolean

    /** Marks work left behind by a previous process as interrupted. */
    suspend fun reconcileInterrupted(nowEpochMillis: Long): Int
}

/** Persistence operations used by the platform-independent repository. */
interface ChatStore {
    fun observeChats(): Flow<List<Chat>>

    fun observeMessages(chatId: Long): Flow<List<ChatMessage>>

    suspend fun getChat(chatId: Long): Chat?

    suspend fun getLatestChat(): Chat?

    suspend fun getMessages(chatId: Long): List<ChatMessage>

    suspend fun createChat(chat: Chat): Chat

    suspend fun appendUserMessage(
        chatId: Long,
        content: String,
        title: String,
        nowEpochMillis: Long,
    ): ChatMessage

    suspend fun startAssistantMessage(chatId: Long, nowEpochMillis: Long): ChatMessage

    suspend fun updateStreamingMessage(
        messageId: Long,
        content: String,
        nowEpochMillis: Long,
    ): Boolean

    suspend fun finishAssistantMessage(
        messageId: Long,
        content: String,
        status: ChatMessageStatus,
        tokenCount: Int?,
        errorCode: String?,
        nowEpochMillis: Long,
    ): Boolean

    suspend fun reconcileInterrupted(nowEpochMillis: Long): Int
}
