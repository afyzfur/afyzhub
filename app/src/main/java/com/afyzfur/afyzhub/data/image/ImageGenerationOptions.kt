package com.afyzfur.afyzhub.data.image

import com.afyzfur.afyzhub.domain.model.AiProvider
import kotlinx.serialization.Serializable

@Serializable
data class ImageGenerationOptions(
    val mode: ImageGenerationMode = ImageGenerationMode.AUTO,
    val aspect: String = "1:1",
    val resolution: String = "1K",
    val quality: String = "auto",
    val count: Int = 1
) {
    fun resolved(provider: AiProvider, model: String): ImageGenerationMode? = when (mode) {
        ImageGenerationMode.AUTO -> {
            val name = model.lowercase(java.util.Locale.ROOT).substringAfterLast('/')
            when {
                name.startsWith("gpt-image") || name.startsWith("dall-e") -> ImageGenerationMode.IMAGES
                provider == AiProvider.GEMINI && (name.contains("image") || name.contains("banana")) -> ImageGenerationMode.GEMINI
                else -> null
            }
        }
        ImageGenerationMode.TEXT -> null
        else -> mode
    }
    fun validate() {
        require(aspect in listOf("1:1", "3:2", "2:3", "16:9", "9:16")) { "不支持的图片比例" }
        require(resolution in listOf("1K", "2K", "4K")) { "不支持的分辨率" }
        require(quality in listOf("auto", "low", "medium", "high")) { "不支持的图片质量" }
        require(count in 1..4) { "每次最多生成 4 张图片" }
    }
}

@Serializable
enum class ImageGenerationMode(val label: String) {
    AUTO("自动识别"), TEXT("普通对话"), IMAGES("OpenAI 图片接口"),
    GEMINI("Gemini 原生生图"), RESPONSES("Responses 生图工具"), CHAT("聊天接口生图")
}
