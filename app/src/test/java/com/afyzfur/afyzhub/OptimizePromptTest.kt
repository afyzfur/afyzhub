package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.remote.provider.*
import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.domain.model.*
import com.afyzfur.afyzhub.domain.usecase.OptimizePromptUseCase
import com.afyzfur.afyzhub.domain.usecase.hasSamePromptText
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class OptimizePromptTest {
    private val source = PromptGroup("g", "自定义", role = "原角色", opening = "你好", chat = "原规则",
        injectionMode = PromptInjectionMode.CURRENT_MESSAGE, naturalStyle = false, importedCardJson = "card")
    private val response = """{"role":"自然角色","opening":"今天聊什么？","chat":"自然规则"}"""
    private class FakeClient : ChatClient {
        var answer = ""
        var turns = emptyList<ChatTurn>()
        var settings: AppSettings? = null
        var failure: Exception? = null
        var wait = false
        override suspend fun complete(turns: List<ChatTurn>, settings: AppSettings): CompletionResult {
            this.turns = turns; this.settings = settings
            failure?.let { throw it }
            if (wait) awaitCancellation()
            return CompletionResult(answer)
        }
        override fun stream(turns: List<ChatTurn>, settings: AppSettings): Flow<StreamEvent> = kotlinx.coroutines.flow.flow {
            this@FakeClient.turns = turns
            this@FakeClient.settings = settings
            failure?.let { throw it }
            if (wait) awaitCancellation()
            emit(StreamEvent.TextDelta(answer))
            emit(StreamEvent.Finished(null))
        }
        override suspend fun listModels(settings: AppSettings) = emptyList<String>()
    }
    private fun useCase(client: FakeClient) = OptimizePromptUseCase(ChatClientRegistry(mapOf(AiProvider.DEFAULT to client)))

    @Test fun parsesTextAndPreservesIdentityAndInjectionSettings() {
        val result = OptimizePromptUseCase.parseOptimizedPrompt("```json\n$response\n```", source)
        assertEquals(source.copy(role = "自然角色", opening = "今天聊什么？", chat = "自然规则"), result)
        assertEquals("原角色", source.role)
    }
    @Test fun oneLineOrEmptyPresetWithBriefExpandsWithoutInventingOpening() = runBlocking {
        val idea = "耐心的英语口语陪练"
        val client = FakeClient().apply {
            answer = """{"role":"面向初学者的英语陪练，帮助用户放心开口。","chat":"根据用户水平调整难度。先回应，再给一个更自然的说法。","opening":"多余的问候"}"""
        }
        val settings = AppSettings(apiKey = "test")
        val empty = source.copy(role = "", chat = "", opening = "", enabled = false)
        val expected = empty.copy(role = "面向初学者的英语陪练，帮助用户放心开口。", chat = "根据用户水平调整难度。先回应，再给一个更自然的说法。")
        for (seed in listOf(empty, empty.copy(role = idea), empty.copy(chat = idea))) {
            val result = useCase(client)(seed, settings, if (seed == empty) idea else "")
            assertEquals(expected, result)
            assertTrue(client.turns.first().content.contains("主动扩写"))
            assertTrue(client.turns.last().content.contains(idea))
            assertFalse(client.turns.last().content.contains("card"))
        }
        assertEquals("", empty.role)
    }
    @Test fun openingOnlyDoesNotInventACharacter() {
        val opening = source.copy(role = "", chat = "")
        assertEquals(opening.copy(opening = "今天聊什么？"), OptimizePromptUseCase.parseOptimizedPrompt(response, opening))
    }
    @Test fun malformedMissingEmptyAndOversizeResultsAreRejected() {
        listOf("", "不是 JSON", "{}", """{"role":"","opening":"hi","chat":"rule"}""", "x".repeat(48001)).forEach {
            assertThrows(IllegalArgumentException::class.java) { OptimizePromptUseCase.parseOptimizedPrompt(it, source) }
        }
    }
    @Test fun requestUsesSelectedModelAndNoChatContextOrSearch() = runBlocking {
        val client = FakeClient().apply { answer = response }
        val settings = AppSettings(apiKey = "test", model = "selected-model", baseUrl = "https://example.test/",
            systemPrompt = "unrelated", openingPrompt = "unrelated opening", webSearchEnabled = true, geminiSearchEnabled = true)
        val result = useCase(client)(source, settings, "保留个性")
        assertEquals("自然角色", result.role)
        assertEquals(2, client.turns.size)
        assertTrue(client.turns.last().content.contains("保留个性"))
        assertFalse(client.turns.joinToString().contains("unrelated"))
        assertEquals("selected-model", client.settings!!.model)
        assertFalse(client.settings!!.webSearchEnabled); assertFalse(client.settings!!.geminiSearchEnabled)
        assertEquals("", client.settings!!.systemPrompt)
    }
    @Test fun rejectsMissingKeyBlankPromptAndOversizeInputBeforeNetwork() = runBlocking {
        val client = FakeClient()
        suspend fun rejected(group: PromptGroup, settings: AppSettings, direction: String = "") {
            try { useCase(client)(group, settings, direction); fail("must reject invalid input") }
            catch (_: IllegalArgumentException) { }
        }
        rejected(source, AppSettings())
        rejected(PromptGroup("g", "empty"), AppSettings(apiKey = "test"))
        rejected(source.copy(role = "x".repeat(24001)), AppSettings(apiKey = "test"))
        rejected(source, AppSettings(apiKey = "test"), "x".repeat(1001))
        assertTrue(client.turns.isEmpty())
    }
    @Test fun cancellationAndNetworkFailureNeverProduceAnOptimizedValue() = runBlocking {
        val client = FakeClient().apply { wait = true }
        var produced = false
        val task = launch { useCase(client)(source, AppSettings(apiKey = "test"), ""); produced = true }
        yield(); task.cancelAndJoin(); assertFalse(produced)
        client.wait = false; client.failure = java.io.IOException("offline")
        try { useCase(client)(source, AppSettings(apiKey = "test"), ""); fail("must propagate") }
        catch (_: java.io.IOException) { }
        assertEquals("原角色", source.role)
    }
    @Test fun partialJsonOnlyDisplaysDecodedPresetText() {
        val partial = """{"role":"角色\"甲\"","chat":"一\n二\u00"""
        assertEquals(mapOf("role" to "角色\"甲\"", "chat" to "一\n二"), OptimizePromptUseCase.readableProgress(partial, source))
    }
    @Test fun repeatedEscapesAreDecodedOnceAndStreamedByField() {
        val raw = """{"role":"角色\\\"甲\\\"","chat":"调整。\\n\\n边界\\r\\n下一行\\t\\u4F60\\u597D","opening":"开场\n第二行"}"""
        val result = OptimizePromptUseCase.parseOptimizedPrompt(raw, source)
        assertEquals("角色\"甲\"", result.role)
        assertEquals("调整。\n\n边界\n下一行\t你好", result.chat)
        assertEquals("开场\n第二行", result.opening)
        assertEquals("调整。", OptimizePromptUseCase.readableProgress(raw.substringBefore("n"), source)["chat"])
        val partial = raw.substringBefore("60")
        assertEquals("调整。\n\n边界\n下一行\t", OptimizePromptUseCase.readableProgress(partial, source)["chat"])
        assertEquals(mapOf("role" to result.role, "chat" to result.chat, "opening" to result.opening),
            OptimizePromptUseCase.readableProgress(raw, source))
    }

    @Test fun protectsCodePathsRegexAndLiteralBackslashes() {
        val raw = """{"role":"`print(\\n)`","chat":"C:\\new\\test /\\d+\\t/ `\\u4F60` \\\\n","opening":"原文"}"""
        val result = OptimizePromptUseCase.parseOptimizedPrompt(raw, source)
        assertEquals("""`print(\n)`""", result.role)
        assertEquals("""C:\new\test /\d+\t/ `\u4F60` \\n""", result.chat)
    }

    @Test fun timeoutAndNonStreamingChoiceAreHonored() = runTest {
        val client = FakeClient().apply { wait = true }
        try {
            useCase(client)(source, AppSettings(apiKey = "test"), "")
            fail("timeout expected")
        } catch (_: TimeoutCancellationException) { }
        client.wait = false
        client.answer = "<think>hidden</think>$response"
        val result = useCase(client)(source, AppSettings(apiKey = "test", streamEnabled = false), "")
        assertEquals("自然角色", result.role)
        assertFalse(requireNotNull(client.settings).streamEnabled)
    }
    @Test fun cancellingBlockedPostCancelsCallBeforeReadReturns() = runBlocking {
        for (streaming in listOf(false, true)) {
            val blocked = CompletableDeferred<okhttp3.Call>()
            val release = java.util.concurrent.CountDownLatch(1)
            val client = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
                blocked.complete(chain.call())
                release.await(5, java.util.concurrent.TimeUnit.SECONDS)
                throw java.io.IOException("test complete")
            }.build()
            val transport = HttpTransport(client, com.afyzfur.afyzhub.data.log.RequestLogStore(persistDir = null))
            val task = launch {
                if (streaming) transport.postForSse("https://example.test/", "test", emptyMap(), "{}").collect()
                else transport.postForText("https://example.test/", "test", emptyMap(), "{}")
            }
            try {
                val call = withTimeout(3000) { blocked.await() }
                task.cancel()
                assertTrue("blocked POST, stream=$streaming", call.isCanceled())
            } finally { release.countDown(); task.cancelAndJoin() }
        }
    }
    @Test fun conflictComparisonIgnoresNonTextSettingsButNotTextOrIdentity() {
        assertTrue(source.hasSamePromptText(source.copy(name = "renamed", injectionMode = PromptInjectionMode.SYSTEM)))
        assertFalse(source.hasSamePromptText(source.copy(role = "new")))
        assertFalse(source.hasSamePromptText(source.copy(id = "another")))
    }
}
