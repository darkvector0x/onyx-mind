package com.onyxmind.app

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.onyxmind.app.data.chat.ChatDatabase
import com.onyxmind.app.data.chat.DefaultChatRepository
import com.onyxmind.app.data.chat.RoomChatStore
import com.onyxmind.app.domain.chat.ChatMessageStatus
import com.onyxmind.app.domain.chat.ChatSnapshot
import com.onyxmind.app.domain.chat.ChatStatus
import com.onyxmind.app.domain.chat.GenerationSnapshot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChatDatabaseTest {
    private lateinit var context: Context
    private lateinit var database: ChatDatabase

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, ChatDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun multipleChatsMessagesTitlesAndSnapshotsSurviveReopen() = runBlocking {
        val databaseName = "chat-persistence-test.db"
        context.deleteDatabase(databaseName)
        try {
            val firstDatabase = Room.databaseBuilder(context, ChatDatabase::class.java, databaseName).build()
            val repository = DefaultChatRepository(RoomChatStore(firstDatabase))
            val first = repository.createChat(snapshot("model-a"), 1L)
            val second = repository.createChat(snapshot("model-b", null), 2L)
            repository.appendUserMessage(first.id, "Erste Frage", 3L)
            repository.appendUserMessage(first.id, "Zweite Frage", 4L)
            repository.appendUserMessage(second.id, "Anderer Chat", 5L)
            val firstId = first.id
            val secondId = second.id
            firstDatabase.close()

            val reopened = Room.databaseBuilder(context, ChatDatabase::class.java, databaseName).build()
            try {
                val restored = DefaultChatRepository(RoomChatStore(reopened))
                assertEquals(listOf(secondId, firstId), restored.observeChats().first().map { it.id })
                assertEquals("Erste Frage", restored.getChat(firstId)?.title)
                assertEquals("Anderer Chat", restored.getChat(secondId)?.title)
                assertEquals(listOf(0L, 1L), restored.getMessages(firstId).map { it.sequenceNumber })
                assertEquals("model-a", restored.getChat(firstId)?.snapshot?.modelId)
                assertEquals(4096, restored.getChat(firstId)?.snapshot?.generation?.contextLength)
                assertEquals(null, restored.getChat(secondId)?.snapshot?.modelRevision)
            } finally {
                reopened.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun terminalMessageRejectsLateStreamingUpdates() = runBlocking {
        val repository = DefaultChatRepository(RoomChatStore(database))
        val chat = repository.createChat(snapshot(), 1L)
        val message = repository.startAssistantMessage(chat.id, 2L)
        repository.updateStreamingMessage(message.id, "Teil", 3L)
        repository.finishAssistantMessage(
            message.id, "Fertig", ChatMessageStatus.Completed, 4, null, 4L,
        )

        assertFalse(repository.updateStreamingMessage(message.id, "Spät", 5L))
        assertEquals("Fertig", repository.getMessages(chat.id).single().content)
        assertEquals(ChatStatus.Completed, repository.getChat(chat.id)?.status)
    }

    @Test
    fun startupRecoveryMarksOnlyStreamingRowsInterrupted() = runBlocking {
        val repository = DefaultChatRepository(RoomChatStore(database))
        val active = repository.createChat(snapshot(), 1L)
        val streaming = repository.startAssistantMessage(active.id, 2L)
        repository.updateStreamingMessage(streaming.id, "Teil", 3L)
        val done = repository.createChat(snapshot("other"), 4L)
        val completed = repository.startAssistantMessage(done.id, 5L)
        repository.finishAssistantMessage(
            completed.id, "Fertig", ChatMessageStatus.Completed, 2, null, 6L,
        )

        assertEquals(1, repository.reconcileInterrupted(10L))
        assertEquals(ChatMessageStatus.Interrupted, repository.getMessages(active.id).single().status)
        assertEquals("ProcessInterrupted", repository.getChat(active.id)?.lastErrorCode)
        assertEquals(ChatStatus.Interrupted, repository.getChat(active.id)?.status)
        assertEquals(ChatStatus.Completed, repository.getChat(done.id)?.status)
    }

    private fun snapshot(modelId: String = "model", revision: String? = "revision") = ChatSnapshot(
        modelId = modelId,
        modelRevision = revision,
        systemPrompt = "System",
        generation = GenerationSnapshot(4096, 1024, 0.7f, 0.9f, 0xFFFFFFFFL),
    )
}
