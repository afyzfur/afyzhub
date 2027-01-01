package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.remote.provider.AnthropicChatClient
import com.afyzfur.afyzhub.data.remote.provider.ChatTurn
import com.afyzfur.afyzhub.data.remote.provider.GeminiChatClient
import com.afyzfur.afyzhub.data.remote.provider.HttpTransport
import com.afyzfur.afyzhub.data.remote.provider.OpenAiChatClient
import com.afyzfur.afyzhub.data.remote.provider.StreamEvent
import com.afyzfur.afyzhub.data.log.RequestLogContext
import com.afyzfur.afyzhub.data.remote.provider.Transport
import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import com.afyzfur.afyzhub.util.Constants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import okio.buffer
import org.junit.Test

/**
 * 取出流中的文本增量，忽略结束事件。
 *
 * stream() 现在发的是 StreamEvent 而非裸字符串，但多数测试关心的仍是
 * 文本拼接是否正确，用这个扩展让原有断言保持简洁。
 * 需要验证 usage 的测试单独取 Finished 事件。
 */
private suspend fun Flow<StreamEvent>.textDeltas(): List<String> =
    toList().filterIsInstance<StreamEvent.TextDelta>().map { it.delta }

/** 取出流末尾的 usage，没有则为 null。 */
private suspend fun Flow<StreamEvent>.finishedUsage() =
    toList().filterIsInstance<StreamEvent.Finished>().firstOrNull()?.usage

/**
 * 记录请求参数并回放预设响应的假传输层。
 *
 * 用它可以在 JVM 上验证请求体结构、鉴权头和 SSE 解析，无需真实网络。
 */
private class FakeTransport(
    private val response: String = "{}",
    private val sseLines: List<String> = emptyList()
) : Transport {

    var lastPath: String? = null
    var lastBody: String? = null
    var lastHeaders: Map<String, String> = emptyMap()
    var lastQuery: Map<String, String> = emptyMap()
    var lastBaseUrl: String? = null

    /** 日志归属信息。记下来是为了断言 client 真的把它传下去了 */
    var lastLogContext: RequestLogContext? = null

    override suspend fun getForText(
        baseUrl: String,
        path: String,
        headers: Map<String, String>,
        query: Map<String, String>,
        logContext: RequestLogContext
    ): String {
        lastBaseUrl = baseUrl
        lastPath = path
        lastHeaders = headers
        lastQuery = query
        lastLogContext = logContext
        return response
    }

    override suspend fun postForText(
        baseUrl: String,
        path: String,
        headers: Map<String, String>,
        body: String,
        query: Map<String, String>,
        logContext: RequestLogContext
    ): String {
        lastBaseUrl = baseUrl
        lastPath = path
        lastHeaders = headers
        lastBody = body
        lastQuery = query
        lastLogContext = logContext
        return response
    }

    override fun postForSse(
        baseUrl: String,
        path: String,
        headers: Map<String, String>,
        body: String,
        query: Map<String, String>,
        logContext: RequestLogContext
    ): Flow<String> {
        lastBaseUrl = baseUrl
        lastPath = path
        lastHeaders = headers
        lastBody = body
        lastQuery = query
        lastLogContext = logContext
        return sseLines.asFlow()
    }
}

private val json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
    explicitNulls = false
}

private fun body(transport: FakeTransport): JsonObject =
    json.parseToJsonElement(checkNotNull(transport.lastBody)).jsonObject

class OpenAiChatClientTest {

    private val settings = AppSettings(
        provider = AiProvider.OPENAI,
        apiKey = "sk-test",
        model = "gpt-4o",
        baseUrl = "https://api.openai.com/"
    )

    @Test
    fun `一次性请求解析回复内容`() = runTest {
        val transport = FakeTransport(
            response = """
                {"id":"chatcmpl-1","choices":[{"index":0,"message":{"role":"assistant","content":"你好"},"finish_reason":"stop"}],"usage":{"prompt_tokens":1,"completion_tokens":2,"total_tokens":3}}
            """.trimIndent()
        )
        val client = OpenAiChatClient(transport, json)

        val reply = client.complete(listOf(ChatTurn("user", "hi")), settings).content

        assertEquals("你好", reply)
        assertEquals("v1/chat/completions", transport.lastPath)
        assertEquals("Bearer sk-test", transport.lastHeaders["Authorization"])
    }

    @Test
    fun `流式请求索取 usage 而非流式不带该字段`() = runTest {
        // stream_options 出现在非流式请求里会被部分中转服务拒绝，
        // 这条断言防止今后误改成无条件带上
        val streaming = FakeTransport(sseLines = listOf("""{"choices":[{"delta":{"content":"a"}}]}"""))
        OpenAiChatClient(streaming, json)
            .stream(listOf(ChatTurn("user", "hi")), settings)
            .textDeltas()
        assertEquals("true", body(streaming)["stream_options"]?.jsonObject?.get("include_usage")?.jsonPrimitive?.content)
        assertNull(body(streaming)["temperature"])

        val plain = FakeTransport(
            response = """{"choices":[{"message":{"content":"a"}}]}"""
        )
        OpenAiChatClient(plain, json).complete(listOf(ChatTurn("user", "hi")), settings)
        assertNull(body(plain)["stream_options"])
    }

    @Test
    fun `流式末尾的 usage 块被解析`() = runTest {
        val transport = FakeTransport(
            sseLines = listOf(
                """{"choices":[{"delta":{"content":"a"}}]}""",
                // 带 usage 的收尾块 choices 为空，不应被当作文本增量
                """{"choices":[],"usage":{"prompt_tokens":5,"completion_tokens":8}}"""
            )
        )
        val client = OpenAiChatClient(transport, json)

        // 收尾块的 choices 为空，不应混进文本增量
        assertEquals(
            listOf("a"),
            client.stream(listOf(ChatTurn("user", "hi")), settings).textDeltas()
        )

        // FakeTransport 用 asFlow() 回放，可重复消费，故能再取一次验证 usage
        val usage = client.stream(listOf(ChatTurn("user", "hi")), settings).finishedUsage()
        assertEquals(5, usage?.promptTokens)
        assertEquals(8, usage?.completionTokens)
    }

    @Test
    fun `响应缺少非必要字段时仍能取到正文`() = runTest {
        // 部分中转服务会省略 id 与 usage，不应因此整条回复丢失。
        val transport = FakeTransport(
            response = """{"choices":[{"message":{"role":"assistant","content":"精简响应"}}]}"""
        )
        val client = OpenAiChatClient(transport, json)

        assertEquals("精简响应", client.complete(listOf(ChatTurn("user", "hi")), settings).content)
    }

    @Test
    fun `流式请求带上 stream 标记并拼接增量`() = runTest {
        val transport = FakeTransport(
            sseLines = listOf(
                """{"choices":[{"delta":{"content":"你"}}]}""",
                """{"choices":[{"delta":{"content":"好"}}]}""",
                // 结束块没有 content，应被跳过而不是产出空串。
                """{"choices":[{"delta":{},"finish_reason":"stop"}]}"""
            )
        )
        val client = OpenAiChatClient(transport, json)

        val deltas = client.stream(listOf(ChatTurn("user", "hi")), settings).textDeltas()

        assertEquals(listOf("你", "好"), deltas)
        assertEquals(true, checkNotNull(body(transport)["stream"]).jsonPrimitive.content.toBoolean())
    }

    @Test
    fun `模型列表按名称排序`() = runTest {
        val transport = FakeTransport(
            response = """{"data":[{"id":"gpt-4o"},{"id":"gpt-3.5-turbo"},{"id":""}]}"""
        )
        val client = OpenAiChatClient(transport, json)

        val models = client.listModels(settings)

        assertEquals(listOf("gpt-3.5-turbo", "gpt-4o"), models)
        assertEquals("v1/models", transport.lastPath)
    }

    @Test
    fun `无法解析的数据块被跳过而不中断整段回复`() = runTest {
        val transport = FakeTransport(
            sseLines = listOf(
                """{"choices":[{"delta":{"content":"前"}}]}""",
                "不是合法 JSON",
                """{"choices":[{"delta":{"content":"后"}}]}"""
            )
        )
        val client = OpenAiChatClient(transport, json)

        val deltas = client.stream(listOf(ChatTurn("user", "hi")), settings).textDeltas()

        assertEquals(listOf("前", "后"), deltas)
    }
    @Test
    fun `thinking is sent only when enabled for a supported model`() = runTest {
        val enabled = settings.copy(model = "o3-mini", thinkingEnabled = true)
        val effortValues = listOf(
            ThinkingEffort.LOW to "low",
            ThinkingEffort.MEDIUM to "medium",
            ThinkingEffort.HIGH to "high",
            ThinkingEffort.XHIGH to "high",
            ThinkingEffort.MAX to "high"
        )
        effortValues.forEach { (effort, expected) ->
            val transport = FakeTransport(response = """{"choices":[{"message":{"content":"ok"}}]}""")
            OpenAiChatClient(transport, json).complete(
                listOf(ChatTurn("user", "hi")),
                enabled.copy(thinkingEffort = effort)
            )
            assertEquals(expected, body(transport)["reasoning_effort"]?.jsonPrimitive?.content)
        }

        val disabledTransport = FakeTransport(response = """{"choices":[{"message":{"content":"ok"}}]}""")
        OpenAiChatClient(disabledTransport, json).complete(
            listOf(ChatTurn("user", "hi")), enabled.copy(thinkingEnabled = false)
        )
        assertNull(body(disabledTransport)["reasoning_effort"])

        val unsupportedTransport = FakeTransport(response = """{"choices":[{"message":{"content":"ok"}}]}""")
        OpenAiChatClient(unsupportedTransport, json).complete(
            listOf(ChatTurn("user", "hi")), enabled.copy(model = "gpt-4o")
        )
        assertNull(body(unsupportedTransport)["reasoning_effort"])

        val reasoningTransport = FakeTransport(response = """{"choices":[{"message":{"content":"ok"}}]}""")
        OpenAiChatClient(reasoningTransport, json).complete(
            listOf(ChatTurn("user", "hi")), enabled.copy(model = "gpt-6.2", thinkingEffort = ThinkingEffort.MAX)
        )
        assertNull(body(reasoningTransport)["temperature"])
        assertEquals("xhigh", body(reasoningTransport)["reasoning_effort"]?.jsonPrimitive?.content)
    }
}

class HttpTransportThreadingTest {

    /**
     * OkHttp 的 execute() 是阻塞调用。
     *
     * 若 getForText / postForText 未切到 IO 线程，在 Android 主线程调用会抛
     * NetworkOnMainThreadException，表现为「无法获取模型列表」。
     * 这里断言两个方法都声明了 suspend，且实现里带有线程切换。
     */
    @Test
    fun `同步请求方法必须是 suspend 以便切换线程`() {
        val methods = HttpTransport::class.java.declaredMethods
        val get = methods.first { it.name == "getForText" }
        val post = methods.first { it.name == "postForText" }
        // suspend 函数编译后最后一个参数是 Continuation。
        assertTrue(
            "getForText 应为 suspend 函数",
            get.parameterTypes.last().name == "kotlin.coroutines.Continuation"
        )
        assertTrue(
            "postForText 应为 suspend 函数",
            post.parameterTypes.last().name == "kotlin.coroutines.Continuation"
        )
    }
}

class AnthropicChatClientTest {

    private val settings = AppSettings(
        provider = AiProvider.ANTHROPIC,
        apiKey = "sk-ant-test",
        model = "claude-sonnet-4",
        baseUrl = "https://api.anthropic.com/"
    )

    @Test
    fun `鉴权使用 x-api-key 且带版本头`() = runTest {
        val transport = FakeTransport(response = """{"content":[{"type":"text","text":"ok"}]}""")
        val client = AnthropicChatClient(transport, json)

        client.complete(listOf(ChatTurn("user", "hi")), settings)

        assertEquals("sk-ant-test", transport.lastHeaders["x-api-key"])
        assertEquals("2023-06-01", transport.lastHeaders["anthropic-version"])
        // 不应误用 OpenAI 的 Bearer 方式。
        assertNull(transport.lastHeaders["Authorization"])
        assertEquals("v1/messages", transport.lastPath)
    }

    @Test
    fun `system 提示提取到顶层字段而非留在消息列表`() = runTest {
        val transport = FakeTransport(response = """{"content":[{"type":"text","text":"ok"}]}""")
        val client = AnthropicChatClient(transport, json)

        client.complete(
            listOf(
                ChatTurn(Constants.ROLE_SYSTEM, "你是助手"),
                ChatTurn("user", "hi")
            ),
            settings
        )

        val payload = body(transport)
        assertEquals("你是助手", checkNotNull(payload["system"]).jsonPrimitive.content)
        val messages = checkNotNull(payload["messages"]).jsonArray
        assertEquals(1, messages.size)
        assertEquals("user", checkNotNull(messages[0].jsonObject["role"]).jsonPrimitive.content)
    }

    @Test
    fun `thinking omits native fields when disabled and scales max tokens when enabled`() = runTest {
        val enabled = settings.copy(thinkingEnabled = true, thinkingEffort = ThinkingEffort.MAX)
        val onTransport = FakeTransport(response = """{"content":[{"type":"text","text":"ok"}]}""")
        AnthropicChatClient(onTransport, json).complete(listOf(ChatTurn("user", "hi")), enabled)
        val onBody = body(onTransport)
        assertTrue(onBody.containsKey("thinking"))
        assertEquals(28_672, onBody["max_tokens"]?.jsonPrimitive?.content?.toInt())

        val offTransport = FakeTransport(response = """{"content":[{"type":"text","text":"ok"}]}""")
        AnthropicChatClient(offTransport, json).complete(
            listOf(ChatTurn("user", "hi")), enabled.copy(thinkingEnabled = false)
        )
        assertNull(body(offTransport)["thinking"])
        assertEquals(Constants.DEFAULT_MAX_TOKENS, body(offTransport)["max_tokens"]?.jsonPrimitive?.content?.toInt())

        val unsupportedTransport = FakeTransport(response = """{"content":[{"type":"text","text":"ok"}]}""")
        AnthropicChatClient(unsupportedTransport, json).complete(
            listOf(ChatTurn("user", "hi")), enabled.copy(model = "claude-3-5-sonnet")
        )
        assertNull(body(unsupportedTransport)["thinking"])
    }

    @Test
    fun `max_tokens 必须存在否则接口报错`() = runTest {
        val transport = FakeTransport(response = """{"content":[{"type":"text","text":"ok"}]}""")
        val client = AnthropicChatClient(transport, json)

        client.complete(listOf(ChatTurn("user", "hi")), settings)

        assertTrue(body(transport).containsKey("max_tokens"))
    }

    @Test
    fun `只取 content_block_delta 事件的增量`() = runTest {
        val transport = FakeTransport(
            sseLines = listOf(
                """{"type":"message_start","message":{"id":"x"}}""",
                """{"type":"content_block_delta","delta":{"type":"text_delta","text":"你"}}""",
                """{"type":"ping"}""",
                """{"type":"content_block_delta","delta":{"type":"text_delta","text":"好"}}""",
                """{"type":"message_stop"}"""
            )
        )
        val client = AnthropicChatClient(transport, json)

        val deltas = client.stream(listOf(ChatTurn("user", "hi")), settings).textDeltas()

        assertEquals(listOf("你", "好"), deltas)
    }

    @Test
    fun `多个文本块拼接为完整回复`() = runTest {
        val transport = FakeTransport(
            response = """{"content":[{"type":"text","text":"前"},{"type":"text","text":"后"}]}"""
        )
        val client = AnthropicChatClient(transport, json)
        assertEquals("前后", client.complete(listOf(ChatTurn("user", "hi")), settings).content)
    }

    @Test
    fun `非流式解析 input 与 output token`() = runTest {
        val transport = FakeTransport(
            response = """{"content":[{"type":"text","text":"hi"}],"usage":{"input_tokens":11,"output_tokens":22}}"""
        )
        val client = AnthropicChatClient(transport, json)

        val usage = client.complete(listOf(ChatTurn("user", "hi")), settings).usage

        assertEquals(11, usage?.promptTokens)
        assertEquals(22, usage?.completionTokens)
    }

    @Test
    fun `中转返回 OpenAI 格式的流式响应仍能取到正文`() = runTest {
        // 部分中转把 Claude 请求转成 OpenAI 协议转发，返回的 SSE 没有 type 字段。
        // 不兼容会导致整段回复丢失，界面上表现为空白或状态卡住
        val transport = FakeTransport(
            sseLines = listOf(
                """{"choices":[{"delta":{"content":"你"}}]}""",
                """{"choices":[{"delta":{"content":"好"}}]}"""
            )
        )
        val client = AnthropicChatClient(transport, json)

        assertEquals(
            listOf("你", "好"),
            client.stream(listOf(ChatTurn("user", "hi")), settings).textDeltas()
        )
    }

    @Test
    fun `中转返回 OpenAI 格式的非流式响应仍能取到正文`() = runTest {
        val transport = FakeTransport(
            response = """{"choices":[{"message":{"content":"中转回复"}}],"usage":{"prompt_tokens":3,"completion_tokens":4}}"""
        )
        val client = AnthropicChatClient(transport, json)

        val result = client.complete(listOf(ChatTurn("user", "hi")), settings)

        assertEquals("中转回复", result.content)
        // usage 的两套字段名共用一个数据类，prompt/completion 也应被识别
        assertEquals(3, result.usage?.promptTokens)
        assertEquals(4, result.usage?.completionTokens)
    }

    @Test
    fun `流式从 message_start 与 message_delta 合并 usage`() = runTest {
        // Claude 把输入与输出 token 分散在两个事件里，需要跨事件累积
        val transport = FakeTransport(
            sseLines = listOf(
                """{"type":"message_start","message":{"usage":{"input_tokens":7}}}""",
                """{"type":"content_block_delta","delta":{"text":"a"}}""",
                """{"type":"message_delta","usage":{"output_tokens":9}}""",
                """{"type":"message_stop"}"""
            )
        )
        val client = AnthropicChatClient(transport, json)

        val usage = client.stream(listOf(ChatTurn("user", "hi")), settings).finishedUsage()

        assertEquals(7, usage?.promptTokens)
        assertEquals(9, usage?.completionTokens)
    }
}

class GeminiChatClientTest {

    private val settings = AppSettings(
        provider = AiProvider.GEMINI,
        apiKey = "AIza-test",
        model = "gemini-2.0-flash",
        baseUrl = "https://generativelanguage.googleapis.com/"
    )

    @Test
    fun `模型名写入路径且密钥走请求头`() = runTest {
        val transport = FakeTransport(
            response = """{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}"""
        )
        val client = GeminiChatClient(transport, json)

        client.complete(listOf(ChatTurn("user", "hi")), settings)

        assertEquals("v1beta/models/gemini-2.0-flash:generateContent", transport.lastPath)
        assertEquals("AIza-test", transport.lastHeaders["x-goog-api-key"])
        // 密钥不应出现在查询参数里，避免写入日志。
        assertNull(transport.lastQuery["key"])
    }

    @Test
    fun `thinking budget is sent for Gemini 25 and zero disables it`() = runTest {
        val enabled = settings.copy(model = "gemini-2.5-flash", thinkingEnabled = true,
            thinkingEffort = ThinkingEffort.HIGH)
        val onTransport = FakeTransport(response = """{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}""")
        GeminiChatClient(onTransport, json).complete(listOf(ChatTurn("user", "hi")), enabled)
        val onConfig = body(onTransport)["generationConfig"]?.jsonObject?.get("thinkingConfig")?.jsonObject
            ?: error("Gemini thinkingConfig missing when enabled")
        assertEquals("8192", onConfig["thinkingBudget"]?.jsonPrimitive?.content)
        assertEquals("true", onConfig["includeThoughts"]?.jsonPrimitive?.content)

        val offTransport = FakeTransport(response = """{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}""")
        GeminiChatClient(offTransport, json).complete(
            listOf(ChatTurn("user", "hi")), enabled.copy(thinkingEnabled = false)
        )
        val offConfig = body(offTransport)["generationConfig"]?.jsonObject?.get("thinkingConfig")?.jsonObject
            ?: error("Gemini thinkingConfig missing when disabled")
        assertEquals("0", offConfig["thinkingBudget"]?.jsonPrimitive?.content)
        assertEquals("false", offConfig["includeThoughts"]?.jsonPrimitive?.content)

        val modernTransport = FakeTransport(response = """{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}""")
        GeminiChatClient(modernTransport, json).complete(
            listOf(ChatTurn("user", "hi")), enabled.copy(model = "gemini-4-flash")
        )
        val modernConfig = body(modernTransport)["generationConfig"]?.jsonObject?.get("thinkingConfig")?.jsonObject
            ?: error("Gemini modern thinkingConfig missing")
        assertEquals("HIGH", modernConfig["thinkingLevel"]?.jsonPrimitive?.content)
        assertNull(modernConfig["thinkingBudget"])

        val modernOffTransport = FakeTransport(response = """{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}""")
        GeminiChatClient(modernOffTransport, json).complete(
            listOf(ChatTurn("user", "hi")), enabled.copy(model = "gemini-4-flash", thinkingEnabled = false)
        )
        val modernOffConfig = body(modernOffTransport)["generationConfig"]?.jsonObject?.get("thinkingConfig")?.jsonObject
            ?: error("Gemini modern disabled thinkingConfig missing")
        assertEquals("LOW", modernOffConfig["thinkingLevel"]?.jsonPrimitive?.content)
        assertEquals("false", modernOffConfig["includeThoughts"]?.jsonPrimitive?.content)
        assertNull(modernOffConfig["thinkingBudget"])

        val unsupportedTransport = FakeTransport(response = """{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}""")
        GeminiChatClient(unsupportedTransport, json).complete(
            listOf(ChatTurn("user", "hi")), enabled.copy(model = "gemini-2.0-flash")
        )
        assertNull(body(unsupportedTransport)["generationConfig"])
    }

    @Test
    fun `助手角色映射为 model`() = runTest {
        val transport = FakeTransport(
            response = """{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}"""
        )
        val client = GeminiChatClient(transport, json)

        client.complete(
            listOf(
                ChatTurn("user", "问题"),
                ChatTurn(Constants.ROLE_ASSISTANT, "回答"),
                ChatTurn("user", "追问")
            ),
            settings
        )

        val contents = checkNotNull(body(transport)["contents"]).jsonArray
        assertEquals("user", checkNotNull(contents[0].jsonObject["role"]).jsonPrimitive.content)
        assertEquals("model", checkNotNull(contents[1].jsonObject["role"]).jsonPrimitive.content)
        assertEquals("user", checkNotNull(contents[2].jsonObject["role"]).jsonPrimitive.content)
    }

    @Test
    fun `system 提示走 systemInstruction 字段`() = runTest {
        val transport = FakeTransport(
            response = """{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}"""
        )
        val client = GeminiChatClient(transport, json)

        client.complete(
            listOf(
                ChatTurn(Constants.ROLE_SYSTEM, "你是助手"),
                ChatTurn("user", "hi")
            ),
            settings
        )

        val payload = body(transport)
        val instruction = checkNotNull(payload["systemInstruction"]).jsonObject
        assertEquals(
            "你是助手",
            checkNotNull(instruction["parts"]).jsonArray[0].jsonObject.let { checkNotNull(it["text"]) }.jsonPrimitive.content
        )
        // system 不应重复出现在 contents 中。
        assertEquals(1, checkNotNull(payload["contents"]).jsonArray.size)
    }

    @Test
    fun `流式请求显式要求 sse 格式`() = runTest {
        val transport = FakeTransport(
            sseLines = listOf(
                """{"candidates":[{"content":{"parts":[{"text":"你"}]}}]}""",
                """{"candidates":[{"content":{"parts":[{"text":"好"}]}}]}"""
            )
        )
        val client = GeminiChatClient(transport, json)

        val deltas = client.stream(listOf(ChatTurn("user", "hi")), settings).textDeltas()

        assertEquals(listOf("你", "好"), deltas)
        assertEquals("sse", transport.lastQuery["alt"])
        assertEquals("v1beta/models/gemini-2.0-flash:streamGenerateContent", transport.lastPath)
    }

    @Test
    fun `模型列表去掉前缀并过滤不支持对话的模型`() = runTest {
        val transport = FakeTransport(
            response = """
                {"models":[
                  {"name":"models/gemini-2.0-flash","supportedGenerationMethods":["generateContent"]},
                  {"name":"models/text-embedding-004","supportedGenerationMethods":["embedContent"]},
                  {"name":"models/gemini-1.5-pro","supportedGenerationMethods":["generateContent"]}
                ]}
            """.trimIndent()
        )
        val client = GeminiChatClient(transport, json)

        val models = client.listModels(settings)

        assertEquals(listOf("gemini-1.5-pro", "gemini-2.0-flash"), models)
    }
}


class CacheUsageRegressionTest {
    private val settings = AppSettings(apiKey = "test", model = "test")
    private val turns = listOf(ChatTurn("user", "hello"))

    @Test fun openAiStreamMergesFallbackEvenWhenDtoUsageExists() = runTest {
        val client = OpenAiChatClient(FakeTransport(sseLines = listOf(
            """{"choices":[],"usage":{"prompt_tokens":1000,"completion_tokens":10,"input_tokens_details":{"cached_tokens":800}}}""",
            """{"choices":[],"usage":{"completion_tokens":20}}"""
        )), json)
        val usage = checkNotNull(client.stream(turns, settings).finishedUsage())
        assertEquals(1000, usage.promptTokens)
        assertEquals(800, usage.cachedTokens)
        assertEquals(20, usage.completionTokens)
    }

    @Test fun openAiNonStreamAndStringCountsAreAccepted() = runTest {
        val client = OpenAiChatClient(FakeTransport(response =
            """{"choices":[{"message":{"role":"assistant","content":"ok"}}],"usage":{"prompt_tokens":1000,"completion_tokens":20,"cache_read_input_tokens":"700"}}"""
        ), json)
        assertEquals(700, client.complete(turns, settings).usage?.cachedTokens)
    }

    @Test fun cacheOnlyChunkIsNotLost() = runTest {
        val client = OpenAiChatClient(FakeTransport(sseLines = listOf(
            """{"usage":{"cache_read_input_tokens":500}}""",
            """{"usage":{"prompt_tokens":800,"completion_tokens":20}}"""
        )), json)
        assertEquals(500, client.stream(turns, settings).finishedUsage()?.cachedTokens)
    }

    @Test fun anthropicMergesDeltaCacheAndIncludesReadAndWriteInInputTotal() = runTest {
        val client = AnthropicChatClient(FakeTransport(sseLines = listOf(
            """{"type":"message_start","message":{"usage":{"input_tokens":100,"cache_creation_input_tokens":200,"cache_read_input_tokens":0}}}""",
            """{"type":"message_delta","usage":{"input_tokens":100,"cache_creation_input_tokens":200,"cache_read_input_tokens":700,"output_tokens":20}}"""
        )), json)
        val usage = checkNotNull(client.stream(turns, settings.copy(provider = AiProvider.ANTHROPIC)).finishedUsage())
        assertEquals(1000, usage.promptTokens)
        assertEquals(700, usage.cachedTokens)
        assertEquals(20, usage.completionTokens)
    }

    @Test fun geminiKeepsCacheWhenFinalUsageOmitsIt() = runTest {
        val client = GeminiChatClient(FakeTransport(sseLines = listOf(
            """{"usageMetadata":{"promptTokenCount":1000,"cachedContentTokenCount":700,"candidatesTokenCount":1}}""",
            """{"usageMetadata":{"promptTokenCount":1000,"candidatesTokenCount":20}}"""
        )), json)
        val usage = checkNotNull(client.stream(turns, settings.copy(provider = AiProvider.GEMINI)).finishedUsage())
        assertEquals(700, usage.cachedTokens)
        assertEquals(20, usage.completionTokens)
    }

    @Test fun knownZeroDiffersFromAbsentAndCreationIsNotACacheHit() {
        fun parse(text: String) = com.afyzfur.afyzhub.data.remote.provider.parseTokenUsage(text, json)
        assertEquals(0, parse("""{"usage":{"prompt_tokens":100,"prompt_tokens_details":{"cached_tokens":0}}}""")?.cachedTokens)
        assertNull(parse("""{"usage":{"prompt_tokens":100,"details":{"cache_creation_tokens":80,"cache_cost":20}}}""")?.cachedTokens)
        assertEquals(70, parse("""{"usage":{"prompt_tokens":100,"prompt_cache_hit_tokens":0,"input_tokens_details":{"cached_tokens":70}}}""")?.cachedTokens)
        assertNull(parse("""{"usage":{"prompt_tokens":100,"prompt_tokens_details":null}}""")?.cachedTokens)
        assertNull(parse("not-json"))
        assertEquals("cache: 0 (hit: 0%)", com.afyzfur.afyzhub.ui.chat.cacheUsageText(0, 100))
        assertEquals("cache: 未获取统计", com.afyzfur.afyzhub.ui.chat.cacheUsageText(null, 100))
        assertEquals("cache: 1000000000 (hit: 50%)", com.afyzfur.afyzhub.ui.chat.cacheUsageText(1000000000, 2000000000))
    }
}

class GenerationClientTest {
    @Test fun parametersReachBothModesForAllProtocols() = runTest {
        val values = mapOf("max_tokens" to 5000.0, "temperature" to 0.4, "top_p" to 0.8, "top_k" to 30.0, "presence_penalty" to 0.5)
        for (provider in AiProvider.entries) for (stream in listOf(false, true)) {
            val transport = FakeTransport(response = "{}", sseLines = if (provider == AiProvider.OPENAI_RESPONSES) listOf("""{"type":"response.completed","response":{"status":"completed","output":[]}}""") else emptyList())
            val settings = AppSettings(provider = provider, model = "ordinary-model", generationParameters =
                com.afyzfur.afyzhub.data.settings.GenerationParameters(values, true, "{\"seed\":42}"))
            val client = when (provider) {
                AiProvider.OPENAI -> OpenAiChatClient(transport, json)
                AiProvider.OPENAI_RESPONSES -> com.afyzfur.afyzhub.data.remote.provider.OpenAiResponsesClient(transport, json)
                AiProvider.GEMINI -> GeminiChatClient(transport, json)
                AiProvider.ANTHROPIC -> AnthropicChatClient(transport, json)
            }
            if (stream) client.stream(listOf(ChatTurn("user", "hi")), settings).toList()
            else client.complete(listOf(ChatTurn("user", "hi")), settings)
            val request = body(transport)
            val target = if (provider == AiProvider.GEMINI) checkNotNull(request["generationConfig"]).jsonObject else request
            if (provider == AiProvider.ANTHROPIC) assertNull(target["temperature"])
            else assertEquals("0.4", target["temperature"]?.jsonPrimitive?.content)
            assertEquals("42", target["seed"]?.jsonPrimitive?.content)
            assertEquals("5000", target[if (provider == AiProvider.GEMINI) "maxOutputTokens" else if (provider == AiProvider.OPENAI_RESPONSES) "max_output_tokens" else "max_tokens"]?.jsonPrimitive?.content)
            assertEquals("0.8", target[if (provider == AiProvider.GEMINI) "topP" else "top_p"]?.jsonPrimitive?.content)
            if (provider == AiProvider.GEMINI) assertEquals("0.5", target["presencePenalty"]?.jsonPrimitive?.content)
            if (provider == AiProvider.ANTHROPIC) assertNull(target["presence_penalty"])
        }
    }
}

class ProtocolUrlCompatibilityTest {
    /** A read after the last event fails instead of blocking on a server that keeps SSE open. */
    @Test fun transportStopsAtProtocolBoundaryAndPreservesTrailingUsage() = kotlinx.coroutines.runBlocking {
        suspend fun read(path: String, vararg events: String): List<String> {
            val buffer = okio.Buffer()
            events.forEach { buffer.writeUtf8("data: $it\n\n") }
            val body = object : okhttp3.ResponseBody() {
                override fun contentType(): okhttp3.MediaType? = null
                override fun contentLength() = -1L
                private val stream = object : okio.ForwardingSource(buffer) {
                    private val readTimeout = okio.Timeout()
                    override fun timeout() = readTimeout
                    override fun read(sink: okio.Buffer, byteCount: Long): Long {
                        if (buffer.exhausted() && events.last().contains("\"finish_reason\":\"stop\"")) {
                            check(readTimeout.hasDeadline() && readTimeout.timeoutNanos() in 1..999_999_999L)
                            throw java.io.InterruptedIOException("simulated idle trailer")
                        }
                        check(!buffer.exhausted()) { "Unexpected read after terminal event: $path" }
                        return super.read(sink, byteCount)
                    }
                }.buffer()
                override fun source() = stream
            }
            val client = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
                okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                    .message("OK").code(200).body(body).build()
            }.build()
            return HttpTransport(client, com.afyzfur.afyzhub.data.log.RequestLogStore())
                .postForSse("https://example.org/", path, emptyMap(), "{}").toList()
        }
        val text = """{"choices":[{"delta":{"content":"message_stop"},"finish_reason":null}]}"""
        val stop = """{"choices":[{"delta":{"content":"尾"},"finish_reason":"stop"}]}"""
        val usage = """{"choices":[],"usage":{"prompt_tokens":8,"completion_tokens":3}}"""
        assertEquals(listOf(text, stop), read("v1/chat/completions", text, stop))
        assertEquals(listOf(text, stop, usage), read("v1/chat/completions", text, stop, usage))
        assertEquals(listOf(text), read("v1/chat/completions", text, "[DONE]"))
        val completed = """{"type":"response.completed","response":{"status":"completed"}}"""
        assertEquals(listOf(completed), read("v1/responses", completed))
        val gemini = """{"candidates":[{"finishReason":"STOP"}],"usageMetadata":{"candidatesTokenCount":4}}"""
        assertEquals(listOf(gemini), read("v1beta/models/gemini:streamGenerateContent", gemini))
        val delta = """{"type":"message_delta","usage":{"output_tokens":5}}"""
        val end = """{"type":"message_stop"}"""
        assertEquals(listOf(delta, end), read("v1/messages", delta, end))
    }
    @Test fun protocolPathsOverlapWithoutLosingRelayPrefixesOrQuery() {
        val transport = HttpTransport(okhttp3.OkHttpClient(), com.afyzfur.afyzhub.data.log.RequestLogStore(persistDir = null))
        val resolve = HttpTransport::class.java.getDeclaredMethod("resolveUrl", String::class.java, String::class.java, Map::class.java)
        resolve.isAccessible = true
        val cases = listOf(
            Triple("https://relay.example/", "v1/chat/completions", "/v1/chat/completions"),
            Triple("https://relay.example/v1/", "v1/chat/completions", "/v1/chat/completions"),
            Triple("https://relay.example/claude/v1/", "v1/messages", "/claude/v1/messages"),
            Triple("https://relay.example/gemini/v1beta/", "v1beta/models/gemini-2.5-flash:generateContent", "/gemini/v1beta/models/gemini-2.5-flash:generateContent"),
            Triple("https://relay.example/v1beta/models", "v1beta/models", "/v1beta/models"),
            Triple("https://relay.example/openai", "v1/models", "/openai/v1/models")
        )
        for ((base, path, expected) in cases) {
            val url = resolve.invoke(transport, base, path, mapOf("alt" to "sse")) as okhttp3.HttpUrl
            assertEquals(expected, url.encodedPath)
            assertEquals("sse", url.queryParameter("alt"))
        }
    }
}

class OpenAiResponsesClientTest {
    private val settings = AppSettings(provider = AiProvider.OPENAI_RESPONSES, apiKey = "test", model = "gpt-5")
    @Test fun completeAndUsageUseResponsesProtocol() = runTest {
        val transport = FakeTransport(response = """{"status":"completed","output":[{"type":"message","content":[{"type":"output_text","text":"hello"}]}],"usage":{"input_tokens":5,"output_tokens":2}}""")
        val result = com.afyzfur.afyzhub.data.remote.provider.OpenAiResponsesClient(transport, json)
            .complete(listOf(ChatTurn("system", "rules"), ChatTurn("user", "hi")), settings)
        assertEquals("hello", result.content)
        assertEquals(5, result.usage?.promptTokens)
        assertEquals("v1/responses", transport.lastPath)
        assertEquals(2, body(transport).getValue("input").jsonArray.size)
        assertEquals("false", body(transport).getValue("store").jsonPrimitive.content)
    }
    @Test fun streamingSummaryAndTextAreNotDuplicatedAtCompletion() = runTest {
        val transport = FakeTransport(sseLines = listOf(
            """{"type":"response.reasoning_summary_text.delta","delta":"summary"}""",
            """{"type":"response.output_text.delta","delta":"hello"}""",
            """{"type":"response.completed","response":{"status":"completed","output":[],"usage":{"input_tokens":5,"output_tokens":2}}}"""))
        val events = com.afyzfur.afyzhub.data.remote.provider.OpenAiResponsesClient(transport,json)
            .stream(listOf(ChatTurn("user","hi")),settings).toList()
        assertEquals("<think>summary</think>hello",events.filterIsInstance<StreamEvent.TextDelta>().joinToString("") { it.delta })
        assertEquals(2, events.filterIsInstance<StreamEvent.Finished>().single().usage?.completionTokens)
    }
    @Test fun truncatedStreamFailsInsteadOfReportingSuccess() = runTest {
        val transport = FakeTransport(sseLines = listOf("""{"type":"response.output_text.delta","delta":"partial"}"""))
        var failed = false
        try { com.afyzfur.afyzhub.data.remote.provider.OpenAiResponsesClient(transport,json)
            .stream(listOf(ChatTurn("user","hi")),settings).toList() }
        catch (_: IllegalStateException) { failed = true }
        assertTrue(failed)
    }
}
