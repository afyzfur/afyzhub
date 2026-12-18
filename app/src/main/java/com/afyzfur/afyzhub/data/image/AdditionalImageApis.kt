package com.afyzfur.afyzhub.data.image

import com.afyzfur.afyzhub.data.image.ImageGenerationMode.*
import kotlinx.serialization.json.*
import java.util.Base64

internal fun ImageGenerationOptions.dimensions(): Pair<Int, Int> = when (aspect) {
    "3:2" -> 1152 to 768
    "2:3" -> 768 to 1152
    "16:9" -> 1280 to 720
    "9:16" -> 720 to 1280
    else -> 1024 to 1024
}

internal fun imageApiPath(mode: ImageGenerationMode, model: String, refs: Boolean, options: ImageGenerationOptions): String = when (mode) {
    IMAGES -> if (refs) "v1/images/edits" else "v1/images/generations"
    COMPAT, SILICONFLOW, TOGETHER -> "v1/images/generations"
    GEMINI, IMAGEN -> {
        val name = model.removePrefix("models/")
        require(name.matches(Regex("[A-Za-z0-9_.-]+")) && name !in listOf(".", "..")) { "请输入 Google 原生模型 ID" }
        "v1beta/models/$name:" + if (mode == IMAGEN) "predict" else "generateContent"
    }
    SEEDREAM -> "api/v3/images/generations"
    OPENROUTER -> "api/v1/chat/completions"
    OPENROUTER_IMAGES -> "api/v1/images"
    RESPONSES -> "v1/responses"
    CHAT -> "v1/chat/completions"
    WEBUI -> "sdapi/v1/" + if (refs) "img2img" else "txt2img"
    WAN -> "api/v1/services/aigc/text2image/image-synthesis"
    CUSTOM -> options.customPath.trim().removePrefix("/").also { path ->
        require(path.length in 1..256 && path.split('/').all { it.matches(Regex("[a-zA-Z0-9_~-][a-zA-Z0-9._~-]*")) }) {
            "接口路径应相对当前 API 地址，不含域名、查询参数或 .."
        }
    }
    else -> error("请先选择生图方式")
}

internal fun additionalImageBody(mode: ImageGenerationMode, model: String, prompt: String, images: List<ByteArray>, o: ImageGenerationOptions): JsonObject {
    require(images.isEmpty() || mode in listOf(OPENROUTER, OPENROUTER_IMAGES, WEBUI, SEEDREAM, SILICONFLOW, CUSTOM)) { "${mode.label} 当前仅支持文生图，请移除参考图" }
    require(o.count == 1 || mode in listOf(IMAGEN, TOGETHER, WEBUI)) { "该方式每次仅提交一张" }
    val (w, h) = o.dimensions()
    fun data(bytes: ByteArray) = "data:${imageMime(bytes)};base64," + Base64.getEncoder().encodeToString(bytes)
    if (mode == CUSTOM) return o.renderTemplate(model, prompt, images)
    require(o.quality == "auto") { "此接口不使用通用质量参数，请选择自动" }
    require(o.resolution == "1K" || mode in listOf(SEEDREAM, OPENROUTER, OPENROUTER_IMAGES)) { "此接口只支持当前原生尺寸" }
    if (mode == COMPAT) require(o.aspect == "1:1") { "精简兼容模式由服务端决定尺寸" }
    return buildJsonObject {
        when (mode) {
            COMPAT -> { put("model", model); put("prompt", prompt) } // Omit non-portable optional fields.
            SILICONFLOW -> {
                put("model", model); put("prompt", prompt)
                require(images.size <= 1) { "硅基流动当前最多接收一张参考图" }
                val size = if (model.substringAfterLast('/').startsWith("FLUX.2", true)) {
                    when (o.aspect) {
                        "1:1" -> "512x512"
                        "16:9" -> "1024x576"
                        "9:16" -> "576x1024"
                        else -> error("硅基流动 FLUX.2 请选择 1:1、16:9 或 9:16")
                    }
                } else "${w}x$h"
                put("image_size", size)
                images.firstOrNull()?.let { put("image", data(it)) }
            }
            TOGETHER -> { put("model", model); put("prompt", prompt); put("width", w); put("height", h); put("n", o.count); put("response_format", "url") }
            IMAGEN -> {
                require(o.aspect in listOf("1:1", "16:9", "9:16")) { "Imagen 请使用方形、16:9 或 9:16" }
                putJsonArray("instances") { add(buildJsonObject { put("prompt", prompt) }) }
                putJsonObject("parameters") { put("sampleCount", o.count); put("aspectRatio", o.aspect) }
            }
            WEBUI -> {
                put("prompt", prompt)
                require(images.size <= 1) { "WebUI 图生图请只添加一张图片" }
                put("width", w); put("height", h); put("batch_size", o.count)
                putJsonObject("override_settings") { put("sd_model_checkpoint", model) }
                put("override_settings_restore_afterwards", true)
                images.firstOrNull()?.let { bytes ->
                    putJsonArray("init_images") { add(data(bytes)) }; put("denoising_strength", 0.65)
                }
            }
            SEEDREAM -> {
                put("model", model); put("prompt", prompt)
                val (sw, sh) = when (o.aspect) {
                    "3:2" -> 2496 to 1664
                    "2:3" -> 1664 to 2496
                    "16:9" -> 2560 to 1440
                    "9:16" -> 1440 to 2560
                    else -> 2048 to 2048
                }
                val scale = if (o.resolution == "4K") 2 else 1
                put("size", "${sw * scale}x${sh * scale}")
                put("response_format", "url")
                if (images.size == 1) put("image", data(images.first()))
                if (images.size > 1) putJsonArray("image") { images.forEach { add(data(it)) } }
            }
            OPENROUTER -> {
                put("model", model)
                put("stream", false)
                putJsonArray("modalities") { add("image"); if (!o.imageOnly) add("text") }
                putJsonObject("image_config") { put("aspect_ratio", o.aspect); put("image_size", o.resolution) }
                putJsonArray("messages") { add(buildJsonObject {
                    put("role", "user")
                    putJsonArray("content") {
                        add(buildJsonObject { put("type", "text"); put("text", prompt) })
                        images.forEach { bytes -> add(buildJsonObject {
                            put("type", "image_url"); putJsonObject("image_url") { put("url", data(bytes)) }
                        }) }
                    }
                }) }
            }
            OPENROUTER_IMAGES -> {
                put("model", model); put("prompt", prompt); put("response_format", "url")
                put("aspect_ratio", o.aspect)
                if (o.resolution != "1K") put("resolution", o.resolution)
                if (images.isNotEmpty()) putJsonArray("input_references") {
                    images.forEach { bytes -> add(buildJsonObject { put("type", "image_url"); putJsonObject("image_url") { put("url", data(bytes)) } }) }
                }
            }
            WAN -> {
                put("model", model)
                putJsonObject("input") { put("prompt", prompt) }
                putJsonObject("parameters") { put("size", "${w}*$h"); put("n", 1) }
            }
            else -> error("未知生图接口")
        }
    }
}
