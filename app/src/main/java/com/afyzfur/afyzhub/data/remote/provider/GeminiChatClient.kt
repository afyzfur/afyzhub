package com.afyzfur.afyzhub.data.remote.provider
import com.afyzfur.afyzhub.data.log.RequestLogContext
import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.domain.model.ThinkingEffort

import com.afyzfur.afyzhub.util.Constants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Google Gemini。
 *
 * 与 OpenAI 的关键差异：
 * 1. 模型名写在 URL 路径里（`models/{model}:generateContent`），不在请求体；
 * 2. 消息结构是 `contents[].parts[].text`，助手角色叫 `model` 而非 `assistant`；
 * 3. system 提示走独立的 `systemInstruction` 字段；
 * 4. 鉴权用 `x-goog-api-key` 头。官方也支持 `?key=` 查询参数，
 *    但那会把密钥暴露在 URL 与日志中，因此这里只用请求头。
 * 5. 流式需显式加 `alt=sse`，否则返回的是 JSON 数组而非 SSE。
 */
class GeminiChatClient(
    private val transport: Transport,
    private val json: Json
) : ChatClient {

    override suspend fun complete(turns: List<ChatTurn>, settings: AppSettings): CompletionResult {
        val body = applyGenerationParameters(json.encodeToString(GenerateRequest.serializer(), buildRequest(turns, settings)), settings, json)
        val text = transport.postForText(
            baseUrl = settings.baseUrl,
            path = "$MODELS_PREFIX/${settings.model}:generateContent",
            headers = authHeaders(settings),
            body = withChatImages(body, "gemini", json),
            logContext = RequestLogContext(
                provider = settings.profileLabel,
                model = settings.model
            )
        )
        val response = json.decodeFromString(GenerateResponse.serializer(), text)
        return CompletionResult(
            content = response.extractThinking()
                .takeIf { it.isNotEmpty() }
                ?.let { "<think>$it</think>" + response.extractText() }
                ?: response.extractText(),
            usage = parseTokenUsage(text, json)
        )
    }

    override fun stream(turns: List<ChatTurn>, settings: AppSettings): Flow<StreamEvent> = flow {
        val body = applyGenerationParameters(json.encodeToString(GenerateRequest.serializer(), buildRequest(turns, settings)), settings, json)
        var usage: TokenUsage? = null
        // Gemini 用 thought 标记区分思考 part，折回内嵌标签
        val wrapper = ThinkingStreamWrapper()

        transport.postForSse(
            baseUrl = settings.baseUrl,
            path = "$MODELS_PREFIX/${settings.model}:streamGenerateContent",
            headers = authHeaders(settings),
            body = withChatImages(body, "gemini", json),
            query = mapOf("alt" to "sse"),
            logContext = RequestLogContext(
                provider = settings.profileLabel,
                model = settings.model
            )
        ).collect { payload ->
            usage = mergeTokenUsage(usage, parseTokenUsage(payload, json))
            val response = parseResponse(payload) ?: return@collect
            // 同一个 chunk 里思考与正文不会混在一起，按先思考后正文的
            // 顺序处理即可
            val reasoning = wrapper.onThinking(response.extractThinking())
            if (reasoning.isNotEmpty()) emit(StreamEvent.TextDelta(reasoning))
            val text = wrapper.onText(response.extractText())
            if (text.isNotEmpty()) emit(StreamEvent.TextDelta(text))
        }

        wrapper.finish().takeIf { it.isNotEmpty() }
            ?.let { emit(StreamEvent.TextDelta(it)) }

        emit(StreamEvent.Finished(usage))
    }

    override suspend fun listModels(settings: AppSettings): List<String> {
        val text = transport.getForText(
            baseUrl = settings.baseUrl,
            path = MODELS_PREFIX,
            headers = authHeaders(settings),
            logContext = RequestLogContext(
                provider = settings.profileLabel,
                model = settings.model
            )
        )
        return json.decodeFromString(ModelListResponse.serializer(), text)
            .models
            // 只保留支持文本生成的模型，嵌入类模型无法用于对话。
            .filter { it.supportedGenerationMethods.any { m -> m in CHAT_METHODS } }
            // 接口返回的是 "models/gemini-2.0-flash"，去掉前缀才能拼回请求路径。
            .map { it.name.removePrefix("models/") }
            .filter { it.isNotBlank() }
            .sorted()
    }

    private fun buildRequest(turns: List<ChatTurn>, settings: AppSettings): GenerateRequest {
        val systemPrompt = turns
            .filter { it.role == Constants.ROLE_SYSTEM }
            .joinToString("\n") { it.content }
            .takeIf { it.isNotBlank() }

        val contents = turns
            .filter { it.role != Constants.ROLE_SYSTEM }
            .map { turn ->
                Content(
                    role = if (turn.role == Constants.ROLE_ASSISTANT) "model" else "user",
                    parts = listOf(Part(turn.content))
                )
            }

        // Gemini 2.5 defaults to thinking. For supported models send an explicit
        // budget, including zero when the master switch is off. When thinking
        // is enabled, includeThoughts mirrors the user's choice to show it.
        val effort = settings.thinkingEffort
        val supportsNativeThinking = ThinkingEffort.supportsNativeThinking(settings.provider, settings.model)
        val config = if (supportsNativeThinking) {
            val modernLevel = modernThinkingLevel(settings.model, effort, settings.thinkingEnabled)
            GenerationConfig(
                thinkingConfig = ThinkingConfig(
                    thinkingBudget = if (modernLevel == null) {
                        if (settings.thinkingEnabled) effort.tokenBudget else 0
                    } else null,
                    thinkingLevel = modernLevel,
                    includeThoughts = settings.thinkingEnabled
                )
            )
        } else {
            null
        }

        return GenerateRequest(
            contents = contents,
            systemInstruction = systemPrompt?.let { Content(role = null, parts = listOf(Part(it))) },
            generationConfig = config,
            tools = if (settings.geminiSearchEnabled) listOf(Tool(googleSearch = GoogleSearch())) else null
        )
    }

    private fun modernThinkingLevel(model: String, effort: ThinkingEffort, enabled: Boolean): String? {
        val normalized = model.lowercase()
        if (!normalized.contains("gemini-4") && !normalized.contains("gemini-5")) return null
        if (!enabled) return "LOW"
        return when (effort) {
            ThinkingEffort.LOW -> "LOW"
            ThinkingEffort.MEDIUM -> "MEDIUM"
            ThinkingEffort.HIGH -> "HIGH"
            ThinkingEffort.XHIGH, ThinkingEffort.MAX -> "XHIGH"
        }
    }

    private fun authHeaders(settings: AppSettings) = mapOf(
        "Content-Type" to "application/json",
        "x-goog-api-key" to settings.apiKey
    )

    /** 单个 chunk 解析失败不应中断整段回复，返回 null 表示跳过。 */
    private fun parseResponse(payload: String): GenerateResponse? = try {
        json.decodeFromString(GenerateResponse.serializer(), payload)
    } catch (e: Exception) {
        ParseDiagnostics.failed("GeminiChatClient", e)
        null
    }

    @Serializable
    private data class GenerateRequest(
        val contents: List<Content>,
        val systemInstruction: Content? = null,
        val generationConfig: GenerationConfig? = null,
        val tools: List<Tool>? = null
    )

    @Serializable
    private data class GenerationConfig(
        val thinkingConfig: ThinkingConfig? = null
    )

    /**
     * Gemini 的思考配置。
     *
     * thinkingBudget = 0 是官方文档的关闭值；0 之外的正数是预算，
     * -1 是动态预算。includeThoughts 控制是否把思考内容随回复返回。
     */
    @Serializable
    private data class Tool(val googleSearch: GoogleSearch? = null)

    @Serializable
    private class GoogleSearch

    @Serializable
    private data class ThinkingConfig(
        val thinkingBudget: Int? = null,
        val thinkingLevel: String? = null,
        val includeThoughts: Boolean
    )

    @Serializable
    private data class Content(val role: String? = null, val parts: List<Part> = emptyList())

    @Serializable
    private data class Part(
        val text: String = "",
        // includeThoughts 打开后思考的 part 会带这个标记，
        // 不区分就会把推理过程直接混进回答
        val thought: Boolean = false
    )

    @Serializable
    private data class GenerateResponse(
        val candidates: List<Candidate> = emptyList(),
        val usageMetadata: UsageMetadata? = null
    ) {
        /** 正文部分，不含思考。 */
        fun extractText(): String = parts()
            .filter { !it.thought }
            .joinToString("") { it.text }

        /** 思考部分，由 thought 标记区分。 */
        fun extractThinking(): String = parts()
            .filter { it.thought }
            .joinToString("") { it.text }

        private fun parts(): List<Part> =
            candidates.firstOrNull()?.content?.parts.orEmpty()
    }

    @Serializable
    private data class Candidate(val content: Content? = null)

    /**
     * Gemini 的 token 统计。字段名与 OpenAI / Claude 都不同，
     * 且 candidatesTokenCount 在流式早期 chunk 中可能缺失。
     */
    @Serializable
    private data class UsageMetadata(
        val promptTokenCount: Int = 0,
        val candidatesTokenCount: Int = 0,
        @SerialName("cachedContentTokenCount") val cachedContentTokenCount: Int = 0
    ) {
        fun toTokenUsage() = TokenUsage(
            promptTokens = promptTokenCount,
            completionTokens = candidatesTokenCount,
            cachedTokens = cachedContentTokenCount.takeIf { c -> c > 0 }
        )
    }

    @Serializable
    private data class ModelListResponse(val models: List<ModelEntry> = emptyList())

    @Serializable
    private data class ModelEntry(
        val name: String = "",
        @SerialName("supportedGenerationMethods")
        val supportedGenerationMethods: List<String> = emptyList()
    )

    private companion object {
        const val MODELS_PREFIX = "v1beta/models"
        val CHAT_METHODS = setOf("generateContent", "streamGenerateContent")
    }
}
