package com.afyzfur.afyzhub.data.remote.provider

import com.afyzfur.afyzhub.data.log.RequestLogContext
import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.*

/** Stateless Responses API adapter: every request carries the selected local history. */
class OpenAiResponsesClient(private val transport: Transport, private val json: Json) : ChatClient {
    private fun headers(settings: AppSettings) = mapOf("Authorization" to "Bearer ${settings.apiKey}")
    private fun log(settings: AppSettings) = RequestLogContext(provider = settings.profileLabel, model = settings.model)

    private suspend fun request(turns: List<ChatTurn>, settings: AppSettings, stream: Boolean): String {
        val chat = buildJsonObject {
            put("model", settings.model)
            put("stream", stream)
            putJsonArray("messages") {
                turns.forEach { turn -> add(buildJsonObject { put("role", turn.role); put("content", turn.content) }) }
            }
        }
        // Responses accepts input_file rather than the video_url extension of Chat Completions.
        val expanded = json.parseToJsonElement(withChatImages(chat.toString(), "openai_responses", json)).jsonObject
        val input = expanded.getValue("messages").jsonArray.map { element ->
            val item = element.jsonObject
            val content = item.getValue("content")
            val mapped = if (content is JsonArray) JsonArray(content.map { part ->
                val block = part.jsonObject
                when (block["type"]?.jsonPrimitive?.content) {
                    "image_url" -> buildJsonObject {
                        put("type", "input_image")
                        put("image_url", block.getValue("image_url").jsonObject.getValue("url"))
                    }
                    "file" -> buildJsonObject {
                        put("type", "input_file")
                        val file = block.getValue("file").jsonObject
                        put("filename", file.getValue("filename"))
                        put("file_data", file.getValue("file_data"))
                    }
                    else -> buildJsonObject { put("type", "input_text"); put("text", block.getValue("text")) }
                }
            }) else content
            JsonObject(item + ("content" to mapped))
        }
        val body = buildJsonObject {
            put("model", settings.model); put("stream", stream); put("store", false)
            put("input", JsonArray(input))
            if (settings.thinkingEnabled && ThinkingEffort.isNativeOpenAiReasoner(settings.model)) {
                putJsonObject("reasoning") {
                    put("effort", ThinkingEffort.openAiEffort(settings.thinkingEffort, settings.model))
                    put("summary", "auto")
                }
            }
        }
        return applyGenerationParameters(body.toString(), settings, json)
    }

    override suspend fun complete(turns: List<ChatTurn>, settings: AppSettings): CompletionResult {
        val payload = transport.postForText(settings.baseUrl, "v1/responses", headers(settings),
            request(turns, settings, false), logContext = log(settings))
        val root = json.parseToJsonElement(payload).jsonObject
        checkResponse(root)
        val wrapper = ThinkingStreamWrapper()
        return CompletionResult(wrapper.onThinking(extract(root, true)) + wrapper.onText(extract(root, false)) + wrapper.finish(),
            parseTokenUsage(payload, json))
    }

    override fun stream(turns: List<ChatTurn>, settings: AppSettings): Flow<StreamEvent> = flow {
        val wrapper = ThinkingStreamWrapper()
        var usage: TokenUsage? = null
        var ended = false
        var sawText = false
        var sawThinking = false
        transport.postForSse(settings.baseUrl, "v1/responses", headers(settings), request(turns, settings, true),
            logContext = log(settings)).collect { payload ->
            if (ended) return@collect
            val root = json.parseToJsonElement(payload).jsonObject
            usage = mergeTokenUsage(usage, parseTokenUsage(payload, json))
            val type = root["type"]?.jsonPrimitive?.content.orEmpty()
            val delta = root["delta"]?.jsonPrimitive?.content.orEmpty()
            val piece = when (type) {
                "response.output_text.delta", "response.refusal.delta" -> { sawText = true; wrapper.onText(delta) }
                "response.reasoning_summary_text.delta" -> { sawThinking = true; wrapper.onThinking(delta) }
                "error", "response.failed", "response.incomplete" -> {
                    checkResponse(root["response"] as? JsonObject ?: root)
                    error("Responses 请求失败")
                }
                "response.completed" -> {
                    val response = root["response"] as? JsonObject ?: error("Responses 缺少完成结果")
                    checkResponse(response)
                    ended = true
                    (if (!sawThinking) wrapper.onThinking(extract(response, true)) else "") +
                        (if (!sawText) wrapper.onText(extract(response, false)) else "")
                }
                else -> ""
            }
            if (piece.isNotEmpty()) emit(StreamEvent.TextDelta(piece))
        }
        check(ended) { "Responses 流意外中断，未收到完成事件，请重试" }
        wrapper.finish().takeIf { it.isNotEmpty() }?.let { emit(StreamEvent.TextDelta(it)) }
        emit(StreamEvent.Finished(usage))
    }

    override suspend fun listModels(settings: AppSettings): List<String> = OpenAiChatClient(transport, json).listModels(settings)

    private fun checkResponse(root: JsonObject) {
        val failure = root["error"] as? JsonObject
        check(failure == null && root["status"]?.jsonPrimitive?.content !in setOf("failed", "incomplete", "cancelled")) {
            failure?.get("message")?.jsonPrimitive?.content ?: "Responses 回复未完成：${root["incomplete_details"] ?: root["status"]}"
        }
    }
    private fun extract(root: JsonObject, thinking: Boolean): String = buildString {
        (root["output"] as? JsonArray).orEmpty().forEach { element ->
            val item = element.jsonObject
            val reasoning = item["type"]?.jsonPrimitive?.content == "reasoning"
            if (reasoning == thinking) {
                val blocks = item[if (reasoning) "summary" else "content"] as? JsonArray
                blocks.orEmpty().forEach { block ->
                    val obj = block.jsonObject
                    append((obj["text"] ?: obj["refusal"])?.jsonPrimitive?.content.orEmpty())
                }
            }
        }
    }
}
