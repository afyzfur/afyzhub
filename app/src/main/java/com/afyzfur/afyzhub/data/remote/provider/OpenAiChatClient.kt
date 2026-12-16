package com.afyzfur.afyzhub.data.remote.provider

import com.afyzfur.afyzhub.data.remote.dto.ChatRequest
import com.afyzfur.afyzhub.data.remote.dto.ChatResponse
import com.afyzfur.afyzhub.data.remote.dto.ChatStreamChunk
import com.afyzfur.afyzhub.data.remote.dto.RequestMessage
import com.afyzfur.afyzhub.data.remote.dto.StreamOptions
import com.afyzfur.afyzhub.data.log.RequestLogContext
import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * OpenAI 及兼容其协议的服务（多数中转服务）。
 *
 * 鉴权用 `Authorization: Bearer`，流式数据块的增量在
 * `choices[].delta.content`。
 */
class OpenAiChatClient(
    private val transport: Transport,
    private val json: Json
) : ChatClient {

    override suspend fun complete(turns: List<ChatTurn>, settings: AppSettings): CompletionResult {
        val body = applyOpenAiThinking(applyGenerationParameters(json.encodeToString(ChatRequest.serializer(), buildRequest(turns, settings, false)), settings, json), settings, json)
        val text = transport.postForText(
            baseUrl = settings.baseUrl,
            path = CHAT_PATH,
            headers = authHeaders(settings),
            body = withChatImages(body, "openai", json),
            logContext = RequestLogContext(
                provider = settings.profileLabel,
                model = settings.model
            )
        )
        val response = json.decodeFromJsonElement(ChatResponse.serializer(), contentObject(text))
        val finalUsage = parseTokenUsage(text, json)
        return CompletionResult(
            // 用 contentWithThinking 而非 content：思考走独立字段的模型
            // 需要拼成 think 标签，否则思考过程会丢失
            content = response.choices.firstOrNull()?.message?.contentWithThinking.orEmpty(),
            usage = finalUsage
        )
    }

    override fun stream(turns: List<ChatTurn>, settings: AppSettings): Flow<StreamEvent> = flow {
        val body = applyOpenAiThinking(applyGenerationParameters(json.encodeToString(ChatRequest.serializer(), buildRequest(turns, settings, true)), settings, json), settings, json)
        var usage: TokenUsage? = null
        // 思考是否已开始/已结束，用于把独立字段拼成 think 标签
        var thinkingOpen = false

        transport.postForSse(
            baseUrl = settings.baseUrl,
            path = CHAT_PATH,
            headers = authHeaders(settings),
            body = withChatImages(body, "openai", json),
            logContext = RequestLogContext(
                provider = settings.profileLabel,
                model = settings.model
            )
        ).collect { payload ->
            // DTO 解析失败/字段缺失时, 手动从原始 JSON 提取 usage 兜底。
            // 双路径: DTO 能解就用 DTO, 解不出再从 JsonElement 里按多套
            // 字段名(DepthSeek/OpenAI/Anthropic)找, 提高对中转服务的兼容性
            val chunk = parseChunk(payload)
            val extracted = parseTokenUsage(payload, json)
            if (extracted != null) {
                usage = mergeUsage(usage, extracted)

            }
            if (chunk == null) return@collect
            val delta = chunk.choices.firstOrNull()?.delta ?: return@collect

            // 思考走独立字段的模型（DeepSeek 系等）：包成 think 标签发出，
            // 这样下游只需要认一种形式，不必区分思考来自哪里
            delta.thinkingDelta?.let { piece ->
                if (!thinkingOpen) {
                    thinkingOpen = true
                    emit(StreamEvent.TextDelta("<think>"))
                }
                emit(StreamEvent.TextDelta(piece))
            }

            delta.content?.takeIf { it.isNotEmpty() }?.let { piece ->
                // 正文开始意味着思考结束，先补上闭合标签
                if (thinkingOpen) {
                    thinkingOpen = false
                    emit(StreamEvent.TextDelta("</think>"))
                }
                emit(StreamEvent.TextDelta(piece))
            }
        }

        // 只有思考没有正文时（异常中断或纯推理响应）也要闭合，
        // 否则留下未闭合标签，界面会一直显示为"思考中"
        if (thinkingOpen) emit(StreamEvent.TextDelta("</think>"))

        emit(StreamEvent.Finished(usage))
    }

    private fun mergeUsage(old: TokenUsage?, next: TokenUsage): TokenUsage = TokenUsage(
        promptTokens = maxOf(old?.promptTokens ?: 0, next.promptTokens),
        completionTokens = maxOf(old?.completionTokens ?: 0, next.completionTokens),
        cachedTokens = listOfNotNull(old?.cachedTokens, next.cachedTokens).maxOrNull()
    )

    override suspend fun listModels(settings: AppSettings): List<String> {
        val text = transport.getForText(
            baseUrl = settings.baseUrl,
            path = MODELS_PATH,
            headers = authHeaders(settings),
            logContext = RequestLogContext(
                provider = settings.profileLabel,
                model = settings.model
            )
        )
        return json.decodeFromString(ModelListResponse.serializer(), text)
            .data
            .map { it.id }
            .filter { it.isNotBlank() }
            .sorted()
    }

    private fun buildRequest(
        turns: List<ChatTurn>,
        settings: AppSettings,
        stream: Boolean
    ) = ChatRequest(
        model = settings.model,
        messages = turns.map { RequestMessage(role = it.role, content = it.content) },
        stream = stream,
        // Sampling parameters are opt-in and added by applyGenerationParameters.
        // 仅流式请求索取 usage。非流式的 usage 本来就在响应体里
        stream_options = if (stream) StreamOptions() else null,
        // OFF 时为 null，序列化会省略该字段
        reasoning_effort = ThinkingEffort.openAiEffort(settings.thinkingEffort, settings.model)
            .takeIf { settings.thinkingEnabled && ThinkingEffort.isNativeOpenAiReasoner(settings.model) }
    )

    private fun authHeaders(settings: AppSettings) = mapOf(
        "Content-Type" to "application/json",
        "Authorization" to "Bearer ${settings.apiKey}"
    )

    /** Decode text independently: a malformed or string-valued usage field must not discard content. */
    private fun contentObject(payload: String): JsonObject {
        val root = json.parseToJsonElement(normalizeReasoningPayload(payload, json)) as JsonObject
        return JsonObject(root.filterKeys { it !in listOf("usage", "usage_metadata", "usageMetadata") })
    }

    /** 单个数据块解析失败不应中断整段回复，返回 null 表示跳过。 */
    private fun parseChunk(payload: String): ChatStreamChunk? = try {
        json.decodeFromJsonElement(ChatStreamChunk.serializer(), contentObject(payload))
    } catch (e: Exception) {
        ParseDiagnostics.failed("OpenAiChatClient", e)
        null
    }

    @Serializable
    private data class ModelListResponse(val data: List<ModelEntry> = emptyList())

    @Serializable
    private data class ModelEntry(val id: String = "")

    private companion object {
        const val CHAT_PATH = "v1/chat/completions"
        const val MODELS_PATH = "v1/models"
    }
}
