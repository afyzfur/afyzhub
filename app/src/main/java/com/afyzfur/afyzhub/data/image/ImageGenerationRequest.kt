package com.afyzfur.afyzhub.data.image

import kotlinx.serialization.json.*
import java.util.Base64

internal fun imageGenerationFields(model: String, prompt: String, options: ImageGenerationOptions): JsonObject = buildJsonObject {
    options.validate()
    require(options.aspect in listOf("1:1", "3:2", "2:3")) { "OpenAI 图片接口支持方形、横向 3:2 和纵向 2:3" }
    require(options.resolution == "1K") { "OpenAI 图片接口使用原生尺寸，请选择 1K；2K/4K 仅对支持的 Gemini 模型开放" }
    val dalle3 = model.lowercase(java.util.Locale.ROOT).contains("dall-e-3")
    val dalle2 = model.lowercase(java.util.Locale.ROOT).contains("dall-e-2")
    require(!dalle3 || options.count == 1) { "DALL·E 3 每次只支持生成 1 张" }
    require(!dalle2 || options.aspect == "1:1") { "DALL·E 2 仅支持方形图片" }
    put("model", model); put("prompt", prompt); put("n", options.count)
    put("size", when (options.aspect) {
        "3:2" -> if (dalle3) "1792x1024" else "1536x1024"
        "2:3" -> if (dalle3) "1024x1792" else "1024x1536"
        else -> "1024x1024"
    })
    if (dalle3) {
        if (options.quality != "auto") put("quality", if (options.quality == "high") "hd" else "standard")
    } else if (!dalle2 && options.quality != "auto") put("quality", options.quality)
    // GPT Image returns base64 by default and rejects response_format on some versions.
}

internal fun buildImageGenerationRequest(
    mode: ImageGenerationMode, model: String, prompt: String, images: List<ByteArray>, options: ImageGenerationOptions
): JsonObject {
    options.validate()
    require(images.size <= 4) { "最多使用 4 张参考图片" }
    if (mode == ImageGenerationMode.IMAGES) return imageGenerationFields(model, prompt, options)
    if (mode !in listOf(ImageGenerationMode.GEMINI, ImageGenerationMode.RESPONSES, ImageGenerationMode.CHAT)) {
        return additionalImageBody(mode, model, prompt, images, options)
    }
    require(options.count == 1) { "此生图方式每次支持 1 张；多张生成请使用 OpenAI 图片接口" }
    val encoded = images.map { bytes -> imageMime(bytes) to Base64.getEncoder().encodeToString(bytes) }
    return buildJsonObject {
        if (mode == ImageGenerationMode.GEMINI) {
            require(options.quality == "auto") { "Gemini 使用分辨率控制画质，请将质量设为自动" }
            putJsonArray("contents") { add(buildJsonObject {
                put("role", "user")
                putJsonArray("parts") {
                    add(buildJsonObject { put("text", prompt) })
                    encoded.forEach { (mime, data) -> add(buildJsonObject {
                        putJsonObject("inlineData") { put("mimeType", mime); put("data", data) }
                    }) }
                }
            }) }
            putJsonObject("generationConfig") {
                putJsonArray("responseModalities") { add("TEXT"); add("IMAGE") }
                putJsonObject("imageConfig") {
                    put("aspectRatio", options.aspect)
                    // The default image model also works on versions predating imageSize.
                    if (options.resolution != "1K") put("imageSize", options.resolution)
                }
            }
        } else {
            put("model", model); put("stream", false)
            if (mode == ImageGenerationMode.RESPONSES) {
                require(options.resolution == "1K" && options.aspect in listOf("1:1", "3:2", "2:3")) {
                    "Responses 生图使用 1K 原生尺寸，支持 1:1、3:2、2:3"
                }
                put("store", false)
                putJsonArray("input") { add(buildJsonObject {
                    put("role", "user")
                    putJsonArray("content") {
                        add(buildJsonObject { put("type", "input_text"); put("text", prompt) })
                        encoded.forEach { (mime, data) -> add(buildJsonObject {
                            put("type", "input_image"); put("image_url", "data:$mime;base64,$data")
                        }) }
                    }
                }) }
                putJsonArray("tools") { add(buildJsonObject {
                    put("type", "image_generation")
                    put("size", when (options.aspect) { "3:2" -> "1536x1024"; "2:3" -> "1024x1536"; else -> "1024x1024" })
                    if (options.quality != "auto") put("quality", options.quality)
                }) }
                putJsonObject("tool_choice") { put("type", "image_generation") }
            } else {
                require(mode == ImageGenerationMode.CHAT) { "请选择有效的生图方式" }
                require(options.quality == "auto") { "聊天生图的质量取决于服务端，请选择自动" }
                putJsonArray("messages") { add(buildJsonObject {
                    put("role", "user")
                    putJsonArray("content") {
                        add(buildJsonObject { put("type", "text"); put("text", prompt) })
                        encoded.forEach { (mime, data) -> add(buildJsonObject {
                            put("type", "image_url"); putJsonObject("image_url") { put("url", "data:$mime;base64,$data") }
                        }) }
                    }
                }) }
                putJsonObject("image_config") { put("aspect_ratio", options.aspect); put("image_size", options.resolution) }
            }
        }
    }
}