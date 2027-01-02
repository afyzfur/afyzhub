package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.local.entity.ConversationEntity
import com.afyzfur.afyzhub.data.remote.provider.ChatClient
import com.afyzfur.afyzhub.data.remote.provider.ChatClientRegistry
import com.afyzfur.afyzhub.data.remote.provider.ChatTurn
import com.afyzfur.afyzhub.data.remote.provider.CompletionResult
import com.afyzfur.afyzhub.data.remote.provider.StreamEvent
import com.afyzfur.afyzhub.data.remote.provider.TokenUsage
import com.afyzfur.afyzhub.data.repository.ChatRepositoryImpl
import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.data.settings.SettingsProvider
import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.util.Constants
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/**
 * 记录调用参数的假客户端。
 *
 * 同时覆盖一次性与流式两条路径，便于断言 Repository 走了哪一条。
 */
private class RecordingClient(
    private val reply: String? = "好的",
    private val error: Exception? = null,
    private val chunks: List<String> = emptyList(),
    private val failAfter: Int? = null,
    /** 可选的 token 用量，默认不返回以模拟不支持 usage 的服务 */
    private val usage: TokenUsage? = null
) : ChatClient {

    var completeTurns: List<ChatTurn>? = null
    var streamTurns: List<ChatTurn>? = null
    var usedSettings: AppSettings? = null

    override suspend fun complete(
        turns: List<ChatTurn>,
        settings: AppSettings
    ): CompletionResult {
        completeTurns = turns
        usedSettings = settings
        error?.let { throw it }
        return CompletionResult(content = reply.orEmpty(), usage = usage)
    }

    override fun stream(turns: List<ChatTurn>, settings: AppSettings): Flow<StreamEvent> {
        streamTurns = turns
        usedSettings = settings
        return flow {
            chunks.forEachIndexed { index, chunk ->
                if (failAfter != null && index == failAfter) {
                    throw IOException("连接中断")
                }
                emit(StreamEvent.TextDelta(chunk))
            }
            // 中断路径在上面就抛了，走到这里说明流正常结束
            emit(StreamEvent.Finished(usage))
        }
    }

    override suspend fun listModels(settings: AppSettings): List<String> = emptyList()
}

private class FixedSettings(private val settings: AppSettings) : SettingsProvider {
    override suspend fun current(): AppSettings = settings
}

class ChatRepositoryImplTest {

    private lateinit var messageDao: FakeMessageDao
    private lateinit var conversationDao: FakeConversationDao

    @Before
    fun setUp() {
        messageDao = FakeMessageDao()
        conversationDao = FakeConversationDao()
    }

    private suspend fun newConversation(): Long =
        conversationDao.insertConversation(ConversationEntity(title = "新对话"))

    /** 搜索服务的假传输：单测不联网，返回空页让搜索结果为空 */
    private object NoopTransport : com.afyzfur.afyzhub.data.remote.provider.Transport {
        override suspend fun getForText(
            baseUrl: String,
            path: String,
            headers: Map<String, String>,
            query: Map<String, String>,
            logContext: com.afyzfur.afyzhub.data.log.RequestLogContext
        ): String = ""

        override suspend fun postForText(
            baseUrl: String,
            path: String,
            headers: Map<String, String>,
            body: String,
            query: Map<String, String>,
            logContext: com.afyzfur.afyzhub.data.log.RequestLogContext
        ): String = ""

        override fun postForSse(
            baseUrl: String,
            path: String,
            headers: Map<String, String>,
            body: String,
            query: Map<String, String>,
            logContext: com.afyzfur.afyzhub.data.log.RequestLogContext
        ): kotlinx.coroutines.flow.Flow<String> = kotlinx.coroutines.flow.flowOf()
    }

    /** 默认关闭流式，让既有断言仍走一次性返回路径。 */
    private fun repository(
        client: ChatClient,
        settings: AppSettings = AppSettings(
            apiKey = "sk-test",
            model = "gpt-4o",
            streamEnabled = false
        )
    ) = ChatRepositoryImpl(
        conversationDao,
        messageDao,
        ChatClientRegistry(mapOf(settings.provider to client)),
        FixedSettings(settings),
        com.afyzfur.afyzhub.data.remote.provider.WebSearchService(NoopTransport)
    )

    @Test fun conversationModelUsesBoundCredentialsAndLeavesDefaultAloneUntilSend() = runTest {
        val raw = object : androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
            override val data = kotlinx.coroutines.flow.MutableStateFlow(androidx.datastore.preferences.core.emptyPreferences())
            override suspend fun updateData(transform: suspend (androidx.datastore.preferences.core.Preferences) -> androidx.datastore.preferences.core.Preferences) =
                transform(data.value).also { data.value = it }
        }
        val store = com.afyzfur.afyzhub.data.settings.SettingsRepository(raw, backgroundScope)
        val a = com.afyzfur.afyzhub.domain.model.ApiProfile("a", "A", apiKey = "test-a", model = "same", cachedModels = listOf("same", "other"), streamEnabled = false)
        val b = a.copy(id = "b", apiKey = "test-b")
        store.saveProfiles(com.afyzfur.afyzhub.domain.model.ApiProfileStore(listOf(a,b), "a"))
        val client = RecordingClient()
        fun reopen() = ChatRepositoryImpl(conversationDao, messageDao, ChatClientRegistry(mapOf(a.provider to client)), store,
            com.afyzfur.afyzhub.data.remote.provider.WebSearchService(NoopTransport))
        val repo = reopen()
        val first = repo.createConversation("A")
        repo.selectModel(null, "b", "same")
        val second = repo.createConversation("B")
        store.setThinkingEnabledForApi(true, "a")
        store.setThinkingGuidanceEnabledForApi(true, "b")
        val aSettings = checkNotNull(reopen().conversationSettings(first).first())
        val bSettings = checkNotNull(reopen().conversationSettings(second).first())
        assertTrue(aSettings.thinkingEnabled && !aSettings.thinkingGuidanceEnabled)
        assertTrue(!bSettings.thinkingEnabled && bSettings.thinkingGuidanceEnabled)
        assertEquals("a", aSettings.parameterBindingKey)
        assertEquals("b", store.current().parameterBindingKey)
        repo.sendMessage(first, "hello").getOrThrow()
        assertEquals("test-a", client.usedSettings?.apiKey)
        assertEquals("a", store.current().parameterBindingKey)
        assertEquals("test-b", repo.conversationSettings(second).first()?.apiKey)
        store.saveProfiles(com.afyzfur.afyzhub.domain.model.ApiProfileStore(listOf(a), "a"))
        assertEquals(null, repo.conversationSettings(second).first())
        assertTrue(repo.sendMessage(second, "blocked").isFailure)
    }

    @Test fun nestedRepliesReopenTheirOwnHistoryAndNeverLeakToRequests() = runTest {
        val client = RecordingClient("第一版")
        val repo = repository(client)
        val id = newConversation()
        val one = repo.sendMessage(id, "问题").getOrThrow()
        val nested = repo.sendMessage(id, "仅甲").getOrThrow()
        val alt = repo.regenerate(nested.id).getOrThrow()
        val other = RecordingClient("第二版")
        val reopened = repository(other)
        val two = reopened.regenerate(one.id).getOrThrow()
        assertEquals(listOf("问题"), other.completeTurns!!.map { it.content })
        reopened.sendMessage(id, "仅乙").getOrThrow()
        assertEquals(listOf("问题", "第二版", "仅乙"), other.completeTurns!!.map { it.content })
        repo.selectVersion(one.id)
        suspend fun path() = repo.getMessagesByConversationId(id).first()
        assertEquals(alt.id, path().last().id)
        assertEquals(listOf(one.id, two.id), path()[1].versions)
        assertEquals(listOf(nested.id, alt.id), path().last().versions)
        val removed = repo.rollbackTo(path()[2].id)
        assertEquals(one.id, path().last().id)
        repo.restoreMessages(removed)
        assertEquals(alt.id, path().last().id)
        repo.selectVersion(two.id)
        assertEquals("仅乙", path()[2].content)
        val failed = repository(RecordingClient(error = IOException("failed")))
        assertTrue(failed.regenerate(two.id).isFailure)
        assertEquals("仅乙", path()[2].content)
        assertFalse(path().first().isFailed)
        val before = path()
        reopened.translate(two.id)
        assertEquals(listOf("第二版"), other.completeTurns!!.filter { it.role == "user" }.map { it.content })
        assertEquals(before, path())
    }

    @Test fun firstDeltaIsObservableBeforeCompletionWithAndWithoutSearch() = runTest {
        for (search in listOf(false, true)) {
            val id = newConversation()
            val resume = kotlinx.coroutines.CompletableDeferred<Unit>()
            val finish = kotlinx.coroutines.CompletableDeferred<Unit>()
            val client = object : ChatClient by RecordingClient() {
                override fun stream(turns: List<ChatTurn>, settings: AppSettings) = flow<StreamEvent> {
                    emit(StreamEvent.TextDelta("第一段"))
                    resume.await()
                    emit(StreamEvent.TextDelta("第二段"))
                    finish.await()
                    emit(StreamEvent.Finished())
                }
            }
            val repo = repository(client, AppSettings(apiKey = "key", model = "qwen3", streamEnabled = true, webSearchEnabled = search))
            val sending = async { repo.sendMessage(id, "问题").getOrThrow() }
            val first = kotlinx.coroutines.withTimeout(2000) {
                repo.getMessagesByConversationId(id).first { messages ->
                    messages.any { !it.isFromUser && it.content == "第一段" && it.isSending }
                }.last()
            }
            assertEquals("qwen3", first.model)
            assertFalse(sending.isCompleted)
            resume.complete(Unit)
            kotlinx.coroutines.withTimeout(2000) {
                repo.getMessagesByConversationId(id).first { messages ->
                    messages.lastOrNull()?.let { it.content == "第一段第二段" && it.isSending } == true
                }
            }
            finish.complete(Unit)
            assertEquals("第一段第二段", sending.await().content)
            assertEquals(first.id, repo.getMessagesByConversationId(id).first().last().id)
        }
    }

    @Test fun splitSearchTagIsNotPublishedAsAnswerText() = runTest {
        val client = object : ChatClient by RecordingClient() {
            var requests = 0
            override fun stream(turns: List<ChatTurn>, settings: AppSettings) = flow<StreamEvent> {
                requests++
                if (requests == 1) {
                    emit(StreamEvent.TextDelta("<web_se"))
                    assertEquals("", messageDao.current.last().content)
                    emit(StreamEvent.TextDelta("arch>重庆今日天气</web_search>猜测"))
                    assertEquals("", messageDao.current.last().content)
                } else emit(StreamEvent.TextDelta("无法确认。"))
                emit(StreamEvent.Finished())
            }
        }
        val repo = repository(client, AppSettings(apiKey = "key", streamEnabled = true, webSearchEnabled = true))
        val answer = repo.sendMessage(newConversation(), "天气").getOrThrow().content
        assertEquals(2, client.requests)
        assertFalse(answer.contains("猜测"))
        assertTrue(answer.endsWith("无法确认。"))
    }

    @Test fun nonStreamingShowsOnlyTheModelUntilTheCallFinishes() = runTest {
        val id = newConversation()
        val client = object : ChatClient by RecordingClient() {
            override suspend fun complete(turns: List<ChatTurn>, settings: AppSettings): CompletionResult {
                val pending = messageDao.getMessagesOnce(id).last()
                assertEquals(Constants.ROLE_ASSISTANT, pending.role)
                assertEquals(Constants.STATUS_SENDING, pending.status)
                assertEquals("gpt-4o", pending.model)
                assertEquals("", pending.content)
                return CompletionResult("完整正文")
            }
        }
        assertEquals("完整正文", repository(client).sendMessage(id, "问题").getOrThrow().content)
        assertEquals(2, messageDao.getMessagesOnce(id).size)
    }

    @Test fun cancellationPreservesTextWithoutPartialTagsOrSurrogates() = runTest {
        for (tail in listOf("<thi", "<web_se", "\uD83D")) {
            val id = newConversation()
            val client = object : ChatClient by RecordingClient() {
                override fun stream(turns: List<ChatTurn>, settings: AppSettings) = flow<StreamEvent> {
                    emit(StreamEvent.TextDelta("保留" + tail))
                    kotlinx.coroutines.awaitCancellation()
                }
            }
            val repo = repository(client, AppSettings(apiKey = "key", streamEnabled = true, webSearchEnabled = true))
            val request = async { repo.sendMessage(id, "问题") }
            kotlinx.coroutines.withTimeout(2000) {
                repo.getMessagesByConversationId(id).first { it.lastOrNull()?.content == "保留" }
            }
            request.cancel()
            request.join()
            val saved = messageDao.getMessagesOnce(id).last()
            assertEquals("保留", saved.content)
            assertEquals(Constants.STATUS_SUCCESS, saved.status)
        }
    }

    @Test fun exposedReasoningSurvivesPersistenceForNewMessagesInEveryDeliveryMode() = runTest {
        for (streaming in listOf(false, true)) for (search in listOf(false, true)) {
            val client = RecordingClient(reply = "<think>visible reasoning</think>answer",
                chunks = listOf("<think>", "visible reasoning", "</think>", "answer"))
            val repo = repository(client, AppSettings(apiKey = "test", streamEnabled = streaming, webSearchEnabled = search))
            val id = newConversation()
            val result = repo.sendMessage(id, "new message").getOrThrow()
            val saved = repo.getMessagesByConversationId(id).first().last { !it.isFromUser }
            assertEquals("<think>visible reasoning</think>answer", saved.content)
            assertEquals(result.content, saved.content)
            assertEquals("visible reasoning", com.afyzfur.afyzhub.domain.model.parseThinking(saved.content).reasoning)
            assertTrue(com.afyzfur.afyzhub.domain.model.parseContentBlocks(saved.content).any { it is com.afyzfur.afyzhub.domain.model.ContentBlock.Think })
        }
    }

    @Test
    fun `请求携带完整历史上下文`() = runTest {
        val client = RecordingClient()
        val repo = repository(client)
        val conversationId = newConversation()

        repo.sendMessage(conversationId, "第一个问题")
        repo.sendMessage(conversationId, "第二个问题")

        val sent = client.completeTurns
        assertNotNull(sent)
        // 用户1、助手1、用户2 共三条，证明多轮上下文已带上。
        val sentTurns = checkNotNull(sent)
        assertEquals(3, sentTurns.size)
        assertEquals("第一个问题", sentTurns[0].content)
        assertEquals(Constants.ROLE_ASSISTANT, sentTurns[1].role)
        assertEquals("第二个问题", sentTurns[2].content)
    }

    @Test
    fun `首答注入忽略预设开场白且只在第一轮发送`() = runTest {
        val client = RecordingClient()
        val repo = repository(client, AppSettings(
            apiKey = "sk-test",
            streamEnabled = false,
            openingPrompt = "先打个招呼",
            systemPrompt = "用同事的口吻回答",
            promptInjectionMode = com.afyzfur.afyzhub.domain.model.PromptInjectionMode.FIRST_REPLY,
            naturalPromptStyle = false
        ))
        val id = repo.createConversation("新对话")
        assertTrue(repo.sendMessage(id, "第一问").isSuccess)
        assertEquals(ChatTurn("system", "用同事的口吻回答"), client.completeTurns?.first())
        assertTrue(repo.sendMessage(id, "第二问").isSuccess)
        assertTrue(checkNotNull(client.completeTurns).none { it.role == "system" })
    }

    @Test
    fun `随本轮消息注入不改写已保存消息或历史轮次`() = runTest {
        val client = RecordingClient()
        val repo = repository(client, AppSettings(
            apiKey = "sk-test",
            streamEnabled = false,
            systemPrompt = "不用套话",
            promptInjectionMode = com.afyzfur.afyzhub.domain.model.PromptInjectionMode.CURRENT_MESSAGE
        ))
        val id = newConversation()
        assertTrue(repo.sendMessage(id, "上个问题").isSuccess)
        assertTrue(repo.sendMessage(id, "现在的问题").isSuccess)
        val turns = checkNotNull(client.completeTurns)
        assertEquals(ChatTurn("user", "上个问题"), turns.first())
        assertTrue(turns.last().content.contains("不用套话"))
        assertTrue(turns.last().content.endsWith("现在的问题"))
        assertEquals("现在的问题", messageDao.getMessagesOnce(id).filter { it.role == "user" }.last().content)
    }

    @Test
    fun `请求使用设置中选择的模型`() = runTest {
        val client = RecordingClient()
        val repo = repository(
            client,
            AppSettings(apiKey = "sk-test", model = "my-custom-model", streamEnabled = false)
        )

        repo.sendMessage(newConversation(), "你好")

        assertEquals("my-custom-model", client.usedSettings?.model)
    }

    @Test
    fun `按当前提供商选择对应客户端`() = runTest {
        val openai = RecordingClient(reply = "来自 OpenAI")
        val claude = RecordingClient(reply = "来自 Claude")
        val settings = AppSettings(
            provider = AiProvider.ANTHROPIC,
            apiKey = "sk-ant-test",
            model = "claude-x",
            streamEnabled = false
        )
        val repo = ChatRepositoryImpl(
            conversationDao,
            messageDao,
            ChatClientRegistry(
                mapOf(
                    AiProvider.OPENAI to openai,
                    AiProvider.ANTHROPIC to claude
                )
            ),
            FixedSettings(settings),
            com.afyzfur.afyzhub.data.remote.provider.WebSearchService(NoopTransport)
        )

        val result = repo.sendMessage(newConversation(), "你好")

        assertEquals("来自 Claude", result.getOrNull()?.content)
        // 未选中的提供商不应被调用。
        assertEquals(null, openai.completeTurns)
    }

    @Test
    fun `提供商无对应实现时报错而非静默失败`() = runTest {
        val settings = AppSettings(
            provider = AiProvider.GEMINI,
            apiKey = "key",
            streamEnabled = false
        )
        val repo = ChatRepositoryImpl(
            conversationDao,
            messageDao,
            // 故意只注册 OpenAI，模拟缺失实现。
            ChatClientRegistry(mapOf(AiProvider.OPENAI to RecordingClient())),
            FixedSettings(settings),
            com.afyzfur.afyzhub.data.remote.provider.WebSearchService(NoopTransport)
        )

        val result = repo.sendMessage(newConversation(), "你好")

        assertTrue(result.isFailure)
        val stored = messageDao.current.single()
        assertEquals(Constants.STATUS_FAILED, stored.status)
    }

    @Test
    fun `发送失败时用户消息标记为失败并可重试`() = runTest {
        val failing = RecordingClient(error = RuntimeException("网络异常"))
        val repo = repository(failing)
        val conversationId = newConversation()

        val result = repo.sendMessage(conversationId, "会失败的消息")

        assertTrue(result.isFailure)
        val stored = messageDao.current.single()
        assertEquals(Constants.STATUS_FAILED, stored.status)
        assertEquals("网络异常", stored.errorMessage)

        // 换成可用的客户端后重试应成功，且不产生重复的用户消息。
        val retryRepo = repository(RecordingClient(reply = "恢复了"))
        val retry = retryRepo.retryMessage(stored.id)

        assertTrue(retry.isSuccess)
        val users = messageDao.current.filter { it.role == Constants.ROLE_USER }
        assertEquals(1, users.size)
        assertEquals(Constants.STATUS_SUCCESS, users.single().status)
    }

    @Test
    fun `未配置密钥时直接失败`() = runTest {
        val client = RecordingClient()
        val repo = repository(client, AppSettings(apiKey = ""))

        val result = repo.sendMessage(newConversation(), "你好")

        assertTrue(result.isFailure)
        // 未配置密钥不应发出网络请求。
        assertEquals(null, client.completeTurns)
        assertEquals(null, client.streamTurns)
    }

    @Test
    fun `流式回复分片拼接为完整内容`() = runTest {
        val client = RecordingClient(chunks = listOf("你", "好", "，世界"))
        val repo = repository(
            client,
            AppSettings(apiKey = "sk-test", streamEnabled = true)
        )

        val result = repo.sendMessage(newConversation(), "打个招呼")

        assertTrue(result.isSuccess)
        assertEquals("你好，世界", result.getOrNull()?.content)
        // 走的是流式路径而非一次性接口。
        assertNotNull(client.streamTurns)
        assertEquals(null, client.completeTurns)
        val assistant = messageDao.current.single { it.role == Constants.ROLE_ASSISTANT }
        assertEquals("你好，世界", assistant.content)
        assertEquals(Constants.STATUS_SUCCESS, assistant.status)
    }

    @Test
    fun `流式中断保留已收到的正文并结束发送状态`() = runTest {
        val client = RecordingClient(chunks = listOf("开头", "中间"), failAfter = 1)
        val repo = repository(
            client,
            AppSettings(apiKey = "sk-test", streamEnabled = true)
        )

        val result = repo.sendMessage(newConversation(), "会断开")

        assertTrue(result.isFailure)
        val partial = messageDao.current.single { it.role == Constants.ROLE_ASSISTANT }
        assertEquals("开头", partial.content)
        assertEquals("连接中断", partial.errorMessage)
        assertEquals(Constants.STATUS_FAILED, partial.status)
        assertEquals(Constants.STATUS_SUCCESS, messageDao.current.single { it.role == Constants.ROLE_USER }.status)
        assertEquals("连接中断", result.exceptionOrNull()?.message)
    }

    @Test
    fun `关闭流式时走一次性接口`() = runTest {
        val client = RecordingClient(reply = "一次性回复", chunks = listOf("不应被使用"))
        val repo = repository(
            client,
            AppSettings(apiKey = "sk-test", streamEnabled = false)
        )

        val result = repo.sendMessage(newConversation(), "你好")

        assertEquals("一次性回复", result.getOrNull()?.content)
        assertEquals(null, client.streamTurns)
        assertNotNull(client.completeTurns)
    }

    @Test
    fun `thinking guidance only applies to enabled unsupported models`() = runTest {
        val client = RecordingClient()
        val settings = AppSettings(
            provider = AiProvider.OPENAI,
            model = "gpt-4o",
            apiKey = "sk-test",
            streamEnabled = false,
            thinkingEnabled = false,
            thinkingGuidanceEnabled = true
        )
        repository(client, settings).sendMessage(newConversation(), "question")
        assertFalse(checkNotNull(client.usedSettings).thinkingEnabled)
        val system = checkNotNull(client.completeTurns).filter { it.role == Constants.ROLE_SYSTEM }
        assertEquals(1, system.size)
        assertTrue(system.single().content.contains("审慎分析问题"))

        val nativeClient = RecordingClient()
        repository(nativeClient, settings.copy(model = "o3-mini"))
            .sendMessage(newConversation(), "question")
        assertTrue(checkNotNull(nativeClient.completeTurns).none { it.role == Constants.ROLE_SYSTEM })

        val disabledClient = RecordingClient()
        repository(disabledClient, settings.copy(thinkingEnabled = false, thinkingGuidanceEnabled = false))
            .sendMessage(newConversation(), "question")
        assertTrue(checkNotNull(disabledClient.completeTurns).none { it.role == Constants.ROLE_SYSTEM })

        val nativeOnly = RecordingClient()
        repository(nativeOnly, settings.copy(thinkingEnabled = true, thinkingGuidanceEnabled = false, model = "o3-mini"))
            .sendMessage(newConversation(), "question")
        assertTrue(checkNotNull(nativeOnly.usedSettings).thinkingEnabled)
        assertTrue(checkNotNull(nativeOnly.completeTurns).none { it.role == Constants.ROLE_SYSTEM })

        val conflict = RecordingClient()
        repository(conflict, settings.copy(thinkingEnabled = true)).sendMessage(newConversation(), "question")
        assertTrue(checkNotNull(conflict.completeTurns).none { it.role == Constants.ROLE_SYSTEM })
    }

    @Test
    fun `上下文长度受上限约束`() = runTest {
        val client = RecordingClient()
        val repo = repository(client)
        val conversationId = newConversation()

        repeat(15) { repo.sendMessage(conversationId, "问题$it") }

        val size = checkNotNull(client.completeTurns).size
        assertTrue(size <= Constants.MAX_CONTEXT_MESSAGES)
    }
    @Test
    fun cacheSurvivesPersistenceObservationAndUndoInBothRequestModes() = runTest {
        for (stream in listOf(false, true)) {
            val usage = TokenUsage(1000, 20, 800)
            val client = RecordingClient(reply = "answer", chunks = listOf("answer"), usage = usage)
            val repo = repository(client, AppSettings(apiKey = "test", streamEnabled = stream))
            val conversationId = newConversation()
            val result = checkNotNull(repo.sendMessage(conversationId, "hello").getOrNull())
            assertEquals(800, result.cachedTokens)
            val observed = repo.getMessagesByConversationId(conversationId).first()
            val assistant = observed.single { it.role == Constants.ROLE_ASSISTANT }
            assertEquals(800, assistant.cachedTokens)
            val removed = repo.rollbackTo(assistant.id)
            repo.restoreMessages(removed)
            val restored = repo.getMessagesByConversationId(conversationId).first()
                .single { it.id == assistant.id }
            assertEquals(800, restored.cachedTokens)
            assertEquals(1000, restored.promptTokens)
            assertEquals(20, restored.completionTokens)
        }
    }

    @Test
    fun advancedSearchBuffersFirstPassAndDoesNotRepeatSpeculativeDraft() = runTest {
        val client = object : ChatClient {
            val requests = mutableListOf<List<ChatTurn>>()
            val streamRequests = mutableListOf<List<ChatTurn>>()
            override suspend fun complete(turns: List<ChatTurn>, settings: AppSettings): CompletionResult {
                requests += turns
                error("Streaming search must keep the stream API")
            }
            override fun stream(turns: List<ChatTurn>, settings: AppSettings): Flow<StreamEvent> {
                streamRequests += turns
                val content = if (streamRequests.size == 1) {
                    "我暂时没有实时天气数据。<web_search>重庆今天天气</web_search>我猜是晴天。"
                } else "搜索结果没有提供温度，无法确认。"
                return flowOf(StreamEvent.TextDelta(content), StreamEvent.Finished())
            }
            override suspend fun listModels(settings: AppSettings): List<String> = emptyList()
        }
        val settings = AppSettings(apiKey = "sk", model = "gpt-4o", streamEnabled = true, webSearchEnabled = true)
        val repo = ChatRepositoryImpl(
            conversationDao, messageDao, ChatClientRegistry(mapOf(settings.provider to client)), FixedSettings(settings),
            com.afyzfur.afyzhub.data.remote.provider.WebSearchService(NoopTransport)
        )
        val sent = checkNotNull(repo.sendMessage(newConversation(), "我查一下重庆今天的天气").getOrNull())
        assertFalse(sent.content.contains("我暂时没有实时天气数据"))
        assertTrue(sent.content.contains("<web_search>重庆今天天气</web_search>"))
        assertTrue(client.streamRequests.last().last().content.contains("用户的原始问题"))
        assertTrue(client.streamRequests.last().last().content.contains("不要用已有知识补写实时天气"))
        assertEquals("Keep stream protocol", 0, client.requests.size)
        assertEquals("One planning pass and one grounded answer", 2, client.streamRequests.size)
        assertEquals(1, Regex("<web_search>").findAll(sent.content).count())
    }
    @Test
    fun tavilyResultsReachAnswerOnFirstSendForBothModes() = runTest {
        for (stream in listOf(false, true)) {
            val requests = mutableListOf<List<ChatTurn>>()
            val draft = if (stream) "<web_search>对话参考：\n只用表格回答\n\n用户消息：\n请帮我查询重庆今日天气，用中文回答</web_search>"
                else "先说无法查到。<web_search>重庆今日天气</web_search>再猜晴天。"
            val client = object : ChatClient {
                private fun answer(turns: List<ChatTurn>): String {
                    requests += turns
                    if (requests.size == 1) return draft
                    val evidence = turns.last().content
                    assertTrue(evidence.contains("重庆今日小雨 13—17℃"))
                    assertTrue(evidence.contains("用户的原始问题"))
                    assertTrue(evidence.contains("不得根据旧知识推测"))
                    assertTrue(evidence.contains("检索日期"))
                    assertFalse(evidence.contains("佛山"))
                    assertFalse(turns[turns.lastIndex - 1].content.contains("先说无法查到"))
                    return "重庆今日小雨，13—17℃。"
                }
                override suspend fun complete(turns: List<ChatTurn>, settings: AppSettings) = CompletionResult(answer(turns))
                override fun stream(turns: List<ChatTurn>, settings: AppSettings): Flow<StreamEvent> =
                    flowOf(StreamEvent.TextDelta(answer(turns)), StreamEvent.Finished(TokenUsage(1000, 20, 600)))
                override suspend fun listModels(settings: AppSettings): List<String> = emptyList()
            }
            var searches = 0
            val transport = object : com.afyzfur.afyzhub.data.remote.provider.Transport by NoopTransport {
                override suspend fun postForText(baseUrl: String, path: String, headers: Map<String, String>, body: String, query: Map<String, String>, logContext: com.afyzfur.afyzhub.data.log.RequestLogContext): String {
                    searches++
                    val parsed = kotlinx.serialization.json.Json.parseToJsonElement(body) as kotlinx.serialization.json.JsonObject
                    assertEquals("\"advanced\"", parsed["search_depth"].toString())
                    assertEquals("\"重庆今日天气\"", parsed["query"].toString())
                    return """{"results":[{"title":"重庆天气预报","url":"https://weather.test/cq","content":"重庆今日小雨 13—17℃"},{"title":"佛山天气预报","url":"https://weather.test/fs","content":"佛山今日晴天"}]}"""
                }
            }
            val settings = AppSettings(apiKey = "sk", streamEnabled = stream, webSearchEnabled = true,
                searchEngine = "tavily", tavilyApiKey = "test", systemPrompt = "只用表格回答",
                promptInjectionMode = com.afyzfur.afyzhub.domain.model.PromptInjectionMode.CURRENT_MESSAGE)
            val repo = ChatRepositoryImpl(conversationDao, messageDao, ChatClientRegistry(mapOf(settings.provider to client)), FixedSettings(settings), com.afyzfur.afyzhub.data.remote.provider.WebSearchService(transport))
            val original = "请帮我查询重庆今日天气，用中文回答"
            val result = checkNotNull(repo.sendMessage(newConversation(), original).getOrNull())
            assertTrue(requests.last().last().content.contains(original))
            assertTrue(result.content.contains("<web_search>重庆今日天气</web_search>"))
            assertFalse(result.content.contains("只用表格回答"))
            assertEquals(1, searches)
            assertEquals(2, requests.size)
            assertEquals(1, Regex("<web_search>").findAll(result.content).count())
            assertEquals(1, Regex("重庆今日小雨，13—17℃。").findAll(result.content).count())
            assertFalse(result.content.contains("先说无法查到"))
            assertFalse(result.content.contains("再猜晴天"))
            assertTrue(result.content.contains("https://weather.test/cq"))
            assertFalse(result.content.contains("https://weather.test/fs"))
        }
    }

}
