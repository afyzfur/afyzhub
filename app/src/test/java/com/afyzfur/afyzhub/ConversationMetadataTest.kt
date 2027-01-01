package com.afyzfur.afyzhub

import androidx.lifecycle.ViewModelStore
import com.afyzfur.afyzhub.data.remote.provider.*
import com.afyzfur.afyzhub.data.repository.ChatRepository
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.*
import com.afyzfur.afyzhub.domain.usecase.*
import com.afyzfur.afyzhub.ui.chat.ChatViewModel
import com.afyzfur.afyzhub.ui.chat.conversationMetadataText
import com.afyzfur.afyzhub.util.Constants
import java.lang.reflect.Proxy
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationMetadataTest {
    private class Fixture {
        val history = MutableStateFlow<List<Message>>(emptyList())
        val items = MutableStateFlow(listOf(ConversationItem(1, "原题", 100, null, null)))
        var modelCalls = 0
        var invalid = false
        val client = object : ChatClient {
            override suspend fun complete(turns: List<ChatTurn>, settings: AppSettings): CompletionResult {
                modelCalls++
                return CompletionResult(if (invalid) "invalid" else if (turns.first().content.contains("JSON"))
                    """{"title":"刷新标题","summary":"刷新简介"}""" else "自动摘要")
            }
            override fun stream(turns: List<ChatTurn>, settings: AppSettings): Flow<StreamEvent> = emptyFlow()
            override suspend fun listModels(settings: AppSettings) = emptyList<String>()
        }
        @Suppress("UNCHECKED_CAST")
        val repository = Proxy.newProxyInstance(ChatRepository::class.java.classLoader, arrayOf(ChatRepository::class.java)) { _, method, args ->
            when (method.name.substringBefore('-')) {
                "getMessagesByConversationId" -> history
                "conversationSettings" -> flowOf(AppSettings(apiKey = "test"))
                "getConversationItems" -> items
                "settleInterrupted" -> Unit
                "renameConversation" -> { items.value = items.value.map { it.copy(title = args!![1] as String) }; Unit }
                "updateSummary" -> { items.value = items.value.map { it.copy(summary = args!![1] as String) }; Unit }
                "updateNote" -> { items.value = items.value.map { it.copy(note = args!![1] as String?) }; Unit }
                "sendMessage" -> {
                    val user = Message(history.value.size.toLong() + 1, 1, args!![1] as String, Constants.ROLE_USER, createdAt = 0)
                    val reply = Message(user.id + 1, 1, "回答", Constants.ROLE_ASSISTANT, createdAt = 0)
                    history.value += listOf(user, reply)
                    reply // suspend Result<Message> uses the unboxed success value on the JVM
                }
                else -> error("Unexpected repository call ${method.name}")
            }
        } as ChatRepository
        val title = GenerateTitleUseCase(ChatClientRegistry(mapOf(AiProvider.DEFAULT to client)), object : SettingsProvider {
            override suspend fun current() = AppSettings(apiKey = "test")
        })
        fun vm() = ChatViewModel(repository, SendMessageUseCase(repository), title)
    }
    @Test fun firstUserTurnGeneratesOnceEvenWithOpeningAndSubsequentTurnsNeverOverwrite() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler)); val owner = ViewModelStore()
        try {
            val f = Fixture(); f.history.value = listOf(Message(1, 1, "开场白", Constants.ROLE_ASSISTANT, createdAt = 0))
            val vm = f.vm(); owner.put("vm", vm)
            vm.loadMessages(1); runCurrent(); vm.sendMessage("首句") { 1 }; runCurrent()
            assertEquals(2, f.modelCalls)
            f.items.value = f.items.value.map { it.copy(title = "手动标题", note = "手动简介") }
            vm.sendMessage("后续问题") { 1 }; runCurrent()
            assertEquals(2, f.modelCalls)
            assertEquals("手动标题", f.items.value.single().title)
            assertEquals("手动简介", f.items.value.single().note)
        } finally { owner.clear(); Dispatchers.resetMain() }
    }
    @Test fun explicitRefreshReplacesDisplayedDescriptionAndFailurePreservesIt() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler)); val owner = ViewModelStore()
        try {
            val f = Fixture(); val vm = f.vm(); owner.put("vm", vm)
            f.history.value = listOf(Message(1, 1, "问题", Constants.ROLE_USER, createdAt = 0))
            f.items.value = f.items.value.map { it.copy(note = "手动简介") }
            vm.regenerateConversationMetadata(1); vm.regenerateConversationMetadata(1); runCurrent()
            assertEquals(1, f.modelCalls); assertTrue(vm.metadataBusy.value.isEmpty())
            assertEquals("刷新标题", f.items.value.single().title)
            assertEquals("刷新简介", f.items.value.single().summary)
            assertNull(f.items.value.single().note)
            val before = f.items.value
            f.invalid = true; vm.regenerateConversationMetadata(1); runCurrent()
            assertEquals(before, f.items.value); assertNotNull(vm.metadataError.value)
        } finally { owner.clear(); Dispatchers.resetMain() }
    }
    @Test fun transcriptExcludesOpeningReasoningAndFailedAndKeepsFirstAndRecentContext() {
        fun msg(id: Long, text: String, role: String, status: String = Constants.STATUS_SUCCESS) =
            Message(id, 1, text, role, status = status, createdAt = 0)
        val history = listOf(msg(1, "opening", Constants.ROLE_ASSISTANT), msg(2, "first", Constants.ROLE_USER),
            msg(3, "<think>secret</think>answer", Constants.ROLE_ASSISTANT),
            msg(4, "failed", Constants.ROLE_USER, Constants.STATUS_FAILED))
        val text = conversationMetadataText(history)
        assertFalse(text.contains("opening")); assertFalse(text.contains("secret")); assertFalse(text.contains("failed"))
        assertTrue(text.contains("answer"))
        val long = conversationMetadataText(history + (5L..30L).map { msg(it, "x".repeat(2000), Constants.ROLE_USER) } + msg(31, "recent", Constants.ROLE_USER))
        assertTrue(long.length <= 14000); assertTrue(long.contains("first")); assertTrue(long.contains("recent"))
    }
}