package com.afyzfur.afyzhub.data.remote.provider

import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import kotlinx.serialization.json.*

/** Separate native OpenAI fields from vendor extensions: do not send every flag to every gateway. */
internal fun applyOpenAiThinking(body: String, settings: AppSettings, json: Json): String {
    val root = json.parseToJsonElement(body).jsonObject.toMutableMap()
    val model = ThinkingEffort.canonicalModelName(settings.model)
    when {
        model.startsWith("qwen") && !model.contains("-thinking") && !model.contains("-instruct") &&
            (model.startsWith("qwen3") || model.startsWith("qwen-plus") || model.startsWith("qwen-max")) -> {
            if ("enable_thinking" !in root) root["enable_thinking"] = JsonPrimitive(settings.thinkingEnabled)
        }
        model.startsWith("glm-4.5") || model.startsWith("glm-4.6") || model.startsWith("glm-4.7") || model.startsWith("glm-5") ||
            model.startsWith("kimi-k2.5") || model.startsWith("kimi-k3") ||
            model.startsWith("deepseek-v3.1") || model.startsWith("deepseek-v3.2") || model == "deepseek-chat" -> {
            if ("thinking" !in root) root["thinking"] = buildJsonObject { put("type", if (settings.thinkingEnabled) "enabled" else "disabled") }
        }
        ThinkingEffort.isNativeOpenAiReasoner(settings.model) && settings.thinkingEnabled -> {
            root["reasoning_effort"] = JsonPrimitive(ThinkingEffort.openAiEffort(settings.thinkingEffort, settings.model))
        }
    }
    return JsonObject(root).toString()
}

/** Only exposed textual reasoning is rendered; encrypted/redacted traces are deliberately ignored. */
internal fun exposedReasoning(root: JsonObject): String? {
    fun textual(element: JsonElement?): String = when (element) {
        is JsonPrimitive -> if (element.isString) element.content else ""
        is JsonArray -> element.joinToString("") { textual(it) }
        is JsonObject -> {
            val type = element["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (type.contains("encrypted") || type.contains("redacted")) ""
            else textual(element["text"] ?: element["thinking"] ?: element["content"] ?: element["summary"])
        }
        else -> ""
    }
    return listOf("reasoning_content", "reasoning", "reasoning_details", "thinking")
        .firstNotNullOfOrNull { key -> textual(root[key]).takeIf { it.isNotBlank() } }
}

internal fun normalizeReasoningPayload(payload: String, json: Json): String {
    val root = json.parseToJsonElement(payload).jsonObject
    val choices = root["choices"] as? JsonArray ?: return payload
    val normalized = choices.map { choice ->
        val obj = choice as? JsonObject ?: return@map choice
        val container = if (obj["delta"] is JsonObject) "delta" else "message"
        val content = obj[container] as? JsonObject ?: return@map choice
        val text = content["content"]
        val updated = content.toMutableMap()
        // null is common in reasoning-only chunks and non-streaming responses.
        if (text == JsonNull) updated["content"] = JsonPrimitive("")
        exposedReasoning(content)?.let { updated["reasoning_content"] = JsonPrimitive(it) }
        // These aliases can be arrays/objects. Leaving them in a String DTO would discard the entire chunk.
        updated.remove("reasoning")
        updated.remove("thinking")
        updated.remove("reasoning_details")
        if ((updated["reasoning_content"] as? JsonPrimitive)?.isString != true) updated.remove("reasoning_content")
        JsonObject(obj + (container to JsonObject(updated)))
    }
    return JsonObject(root + ("choices" to JsonArray(normalized))).toString()
}