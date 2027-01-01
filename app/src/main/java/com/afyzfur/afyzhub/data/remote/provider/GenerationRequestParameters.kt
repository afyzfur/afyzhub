package com.afyzfur.afyzhub.data.remote.provider

import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.data.settings.GenerationParameter
import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import kotlinx.serialization.json.*

/** Applied to both streaming and non-streaming requests, using protocol-specific field names. */
internal fun applyGenerationParameters(body: String, settings: AppSettings, json: Json): String {
    val parameters = settings.generationParameters
    require(parameters.validate() == null) { parameters.validate().orEmpty() }
    val root = json.parseToJsonElement(body).jsonObject.toMutableMap()
    val provider = settings.provider
    val target = if (provider == AiProvider.GEMINI) {
        root["generationConfig"]?.jsonObject?.toMutableMap() ?: mutableMapOf()
    } else root
    val nativeThinking = ThinkingEffort.supportsNativeThinking(provider, settings.model)
    for (spec in GenerationParameter.entries) {
        val value = parameters.values[spec.apiName] ?: continue
        if (!spec.supported(provider)) continue
        if (spec == GenerationParameter.TEMPERATURE && provider in setOf(AiProvider.OPENAI, AiProvider.OPENAI_RESPONSES) && ThinkingEffort.isNativeOpenAiReasoner(settings.model)) continue
        if (provider == AiProvider.ANTHROPIC && settings.thinkingEnabled && nativeThinking &&
            spec in setOf(GenerationParameter.TEMPERATURE, GenerationParameter.TOP_P, GenerationParameter.TOP_K)) continue
        // Claude only accepts temperature up to 1.
        require(!(provider == AiProvider.ANTHROPIC && spec == GenerationParameter.TEMPERATURE && value > 1.0)) {
            "Claude 温度范围为 0～1，请调整温度或关闭此参数"
        }
        if (provider == AiProvider.ANTHROPIC && spec == GenerationParameter.TEMPERATURE &&
            parameters.values.containsKey("top_p")) continue
        val name = if (provider == AiProvider.OPENAI && ThinkingEffort.isNativeOpenAiReasoner(settings.model) && spec == GenerationParameter.MAX_TOKENS)
            "max_completion_tokens" else spec.requestName(provider)
        if (provider == AiProvider.ANTHROPIC && spec == GenerationParameter.MAX_TOKENS) {
            val budget = root["thinking"]?.jsonObject?.get("budget_tokens")?.jsonPrimitive?.intOrNull
            require(budget == null || value > budget) { "最大生成 Token 数必须大于 Claude 思考预算 $budget" }
        }
        target[name] = if (spec.integer) JsonPrimitive(value.toLong()) else JsonPrimitive(value)
    }
    if (parameters.customEnabled) {
        val custom = json.parseToJsonElement(parameters.customJson).jsonObject
        // Older custom JSON may force a vendor thinking switch. Keep the saved JSON intact,
        // but never let it turn thinking back on when the user selected guidance or OFF.
        if (!settings.thinkingEnabled && custom["enable_thinking"]?.let { it is JsonPrimitive && it.booleanOrNull == true } == true) {
            target.putAll(custom - "enable_thinking")
        } else target.putAll(custom)
    }
    if (provider == AiProvider.GEMINI && target.isNotEmpty()) root["generationConfig"] = JsonObject(target)
    return JsonObject(root).toString()
}
