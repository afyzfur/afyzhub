package com.afyzfur.afyzhub.data.image

import kotlinx.serialization.json.*
import java.util.Base64

/** Substitute whole JSON values only: prompt text can never introduce new keys. */
internal fun ImageGenerationOptions.renderTemplate(model: String, prompt: String, images: List<ByteArray>, preview: Boolean = false): JsonObject {
    require(customBody.length in 2..8192) { "请求模板须为 2～8192 字符的 JSON 对象" }
    var depth = 0
    var quoted = false
    var escaped = false
    customBody.forEach { c ->
        if (quoted) {
            if (escaped) escaped = false
            else if (c == '\\') escaped = true
            else if (c == '"') quoted = false
        } else when (c) {
            '"' -> quoted = true
            '{', '[' -> { depth++; require(depth <= 16) { "模板嵌套过深" } }
            '}', ']' -> depth--
        }
    }
    val template = try { Json.parseToJsonElement(customBody).jsonObject }
    catch (_: IllegalArgumentException) { throw IllegalArgumentException("请求模板不是有效的 JSON 对象") }
    require(resultPath.length in 1..200 && resultPath.split('.').let { parts ->
        parts.size <= 12 && parts.all { it == "*" || it.matches(Regex("[a-zA-Z0-9_-]+")) }
    }) { "结果路径示例：data.*.url 或 output.0" }
    var hasPrompt = false
    var hasImage = false
    val (width, height) = dimensions()
    fun replace(value: JsonElement, depth: Int): JsonElement {
        require(depth <= 16) { "模板嵌套过深" }
        return when (value) {
            is JsonObject -> JsonObject(value.mapValues { replace(it.value, depth + 1) })
            is JsonArray -> JsonArray(value.map { replace(it, depth + 1) })
            is JsonPrimitive -> when (value.content) {
                "{{prompt}}" -> { require(!hasPrompt) { "提示词占位符不可重复" }; hasPrompt = true; JsonPrimitive(prompt) }
                "{{model}}" -> JsonPrimitive(model)
                "{{width}}" -> JsonPrimitive(width)
                "{{height}}" -> JsonPrimitive(height)
                "{{aspect}}" -> JsonPrimitive(aspect)
                "{{image}}", "{{base64}}" -> {
                    require(!hasImage && (preview || images.size == 1)) { "该模板需要且仅支持一张参考图" }
                    hasImage = true
                    val bytes = images.firstOrNull() ?: byteArrayOf()
                    val prefix = if (value.content == "{{image}}") "data:${imageMime(bytes)};base64," else ""
                    JsonPrimitive(prefix + Base64.getEncoder().encodeToString(bytes))
                }
                else -> { require("{{" !in value.content) { "占位符须单独作为字段值，请检查拼写" }; value }
            }
        }
    }
    val result = replace(template, 0).jsonObject
    require(hasPrompt) { "请将 {{prompt}} 作为提示词字段的字符串值" }
    require(hasImage || images.isEmpty()) { "模板未指定参考图字段，请添加 {{image}} 或移除附件" }
    return result
}

internal fun ImageGenerationOptions.extractResult(root: JsonObject): ImageGenerationResult {
    var values: List<JsonElement> = listOf(root)
    for (key in resultPath.split('.')) {
        values = values.flatMap { node -> when (node) {
            is JsonObject -> listOfNotNull(node[key])
            is JsonArray -> if (key == "*") node else listOfNotNull(key.toIntOrNull()?.let { node.getOrNull(it) })
            else -> emptyList()
        } }
        require(values.size <= 4) { "路径匹配超过四项，请使用具体数组下标" }
    }
    val images = values.map {
        val value = (it as? JsonPrimitive)?.takeIf { item -> item.isString }?.content?.trim().orEmpty()
        require(value.isNotEmpty()) { "返回值不是图片字符串，请核对结果路径" }
        when {
            value.startsWith("data:image/") && ";base64," in value -> GeneratedImage(data = value.substringAfter(";base64,"))
            resultBase64 -> GeneratedImage(data = value)
            value.startsWith("https://") || value.startsWith("http://") -> GeneratedImage(url = value)
            else -> error("请核对图片 URL 路径或选择 Base64")
        }
    }
    require(images.isNotEmpty()) { "未匹配到图片，请检查结果路径 $resultPath；请先查服务端记录，避免重复付费" }
    return ImageGenerationResult("", images.distinct())
}
