package com.afyzfur.afyzhub.data.settings

import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

/** A null value means disabled; request serializers must omit it. Stored independently in each parameter group. */
@Serializable
data class GenerationParameters(
    val values: Map<String, Double> = emptyMap(),
    val customEnabled: Boolean = false,
    val customJson: String = "{}",
    val tokenUnit: TokenUnit = TokenUnit.K,
    val savedValues: Map<String, Double> = emptyMap(),
    val thinkingEnabled: Boolean = false,
    val thinkingEffort: ThinkingEffort = ThinkingEffort.DEFAULT,
    val thinkingGuidanceEnabled: Boolean = false
) {
    fun withNativeThinking(enabled: Boolean) = copy(
        thinkingEnabled = enabled, thinkingGuidanceEnabled = !enabled && thinkingGuidanceEnabled
    )

    fun withThinkingGuidance(enabled: Boolean) = copy(
        thinkingEnabled = !enabled && thinkingEnabled, thinkingGuidanceEnabled = enabled
    )

    fun validate(): String? {
        for ((key, value) in savedValues + values) {
            val spec = GenerationParameter.entries.firstOrNull { it.apiName == key }
                ?: return "未知参数：$key"
            if (!value.isFinite() || value < spec.minimum || value > spec.maximum || (spec.integer && value % 1.0 != 0.0)) {
                return "${spec.title}需要${if (spec.integer) "整数，" else ""}范围 ${spec.minimum}～${spec.maximum}"
            }
        }
        return validateCustomParameters(customJson)
    }
}

enum class GenerationParameter(
    val apiName: String, val title: String, val description: String,
    val minimum: Double, val maximum: Double, val initial: Double,
    val integer: Boolean = false, val category: Int
) {
    MAX_TOKENS("max_tokens", "最大生成 Token 数", "限制单次回复的输出长度。Claude 的思考预算也计入输出上限。", 1.0, 2_147_483_647.0, 4096.0, true, 0),
    TEMPERATURE("temperature", "温度", "控制随机性；较低的值更稳定。支持原生思考的 OpenAI 模型及开启思考的 Claude 不发送此项。", 0.0, 2.0, 0.7, category = 1),
    TOP_P("top_p", "Top-P 采样", "仅考虑累计概率达到此比例的候选。Claude 开启思考时不发送此项。", 0.0, 1.0, 0.9, category = 1),
    TOP_K("top_k", "Top-K 采样", "仅考虑概率最高的 K 个候选；OpenAI 兼容接口需由服务端支持此扩展。", 1.0, 2_147_483_647.0, 40.0, true, 1),
    PRESENCE("presence_penalty", "存在惩罚", "提高谈论新主题的倾向；适用于 OpenAI 兼容协议与 Gemini。", -2.0, 2.0, 0.0, category = 2),
    FREQUENCY("frequency_penalty", "频率惩罚", "按出现次数减少重复词语；适用于 OpenAI 兼容协议与 Gemini。", -2.0, 2.0, 0.0, category = 2),
    REPETITION("repetition_penalty", "重复惩罚", "1 表示不惩罚，大于 1 减少重复；需要 OpenAI 兼容服务支持此扩展。", 0.01, 100.0, 1.0, category = 2);

    fun supported(provider: AiProvider): Boolean = if (provider == AiProvider.OPENAI_RESPONSES) {
        this in setOf(MAX_TOKENS, TEMPERATURE, TOP_P)
    } else when (this) {
        REPETITION -> provider == AiProvider.OPENAI
        PRESENCE, FREQUENCY -> provider != AiProvider.ANTHROPIC
        else -> true
    }

    fun maximumFor(provider: AiProvider): Double =
        if (this == TEMPERATURE && provider == AiProvider.ANTHROPIC) 1.0 else maximum

    fun requestName(provider: AiProvider): String = if (provider == AiProvider.GEMINI) when (this) {
        MAX_TOKENS -> "maxOutputTokens"
        TOP_P -> "topP"
        TOP_K -> "topK"
        PRESENCE -> "presencePenalty"
        FREQUENCY -> "frequencyPenalty"
        else -> apiName
    } else if (provider == AiProvider.OPENAI_RESPONSES && this == MAX_TOKENS) "max_output_tokens" else apiName
}

private val protectedParameterNames = setOf(
    "input", "instructions", "store", "previous_response_id", "reasoning", "max_output_tokens", "model", "messages", "stream", "stream_options", "contents", "system", "systemInstruction",
    "generationConfig", "tools", "tool_choice", "thinking", "thinkingConfig", "reasoning_effort",
    "max_tokens", "max_completion_tokens", "maxOutputTokens", "temperature", "top_p", "topP", "top_k", "topK",
    "presence_penalty", "frequency_penalty", "repetition_penalty", "presencePenalty", "frequencyPenalty"
)

fun validateCustomParameters(raw: String): String? {
    val obj = try { Json.parseToJsonElement(raw) as? JsonObject } catch (_: Exception) { null }
        ?: return "请输入有效的 JSON 对象，例如 {\"seed\": 42}"
    if (obj.keys.any { it.isBlank() }) return "自定义参数名不能为空"
    val reserved = obj.keys.firstOrNull { it in protectedParameterNames }
    return reserved?.let { "参数 $it 由专用设置管理，请勿在自定义参数中覆盖" }
}

/** Decimal units: 1 K = 1,000 tokens, 1 M = 1,000,000 tokens. */
@Serializable
enum class TokenUnit(val multiplier: Long) {
    K(1_000), M(1_000_000);

    fun parse(text: String): Double? = try {
        val tokens = text.toBigDecimal().multiply(java.math.BigDecimal.valueOf(multiplier)).longValueExact()
        tokens.takeIf { it in 1..Int.MAX_VALUE.toLong() }?.toDouble()
    } catch (_: NumberFormatException) { null } catch (_: ArithmeticException) { null }

    fun display(tokens: Double): String = java.math.BigDecimal.valueOf(tokens.toLong())
        .divide(java.math.BigDecimal.valueOf(multiplier)).stripTrailingZeros().toPlainString()
}

fun GenerationParameters.summary(category: Int): String {
    if (category == 3) {
        if (!customEnabled) return "未设置"
        val obj = Json.parseToJsonElement(customJson).jsonObject
        return if (obj.isEmpty()) "未设置" else obj.entries.joinToString(" · ") { (key, value) -> "$key=$value" }.take(100)
    }
    return GenerationParameter.entries.filter { it.category == category }.mapNotNull { spec ->
        values[spec.apiName]?.let { value ->
            val formatted = if (spec == GenerationParameter.MAX_TOKENS) "${tokenUnit.display(value)} ${tokenUnit.name}"
                else java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
            "${spec.title} $formatted"
        }
    }.joinToString(" · ").ifEmpty { "未设置" }
}
