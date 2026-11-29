package com.onyxmind.app.data.chat

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.onyxmind.app.domain.chat.Chat
import com.onyxmind.app.domain.chat.ChatMessage
import com.onyxmind.app.domain.chat.ChatMessageRole
import com.onyxmind.app.domain.chat.ChatMessageStatus
import com.onyxmind.app.domain.chat.ChatSnapshot
import com.onyxmind.app.domain.chat.ChatStatus
import com.onyxmind.app.domain.chat.ChatStore
import com.onyxmind.app.domain.chat.DEFAULT_CHAT_TITLE
import com.onyxmind.app.domain.chat.GenerationSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val modelId: String,
    val modelRevision: String?,
    val systemPrompt: String?,
    val contextLength: Int,
    val maxTokens: Int,
    val temperature: Float,
    val topP: Float,
    val seed: Long,
    val status: String,
    val lastErrorCode: String?,
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatEntity::class,
            parentColumns = ["id"],
            childColumns = ["chatId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["chatId"]),
        Index(value = ["chatId", "sequenceNumber"], unique = true),
    ],
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val chatId: Long,
    val role: String,
    val content: String,
    val createdAtEpochMillis: Long,
    val sequenceNumber: Long,
    val status: String,
    val errorCode: String?,
    val tokenCount: Int?,
)

@Dao
interface ChatDao {
    @Insert
    suspend fun insertChat(chat: ChatEntity): Long

    @Insert
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("SELECT * FROM chats ORDER BY updatedAtEpochMillis DESC, id DESC")
    fun observeChats(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM chats WHERE id = :chatId")
    suspend fun getChat(chatId: Long): ChatEntity?

    @Query("SELECT * FROM chats ORDER BY updatedAtEpochMillis DESC, id DESC LIMIT 1")
    suspend fun getLatestChat(): ChatEntity?

    @Query(
        "SELECT * FROM chat_messages WHERE chatId = :chatId " +
            "ORDER BY sequenceNumber ASC, id ASC",
    )
    fun observeMessages(chatId: Long): Flow<List<ChatMessageEntity>>

    @Query(
        "SELECT * FROM chat_messages WHERE chatId = :chatId " +
            "ORDER BY sequenceNumber ASC, id ASC",
    )
    suspend fun getMessages(chatId: Long): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE id = :messageId")
    suspend fun getMessage(messageId: Long): ChatMessageEntity?

    @Query("SELECT MAX(sequenceNumber) FROM chat_messages WHERE chatId = :chatId")
    suspend fun getLastSequenceNumber(chatId: Long): Long?

    @Query(
        "UPDATE chats SET title = :title, status = 'Active', lastErrorCode = NULL, " +
            "updatedAtEpochMillis = :now WHERE id = :chatId",
    )
    suspend fun updateChatAfterUserMessage(chatId: Long, title: String, now: Long)

    @Query(
        "UPDATE chats SET status = 'Generating', lastErrorCode = NULL, " +
            "updatedAtEpochMillis = :now WHERE id = :chatId",
    )
    suspend fun markChatGenerating(chatId: Long, now: Long)

    @Query("UPDATE chats SET updatedAtEpochMillis = :now WHERE id = :chatId")
    suspend fun touchChat(chatId: Long, now: Long)

    @Query(
        "UPDATE chat_messages SET content = :content " +
            "WHERE id = :messageId AND status = 'Streaming'",
    )
    suspend fun updateStreamingContent(messageId: Long, content: String): Int

    @Query(
        "UPDATE chat_messages SET content = :content, status = :status, " +
            "errorCode = :errorCode, tokenCount = :tokenCount " +
            "WHERE id = :messageId AND status = 'Streaming'",
    )
    suspend fun finishStreamingMessage(
        messageId: Long,
        content: String,
        status: String,
        errorCode: String?,
        tokenCount: Int?,
    ): Int

    @Query(
        "UPDATE chats SET status = :status, lastErrorCode = :errorCode, " +
            "updatedAtEpochMillis = :now WHERE id = :chatId",
    )
    suspend fun finishChat(chatId: Long, status: String, errorCode: String?, now: Long)

    @Query(
        "UPDATE chat_messages SET status = 'Interrupted', errorCode = :errorCode " +
            "WHERE status = 'Streaming'",
    )
    suspend fun markStreamingMessagesInterrupted(errorCode: String): Int

    @Query(
        "UPDATE chats SET status = 'Interrupted', lastErrorCode = :errorCode, " +
            "updatedAtEpochMillis = :now WHERE status = 'Generating'",
    )
    suspend fun markGeneratingChatsInterrupted(errorCode: String, now: Long): Int
}

@Database(entities = [ChatEntity::class, ChatMessageEntity::class], version = 1, exportSchema = false)
abstract class ChatDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao

    companion object {
        fun create(context: Context): ChatDatabase = Room.databaseBuilder(
            context.applicationContext,
            ChatDatabase::class.java,
            "onyx_mind_chats.db",
        ).build()
    }
}

class RoomChatStore(
    private val database: ChatDatabase,
) : ChatStore {
    private val dao = database.chatDao()

    override fun observeChats(): Flow<List<Chat>> =
        dao.observeChats().map { chats -> chats.map(ChatEntity::toDomain) }

    override fun observeMessages(chatId: Long): Flow<List<ChatMessage>> =
        dao.observeMessages(chatId).map { messages -> messages.map(ChatMessageEntity::toDomain) }

    override suspend fun getChat(chatId: Long): Chat? = dao.getChat(chatId)?.toDomain()

    override suspend fun getLatestChat(): Chat? = dao.getLatestChat()?.toDomain()

    override suspend fun getMessages(chatId: Long): List<ChatMessage> =
        dao.getMessages(chatId).map(ChatMessageEntity::toDomain)

    override suspend fun createChat(chat: Chat): Chat = database.withTransaction {
        val id = dao.insertChat(chat.toEntity())
        check(id > 0L) { "Room did not create a chat ID" }
        chat.copy(id = id)
    }

    override suspend fun appendUserMessage(
        chatId: Long,
        content: String,
        title: String,
        nowEpochMillis: Long,
    ): ChatMessage = database.withTransaction {
        val chat = requireNotNull(dao.getChat(chatId)) { "Chat does not exist: $chatId" }
        val sequenceNumber = (dao.getLastSequenceNumber(chatId) ?: -1L) + 1L
        val entity = ChatMessageEntity(
            chatId = chatId,
            role = ChatMessageRole.User.name,
            content = content,
            createdAtEpochMillis = nowEpochMillis,
            sequenceNumber = sequenceNumber,
            status = ChatMessageStatus.Completed.name,
            errorCode = null,
            tokenCount = null,
        )
        val id = dao.insertMessage(entity)
        dao.updateChatAfterUserMessage(
            chatId = chatId,
            title = if (chat.title == DEFAULT_CHAT_TITLE) title else chat.title,
            now = nowEpochMillis,
        )
        entity.copy(id = id).toDomain()
    }

    override suspend fun startAssistantMessage(chatId: Long, nowEpochMillis: Long): ChatMessage =
        database.withTransaction {
            requireNotNull(dao.getChat(chatId)) { "Chat does not exist: $chatId" }
            val sequenceNumber = (dao.getLastSequenceNumber(chatId) ?: -1L) + 1L
            val entity = ChatMessageEntity(
                chatId = chatId,
                role = ChatMessageRole.Assistant.name,
                content = "",
                createdAtEpochMillis = nowEpochMillis,
                sequenceNumber = sequenceNumber,
                status = ChatMessageStatus.Streaming.name,
                errorCode = null,
                tokenCount = null,
            )
            val id = dao.insertMessage(entity)
            dao.markChatGenerating(chatId, nowEpochMillis)
            entity.copy(id = id).toDomain()
        }

    override suspend fun updateStreamingMessage(
        messageId: Long,
        content: String,
        nowEpochMillis: Long,
    ): Boolean = database.withTransaction {
        val message = dao.getMessage(messageId) ?: return@withTransaction false
        val updated = dao.updateStreamingContent(messageId, content) == 1
        if (updated) dao.touchChat(message.chatId, nowEpochMillis)
        updated
    }

    override suspend fun finishAssistantMessage(
        messageId: Long,
        content: String,
        status: ChatMessageStatus,
        tokenCount: Int?,
        errorCode: String?,
        nowEpochMillis: Long,
    ): Boolean = database.withTransaction {
        val message = dao.getMessage(messageId) ?: return@withTransaction false
        val updated = dao.finishStreamingMessage(
            messageId = messageId,
            content = content,
            status = status.name,
            errorCode = errorCode,
            tokenCount = tokenCount,
        ) == 1
        if (updated) {
            dao.finishChat(
                chatId = message.chatId,
                status = status.toChatStatus().name,
                errorCode = errorCode,
                now = nowEpochMillis,
            )
        }
        updated
    }

    override suspend fun reconcileInterrupted(nowEpochMillis: Long): Int =
        database.withTransaction {
            val count = dao.markStreamingMessagesInterrupted(PROCESS_INTERRUPTED_ERROR)
            dao.markGeneratingChatsInterrupted(PROCESS_INTERRUPTED_ERROR, nowEpochMillis)
            count
        }

    private companion object {
        const val PROCESS_INTERRUPTED_ERROR = "ProcessInterrupted"
    }
}

fun ChatEntity.toDomain(): Chat = Chat(
    id = id,
    title = title,
    createdAtEpochMillis = createdAtEpochMillis,
    updatedAtEpochMillis = updatedAtEpochMillis,
    snapshot = ChatSnapshot(
        modelId = modelId,
        modelRevision = modelRevision,
        systemPrompt = systemPrompt,
        generation = GenerationSnapshot(
            contextLength = contextLength,
            maxTokens = maxTokens,
            temperature = temperature,
            topP = topP,
            seed = seed,
        ),
    ),
    status = ChatStatus.valueOf(status),
    lastErrorCode = lastErrorCode,
)

fun ChatMessageEntity.toDomain(): ChatMessage = ChatMessage(
    id = id,
    chatId = chatId,
    role = ChatMessageRole.valueOf(role),
    content = content,
    createdAtEpochMillis = createdAtEpochMillis,
    sequenceNumber = sequenceNumber,
    status = ChatMessageStatus.valueOf(status),
    errorCode = errorCode,
    tokenCount = tokenCount,
)

fun Chat.toEntity(): ChatEntity = ChatEntity(
    id = id,
    title = title,
    createdAtEpochMillis = createdAtEpochMillis,
    updatedAtEpochMillis = updatedAtEpochMillis,
    modelId = snapshot.modelId,
    modelRevision = snapshot.modelRevision,
    systemPrompt = snapshot.systemPrompt,
    contextLength = snapshot.generation.contextLength,
    maxTokens = snapshot.generation.maxTokens,
    temperature = snapshot.generation.temperature,
    topP = snapshot.generation.topP,
    seed = snapshot.generation.seed,
    status = status.name,
    lastErrorCode = lastErrorCode,
)

private fun ChatMessageStatus.toChatStatus(): ChatStatus = when (this) {
    ChatMessageStatus.Streaming -> ChatStatus.Generating
    ChatMessageStatus.Completed -> ChatStatus.Completed
    ChatMessageStatus.Stopped -> ChatStatus.Stopped
    ChatMessageStatus.Interrupted -> ChatStatus.Interrupted
    ChatMessageStatus.Failed -> ChatStatus.Failed
}
