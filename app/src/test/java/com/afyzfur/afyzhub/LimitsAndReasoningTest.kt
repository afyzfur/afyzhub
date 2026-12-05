package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.log.RequestLogContext
import com.afyzfur.afyzhub.data.remote.provider.*
import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.data.settings.*
import androidx.datastore.preferences.core.*
import com.afyzfur.afyzhub.domain.model.*
import com.afyzfur.afyzhub.domain.usecase.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class LimitsAndReasoningTest {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private class Wire(val response: String = "{}", val chunks: List<String> = emptyList()) : Transport {
        var body = ""
        override suspend fun getForText(baseUrl: String, path: String, headers: Map<String, String>, query: Map<String, String>, logContext: RequestLogContext) = response
        override suspend fun postForText(baseUrl: String, path: String, headers: Map<String, String>, body: String, query: Map<String, String>, logContext: RequestLogContext): String { this.body = body; return response }
        override fun postForSse(baseUrl: String, path: String, headers: Map<String, String>, body: String, query: Map<String, String>, logContext: RequestLogContext): Flow<String> { this.body = body; return chunks.asFlow() }
    }
    @Test fun parameterBucketWhoseIdMatchesGroupLabelIsNotDeleted() {
        val profile = ApiProfile("same", "same", group = "same")
        val params = GenerationParameters(thinkingEnabled = true, thinkingEffort = ThinkingEffort.HIGH)
        val prefs = preferencesOf(
            stringPreferencesKey(com.afyzfur.afyzhub.util.Constants.KEY_API_PROFILES) to Json.encodeToString(ApiProfileStore.serializer(), ApiProfileStore(listOf(profile), "same")),
            stringPreferencesKey("parameter_groups_v1") to Json.encodeToString(ParameterGroupStore.serializer(), ParameterGroupStore(mapOf("same" to params)))
        )
        assertEquals(params, readParameterGroups(prefs).parametersFor("same"))
    }

    @Test fun limitsIncludeEllipsisAndNeverSplitUnicode() {
        assertEquals(15, conversationTextLength(cleanTitle("长".repeat(80))))
        assertEquals(30, conversationTextLength(cleanSummary("长".repeat(80))))
        val emoji = "😀".repeat(40)
        val limited = limitConversationText(emoji, 15)
        assertEquals(15, conversationTextLength(limited)); assertTrue(limited.endsWith("…"))
        assertEquals("简短", cleanTitle("简短"))
    }
    @Test fun namespacedModelsAndVendorSwitchesStayProtocolSpecific() {
        val settings = AppSettings(thinkingEnabled = true)
        val qwen = json.parseToJsonElement(applyOpenAiThinking("{}", settings.copy(model = "Qwen/Qwen3-32B"), json)).jsonObject
        assertEquals(true, qwen["enable_thinking"]?.jsonPrimitive?.boolean)
        assertNull(qwen["reasoning_effort"])
        val glm = json.parseToJsonElement(applyOpenAiThinking("{}", settings.copy(model = "z-ai/glm-4.6"), json)).jsonObject
        assertEquals("enabled", glm["thinking"]?.jsonObject?.get("type")?.jsonPrimitive?.content)
        val off = json.parseToJsonElement(applyOpenAiThinking("{}", settings.copy(model = "z-ai/glm-4.6", thinkingEnabled = false), json)).jsonObject
        assertEquals("disabled", off["thinking"]?.jsonObject?.get("type")?.jsonPrimitive?.content)
        assertTrue(ThinkingEffort.supportsNativeThinking(AiProvider.ANTHROPIC, "anthropic/claude-sonnet-4-5"))
        assertEquals("{}", applyOpenAiThinking("{}", settings.copy(model = "gpt-4o"), json))
        assertEquals("{}", applyOpenAiThinking("{}", settings.copy(model = "Qwen/Qwen3-235B-Thinking"), json))
    }
    @Test fun structuredReasoningAndNullContentArePreservedInCompleteAndStream() = runTest {
        val wire = Wire(response = """{"choices":[{"message":{"content":null,"reasoning_details":[{"type":"reasoning.text","text":"visible"},{"type":"reasoning.encrypted","data":"secret"}]}}]}""",
            chunks = listOf("""{"choices":[{"delta":{"reasoning":[{"text":"visible"}],"content":null}}]}""", """{"choices":[{"delta":{"content":"answer"}}]}"""))
        val client = OpenAiChatClient(wire, json)
        assertEquals("<think>visible</think>", client.complete(listOf(ChatTurn("user", "hi")), AppSettings()).content)
        val output = client.stream(listOf(ChatTurn("user", "hi")), AppSettings()).toList().filterIsInstance<StreamEvent.TextDelta>().joinToString("") { it.delta }
        assertEquals("<think>visible</think>answer", output)
    }
    @Test fun anthropicGatewayRetainsReasoningAndAnswerInSameChunk() = runTest {
        val wire = Wire(chunks = listOf("""{"choices":[{"delta":{"reasoning_details":[{"text":"visible"}],"content":"answer"}}]}"""))
        val result = AnthropicChatClient(wire, json).stream(listOf(ChatTurn("user", "hi")), AppSettings(provider = AiProvider.ANTHROPIC)).toList()
            .filterIsInstance<StreamEvent.TextDelta>().joinToString("") { it.delta }
        assertEquals("<think>visible</think>answer", result)
    }
}
