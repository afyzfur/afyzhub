package com.afyzfur.afyzhub.data.image

import com.afyzfur.afyzhub.domain.model.AiProvider
import kotlinx.serialization.Serializable

@Serializable
data class ImageGenerationOptions(
    val mode: ImageGenerationMode = ImageGenerationMode.AUTO,
    val aspect: String = "1:1",
    val resolution: String = "1K",
    val quality: String = "auto",
    val count: Int = 1,
    val customPath: String = "v1/images/generations",
    val customBody: String = """{"model":"{{model}}","prompt":"{{prompt}}"}""",
    val resultPath: String = "data.*.url",
    val imageOnly: Boolean = false,
    val resultBase64: Boolean = false
) {
    fun resolved(provider: AiProvider, model: String, baseUrl: String = ""): ImageGenerationMode? = when (mode) {
        ImageGenerationMode.AUTO -> {
            val name = model.lowercase(java.util.Locale.ROOT).substringAfterLast('/')
            val host = runCatching { java.net.URI(baseUrl).host?.lowercase(java.util.Locale.ROOT) }.getOrNull()
            val diffusion = Regex("^(flux[.1_-]|stable-diffusion-|sdxl[-._]|qwen-image(?:$|-)|z-image(?:$|-)|kolors(?:$|-)|playground-v2|hidream-i1|hunyuanimage|ideogram-v|recraft-v)").containsMatchIn(name)
            val geminiImage = name.startsWith("gemini-") && "image" in name || name.startsWith("nano-banana")
            val seedream = name.startsWith("doubao-seedream-") || name.startsWith("seedream-")
            when {
                host == "openrouter.ai" && (geminiImage || seedream || name.startsWith("gpt-image") || diffusion) -> ImageGenerationMode.OPENROUTER_IMAGES
                name.startsWith("gpt-image") || name.startsWith("dall-e") -> ImageGenerationMode.IMAGES
                provider == AiProvider.GEMINI && name.startsWith("imagen-") -> ImageGenerationMode.IMAGEN
                provider == AiProvider.GEMINI && ("image" in name || "banana" in name) -> ImageGenerationMode.GEMINI
                provider == AiProvider.OPENAI && geminiImage -> ImageGenerationMode.CHAT
                seedream && provider == AiProvider.OPENAI -> ImageGenerationMode.SEEDREAM
                name.startsWith("wanx2.") && name.endsWith("-t2i-turbo") && host == "dashscope.aliyuncs.com" -> ImageGenerationMode.WAN
                diffusion && host in setOf("api.siliconflow.cn", "api.siliconflow.com") -> ImageGenerationMode.SILICONFLOW
                diffusion && host in setOf("api.together.xyz", "api.together.ai") -> ImageGenerationMode.TOGETHER
                diffusion && provider == AiProvider.OPENAI -> ImageGenerationMode.COMPAT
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
        if (mode == ImageGenerationMode.CUSTOM) {
            imageApiPath(mode, "preview", false, this)
            renderTemplate("preview", "preview", emptyList(), preview = true)
        }
    }
}

@Serializable
enum class ImageGenerationMode(val label: String) {
    AUTO("自动识别"), TEXT("普通对话"), IMAGES("OpenAI 图片接口"),
    GEMINI("Gemini 原生生图"), RESPONSES("Responses 生图工具"), CHAT("聊天接口生图"),
    COMPAT("精简 Images 兼容"), SILICONFLOW("硅基流动"), TOGETHER("Together"),
    SEEDREAM("火山方舟 Seedream"), OPENROUTER("OpenRouter Chat 图片输出"), OPENROUTER_IMAGES("OpenRouter Images"), IMAGEN("Google Imagen"),
    WEBUI("Stable Diffusion WebUI"), WAN("百炼万相 · 异步文生图"), CUSTOM("自定义 JSON 接口")
}
