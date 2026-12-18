package com.afyzfur.afyzhub.data.image

import kotlinx.serialization.json.*

internal data class GeneratedImage(val data: String? = null, val url: String? = null)
internal data class ImageGenerationResult(val text: String, val images: List<GeneratedImage>)

/** Restrict extraction to documented image fields; never treat arbitrary text as a file path. */
internal fun parseGeneratedImages(root: JsonObject, mode: ImageGenerationMode? = null): ImageGenerationResult {
    val images = mutableListOf<GeneratedImage>()
    val text = mutableListOf<String>()
    fun primitive(obj: JsonObject, key: String) = (obj[key] as? JsonPrimitive)?.contentOrNull
    fun image(value: String?) {
        if (value.isNullOrBlank()) return
        when {
            value.startsWith("data:image/") && value.contains(";base64,") -> images += GeneratedImage(data = value.substringAfter(";base64,"))
            value.startsWith("https://") || value.startsWith("http://") -> images += GeneratedImage(url = value)
        }
    }
    fun block(obj: JsonObject) {
        primitive(obj, "b64_json")?.let { images += GeneratedImage(data = it) }
        (primitive(obj, "base64") ?: primitive(obj, "bytesBase64Encoded"))?.let { images += GeneratedImage(data = it) }
        primitive(obj, "url")?.let(::image)
        primitive(obj, "image")?.let(::image)
        listOf("image_url", "imageUrl", "image_urls", "imageUrls").forEach { key ->
            when (val link = obj[key]) {
                is JsonPrimitive -> image(link.contentOrNull)
                is JsonObject -> image(primitive(link, "url") ?: primitive(link, "image_url"))
                is JsonArray -> link.forEach { element ->
                    when (element) {
                        is JsonPrimitive -> image(element.contentOrNull)
                        is JsonObject -> image(primitive(element, "url") ?: primitive(element, "image_url"))
                        else -> Unit
                    }
                }
                else -> Unit
            }
        }
        val inline = (obj["inlineData"] ?: obj["inline_data"]) as? JsonObject
        if (inline != null) {
            val mime = primitive(inline, "mimeType") ?: primitive(inline, "mime_type")
            if (mime?.startsWith("image/") == true) primitive(inline, "data")?.let { images += GeneratedImage(data = it) }
        }
        if (primitive(obj, "type") == "image_generation_call") {
            primitive(obj, "result")?.let { images += GeneratedImage(data = it) }
        }
    }
    fun content(value: JsonElement?) {
        when (value) {
            is JsonPrimitive -> value.contentOrNull?.takeIf { it.isNotBlank() }?.let(text::add)
            is JsonArray -> value.forEach { element ->
                (element as? JsonObject)?.let { obj ->
                    block(obj)
                    if (primitive(obj, "type") !in listOf("thinking", "reasoning") && primitive(obj, "thought") != "true") {
                        primitive(obj, "text")?.takeIf { it.isNotBlank() }?.let(text::add)
                    }
                }
            }
            else -> Unit
        }
    }
    (root["data"] as? JsonObject)?.let(::block)
    (root["data"] as? JsonArray)?.forEach { (it as? JsonObject)?.let(::block) }
    (root["predictions"] as? JsonArray)?.forEach { (it as? JsonObject)?.let(::block) }
    val output = root["output"] as? JsonObject
    output?.let { obj ->
        obj["results"]?.let { results ->
            when (results) {
                is JsonArray -> results.forEach { (it as? JsonObject)?.let(::block) }
                is JsonObject -> block(results)
                else -> Unit
            }
        }
        block(obj)
    }
    (root["images"] as? JsonArray)?.forEach { element ->
        when (element) {
            is JsonObject -> block(element)
            is JsonPrimitive -> if (mode == ImageGenerationMode.WEBUI) images += GeneratedImage(data = element.content)
            else -> Unit
        }
    }
    (root["output"] as? JsonArray)?.forEach { element ->
        (element as? JsonObject)?.let { obj -> block(obj); if (primitive(obj,"type") == "message") content(obj["content"]) }
    }
    (root["candidates"] as? JsonArray)?.forEach { element ->
        val parts = (element as? JsonObject)?.get("content") as? JsonObject
        content(parts?.get("parts"))
    }
    val message = ((root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject)?.get("message") as? JsonObject
    if (message != null) {
        content(message["content"])
        (message["images"] as? JsonArray)?.forEach { (it as? JsonObject)?.let(::block) }
    }
    val markdown = Regex("!\\[[^\\]]*]\\((https?://[^\\s)]+|data:image/[^\\s)]+)\\)")
    val plain = text.joinToString("\n\n")
    markdown.findAll(plain).forEach { image(it.groupValues[1]) }
    return ImageGenerationResult(markdown.replace(plain, "").trim(), images.distinct())
}
