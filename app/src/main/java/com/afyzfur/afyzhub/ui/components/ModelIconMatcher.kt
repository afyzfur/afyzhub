// SPDX-FileCopyrightText: 2026 afyzfur
// SPDX-License-Identifier: AGPL-3.0-only

package com.afyzfur.afyzhub.ui.components

internal enum class ModelIconKind(vararg val names: String) {
    OPENAI("gpt", "chatgpt", "openai"),
    CLAUDE("claude"),
    GEMINI("gemini"),
    GEMMA("gemma"),
    DEEPSEEK("deepseek", "deep-seek", "深度求索"),
    GROK("grok"),
    QWEN("qwen", "qwq", "qvq", "千问", "通义千问"),
    KIMI("kimi"),
    GLM("glm", "chatglm", "zhipu", "智谱"),
    MINIMAX("minimax"),
    DOUBAO("doubao", "豆包"),
    HUNYUAN("hunyuan", "混元"),
    MISTRAL("mistral", "mixtral"),
    META("meta"),
    STEPFUN("stepfun", "阶跃"),
    INTERNLM("internlm", "书生"),
    COHERE("cohere"),
    ANTHROPIC("anthropic"),
    NVIDIA("nvidia"),
    BYTEDANCE("bytedance", "字节", "字节跳动"),
    ALIYUN("aliyun", "阿里云", "百炼", "dashscope"),
    GOOGLE("google"),
    OPENROUTER("openrouter"),
    AIHUBMIX("aihubmix"),
    AI302("302", "302ai", "302-ai"),
    GROQ("groq"),
    CEREBRAS("cerebras"),
    OLLAMA("ollama"),
    FLUX("flux"),
    STABILITY("stability", "stabilityai"),
    MIDJOURNEY("midjourney", "mid-journey"),
    DALLE("dall-e", "dalle"),
    IDEOGRAM("ideogram"),
    RECRAFT("recraft"),
    KOLORS("kolors", "可图"),
    NANO_BANANA("nano-banana", "nanobanana"),
    JIMENG("jimeng", "即梦"),
    SORA("sora"),
    KLING("kling", "klingai", "可灵"),
    HAILUO("hailuo", "海螺"),
    RUNWAY("runway", "runwayml"),
    PIKA("pika"),
    LUMA("luma"),
    PIXVERSE("pixverse"),
    COGVIDEO("cogvideo", "cogvideox"),
    VIDU("vidu", "viduq"),
    PERPLEXITY("perplexity", "pplx"),
    YI("yi", "零一万物", "01-ai"),
    BAICHUAN("baichuan", "百川"),
    WENXIN("ernie", "wenxin", "文心"),
    SPARK("spark", "sparkdesk", "星火"),
    LONGCAT("longcat"),
    SENSENOVA("sensenova", "日日新"),
    BAIDU("baidu", "百度"),
    ALIBABA("alibaba"),
    DEEPMIND("deepmind"),
    VOLCENGINE("volcengine", "火山", "火山引擎"),
    TOGETHER("together", "togetherai"),
    MODELSCOPE("modelscope", "魔搭"),
    SILICONCLOUD("siliconcloud", "siliconflow", "硅基流动"),
    FAL("fal", "fal-ai"),
    COMFYUI("comfyui")
}

private val aliases = ModelIconKind.entries.flatMap { kind ->
    kind.names.map { name -> name to kind }
}.toMap()

// 平台名本身可以显示品牌图标，但不能把它当作旗下所有模型的图标。
private val standalone = setOf(
    "openai", "meta", "cohere", "anthropic", "nvidia", "bytedance", "字节", "字节跳动",
    "aliyun", "阿里云", "百炼", "dashscope", "google", "openrouter", "aihubmix", "302", "302ai",
    "302-ai", "groq", "cerebras", "ollama", "stability", "stabilityai", "perplexity", "pplx",
    "baidu", "百度", "alibaba", "deepmind", "volcengine", "火山", "火山引擎", "together", "togetherai",
    "modelscope", "魔搭", "siliconcloud", "siliconflow", "硅基流动", "fal", "fal-ai", "comfyui"
)

// 这些名称没有独立图标，必须优先于 doubao-seedream 等组合中的品牌词。
private val initialOnly = Regex(
    """(?:^|[^a-z0-9])(z-?image|imagen|veo|seedream|seedance|wanxiang|wanvideo|wanx?|pixart(?:alpha|sigma)?|llama|stable-?diffusion|sdxl|sd3|sonar|command|dream-machine|abab)(?![a-z])|万相"""
)
private val nameParts = Regex(
    aliases.keys.filter { name -> name.any { it == '-' || it.code > 127 } }
        .sortedByDescending { it.length }
        .joinToString("|", postfix = "|[a-z0-9]+") { name ->
            if ('-' in name) Regex.escape(name) + "(?![a-z])" else Regex.escape(name)
        }
)
private val separators = Regex("[_.·\\s-]+")
private val relayTags = Regex("""^(?:\s*(?:\[[^\]]*\]|【[^】]*】)\s*)+""")
private val routeSuffix = Regex(
    """(?:/(?:v?\d+(?:\.\d+)*|pro|standard|turbo|fast|dev|text-to-video|image-to-video))+$""",
    RegexOption.IGNORE_CASE
)

// 名字空间不参与匹配，保留 fal-ai/kling-video/v2.1/pro 中的实际模型段。
private fun modelLabel(modelName: String): String {
    val path = modelName.trim().trimEnd('/').replace(routeSuffix, "")
    val label = path.substringAfterLast('/').trim()
    return label.replaceFirst(relayTags, "").ifBlank { label }
}

internal fun matchModelIcon(modelName: String): ModelIconKind? {
    val normalized = modelLabel(modelName).lowercase().replace(separators, "-")
    aliases[normalized]?.let { return it }
    if (initialOnly.containsMatchIn(normalized)) return null
    var result: ModelIconKind? = null
    for (part in nameParts.findAll(normalized)) {
        val word = part.value
        val key = if (word in aliases) word else word.takeWhile { !it.isDigit() }
        if (key in standalone) continue
        val kind = if (word.length == 2 && word[0] == 'o' && word[1].isDigit()) {
            ModelIconKind.OPENAI
        } else aliases[key]
        if (kind != null) result = kind
    }
    return result
}

internal fun modelInitial(modelName: String): String {
    val label = modelLabel(modelName)
    val normalized = label.lowercase().replace(separators, "-")
    val family = initialOnly.find(normalized)?.groups?.get(1)?.value
    return (family ?: label).firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
}
