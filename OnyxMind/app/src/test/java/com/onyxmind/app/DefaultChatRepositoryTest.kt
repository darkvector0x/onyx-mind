package com.onyxmind.app

import com.onyxmind.app.data.chat.DefaultChatRepository
import com.onyxmind.app.domain.chat.Chat
import com.onyxmind.app.domain.chat.ChatMessage
import com.onyxmind.app.domain.chat.ChatMessageRole
import com.onyxmind.app.domain.chat.ChatMessageStatus
import com.onyxmind.app.domain.chat.ChatSnapshot
import com.onyxmind.app.domain.chat.ChatStatus
import com.onyxmind.app.domain.chat.ChatStore
import com.onyxmind.app.domain.chat.DEFAULT_CHAT_TITLE
import com.onyxmind.app.domain.chat.GenerationSnapshot
import com.onyxmind.app.domain.chat.deriveChatTitle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultChatRepositoryTest {
    @Test
    fun titleIsNormalizedAndTruncatedWithoutSplittingUnicode() {
        assertEquals("Hallo zusammen", deriveChatTitle("  Hallo\n   zusammen  "))
        assertEquals(DEFAULT_CHAT_TITLE, deriveChatTitle(" \n "))
        val title = deriveChatTitle("😀".repeat(60))
        assertEquals(48, title.codePointCount(0, title.length))
        assertTrue(title.endsWith("…"))
        assertEquals(47, title.dropLast(1).codePointCount(0, title.dropLast(1).length))
    }

    @Test
    fun multipleChatsRetainTheirOwnSnapshotsAndOrdering() = runTest {
        val repository = repository()
        val first = repository.createChat(snapshot(modelId = "model-a"), 10L)
        val second = repository.createChat(
            snapshot(modelId = "model-b", modelRevision = null, seed = 99L),
            20L,
        )

        assertEquals(listOf(second.id, first.id), repository.observeChats().current().map { it.id })
        assertEquals(second.id, repository.getLatestChat()?.id)
        assertEquals("model-a", repository.getChat(first.id)?.snapshot?.modelId)
        assertEquals(0xFFFFFFFFL, repository.getChat(first.id)?.snapshot?.generation?.seed)
        assertNull(repository.getChat(second.id)?.snapshot?.modelRevision)
        assertEquals(99L, repository.getChat(second.id)?.snapshot?.generation?.seed)
    }

    @Test
    fun firstUserMessageSetsTitleAndSequenceWithoutRenamingLater() = runTest {
        val repository = repository()
        val chat = repository.createChat(snapshot(), 1L)
        val first = repository.appendUserMessage(chat.id, "  Erste\nFrage  ", 2L)
        val assistant = repository.startAssistantMessage(chat.id, 3L)
        repository.finishAssistantMessage(
            assistant.id, "Antwort", ChatMessageStatus.Completed, 3, null, 4L,
        )
        val second = repository.appendUserMessage(chat.id, "Spätere Frage", 5L)

        assertEquals("Erste Frage", repository.getChat(chat.id)?.title)
        assertEquals(listOf(0L, 1L, 2L), repository.getMessages(chat.id).map { it.sequenceNumber })
        assertEquals(ChatMessageStatus.Completed, first.status)
        assertEquals(ChatMessageRole.User, second.role)
    }

    @Test
    fun streamingCompletionStoresContentTokenCountAndChatStatus() = runTest {
        val repository = repository()
        val chat = repository.createChat(snapshot(), 1L)
        val message = repository.startAssistantMessage(chat.id, 2L)

        assertTrue(repository.updateStreamingMessage(message.id, "Teil", 3L))
        assertTrue(repository.updateStreamingMessage(message.id, "Teilantwort", 4L))
        assertTrue(
            repository.finishAssistantMessage(
                message.id, "Teilantwort", ChatMessageStatus.Completed, 7, null, 5L,
            ),
        )

        val stored = repository.getMessages(chat.id).single()
        assertEquals(ChatMessageStatus.Completed, stored.status)
        assertEquals("Teilantwort", stored.content)
        assertEquals(7, stored.tokenCount)
        assertEquals(ChatStatus.Completed, repository.getChat(chat.id)?.status)
        assertFalse(repository.updateStreamingMessage(message.id, "spät", 6L))
        assertEquals("Teilantwort", repository.getMessages(chat.id).single().content)
    }

    @Test
    fun stoppedAndFailedResponsesRetainPartialContentAndErrorInformation() = runTest {
        val repository = repository()
        val stoppedChat = repository.createChat(snapshot("model-a"), 1L)
        val stopped = repository.startAssistantMessage(stoppedChat.id, 2L)
        repository.finishAssistantMessage(
            stopped.id, "Teil", ChatMessageStatus.Stopped, null, null, 3L,
        )
        val failedChat = repository.createChat(snapshot("model-b"), 4L)
        val failed = repository.startAssistantMessage(failedChat.id, 5L)
        repository.finishAssistantMessage(
            failed.id, "Fragment", ChatMessageStatus.Failed, null, "GenerationFailed", 6L,
        )

        assertEquals("Teil", repository.getMessages(stoppedChat.id).single().content)
        assertEquals(ChatStatus.Stopped, repository.getChat(stoppedChat.id)?.status)
        assertEquals(ChatMessageStatus.Failed, repository.getMessages(failedChat.id).single().status)
        assertEquals("Fragment", repository.getMessages(failedChat.id).single().content)
        assertEquals("GenerationFailed", repository.getChat(failedChat.id)?.lastErrorCode)
    }

    @Test
    fun startupReconciliationInterruptsOnlyStreamingWork() = runTest {
        val repository = repository()
        val interruptedChat = repository.createChat(snapshot(), 1L)
        val streaming = repository.startAssistantMessage(interruptedChat.id, 2L)
        repository.updateStreamingMessage(streaming.id, "Vor Abbruch", 3L)
        val completedChat = repository.createChat(snapshot("other"), 4L)
        val completed = repository.startAssistantMessage(completedChat.id, 5L)
        repository.finishAssistantMessage(
            completed.id, "Fertig", ChatMessageStatus.Completed, 2, null, 6L,
        )

        assertEquals(1, repository.reconcileInterrupted(10L))
        assertEquals(0, repository.reconcileInterrupted(11L))
        val interrupted = repository.getMessages(interruptedChat.id).single()
        assertEquals(ChatMessageStatus.Interrupted, interrupted.status)
        assertEquals("ProcessInterrupted", interrupted.errorCode)
        assertEquals("Vor Abbruch", interrupted.content)
        assertEquals(ChatStatus.Interrupted, repository.getChat(interruptedChat.id)?.status)
        assertEquals(ChatStatus.Completed, repository.getChat(completedChat.id)?.status)
        assertEquals(ChatMessageStatus.Completed, repository.getMessages(completedChat.id).single().status)
    }

    @Test
    fun invalidTerminalTransitionsAndBlankUserMessagesAreRejected() = runTest {
        val repository = repository()
        val chat = repository.createChat(snapshot(), 1L)
        val message = repository.startAssistantMessage(chat.id, 2L)

        expectInvalid { repository.appendUserMessage(chat.id, " ", 3L) }
        expectInvalid {
            repository.finishAssistantMessage(
                message.id, "", ChatMessageStatus.Streaming, null, null, 4L,
            )
        }
        expectInvalid {
            repository.finishAssistantMessage(
                message.id, "", ChatMessageStatus.Completed, -1, null, 5L,
            )
        }
    }

    private suspend fun expectInvalid(block: suspend () -> Unit) {
        val result = runCatching { block() }
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    private fun repository() = DefaultChatRepository(InMemoryChatStore())

    private fun snapshot(
        modelId: String = "qwen25_15b_q4km",
        modelRevision: String? = "36d335ab94cb641e885c327f110600342663eee2",
        seed: Long = 0xFFFFFFFFL,
    ) = ChatSnapshot(
        modelId = modelId,
        modelRevision = modelRevision,
        systemPrompt = "Antworte kurz.",
        generation = GenerationSnapshot(4096, 1024, 0.7f, 0.9f, seed),
    )

    private suspend fun Flow<List<Chat>>.current(): List<Chat> = first()


}
