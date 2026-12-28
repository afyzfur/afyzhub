// SPDX-FileCopyrightText: 2026 afyzfur
// SPDX-License-Identifier: AGPL-3.0-only

package com.afyzfur.afyzhub.ui.components

internal enum class ModelIconKind(vararg val names: String) {
    OPENAI("gpt", "chatgpt", "openai"),
    CLAUDE("claude"),
    GEMINI("gemini"),
    GEMMA("gemma"),
    DEEPSEEK("deepseek", "deep-seek", "深度求索"),
    GROK("grok", "xai"),
    QWEN("qwen", "qwq", "qvq", "通义", "千问"),
    KIMI("kimi", "moonshot", "月之暗面"),
    GLM("glm", "chatglm", "zhipu", "智谱"),
    MINIMAX("minimax", "abab"),
    DOUBAO("doubao", "豆包"),
    HUNYUAN("hunyuan", "hunyuanimage", "hunyuanvideo", "混元", "tencent", "腾讯"),
    MISTRAL("mistral", "mixtral"),
    META("llama", "meta"),
    STEPFUN("stepfun", "阶跃"),
    INTERNLM("internlm", "书生"),
    COHERE("cohere", "command"),
    ANTHROPIC("anthropic"),
    NVIDIA("nvidia"),
    BYTEDANCE("bytedance", "字节", "seedream", "seedance"),
    ALIYUN("aliyun", "阿里云", "百炼", "dashscope", "wan", "wanx", "wanxiang", "wanvideo", "万相"),
    GOOGLE("google"),
    OPENROUTER("openrouter"),
    AIHUBMIX("aihubmix"),
    AI302("302", "302ai"),
    GROQ("groq"),
    CEREBRAS("cerebras"),
    OLLAMA("ollama"),
    FLUX("flux", "black-forest-labs"),
    STABILITY("stability", "stabilityai", "stable-diffusion", "stablediffusion", "sdxl", "sd3"),
    MIDJOURNEY("midjourney", "mid-journey"),
    DALLE("dall-e", "dalle"),
    IDEOGRAM("ideogram"),
    RECRAFT("recraft"),
    KOLORS("kolors", "可图"),
    PIXART("pixart", "pixartalpha", "pixartsigma"),
    NANO_BANANA("nano-banana", "nanobanana"),
    JIMENG("jimeng", "即梦"),
    SORA("sora"),
    KLING("kling", "klingai", "可灵"),
    HAILUO("hailuo", "海螺"),
    RUNWAY("runway", "runwayml"),
    PIKA("pika"),
    LUMA("luma", "dream-machine"),
    PIXVERSE("pixverse"),
    COGVIDEO("cogvideo", "cogvideox"),
    VIDU("vidu", "viduq"),
    PERPLEXITY("perplexity", "sonar", "pplx"),
    YI("yi", "零一万物", "01-ai"),
    BAICHUAN("baichuan", "百川"),
    WENXIN("ernie", "wenxin", "文心"),
    SPARK("spark", "sparkdesk", "iflytek", "讯飞", "星火"),
    LONGCAT("longcat"),
    SENSENOVA("sensenova", "商汤", "日日新"),
    BAIDU("baidu", "百度", "qianfan", "千帆"),
    ALIBABA("alibaba", "z-image", "zimage"),
    DEEPMIND("deepmind", "imagen", "veo"),
    VOLCENGINE("volcengine", "火山"),
    TOGETHER("together", "togetherai"),
    MODELSCOPE("modelscope", "魔搭"),
    SILICONCLOUD("siliconcloud", "siliconflow", "硅基流动"),
    FAL("fal", "fal-ai"),
    COMFYUI("comfyui")
}

private val aliases = ModelIconKind.entries.flatMap { kind ->
    kind.names.map { name -> name to kind }
}.toMap()

// 复合别名先于普通单词；只把版本号当后缀，不让 z-image 误中 z-imagery。
private val nameParts = Regex(
    aliases.keys.filter { name -> name.any { it == '-' || it.code > 127 } }
        .sortedByDescending { it.length }
        .joinToString("|", postfix = "|[a-z0-9]+") { name ->
            if ('-' in name) Regex.escape(name) + "(?![a-z])" else Regex.escape(name)
        }
)
private val separators = Regex("[_.·\\s-]+")

/** 中转名称中靠后的模型名优先于平台前缀。允许 Qwen3、Llama3 等紧连版本号。 */
internal fun matchModelIcon(modelName: String): ModelIconKind? {
    val normalized = modelName.lowercase().replace(separators, "-")
    var result: ModelIconKind? = null
    for (part in nameParts.findAll(normalized)) {
        val word = part.value
        val kind = if (word.length == 2 && word[0] == 'o' && word[1].isDigit()) {
            ModelIconKind.OPENAI
        } else {
            aliases[word] ?: aliases[word.takeWhile { !it.isDigit() }]
        }
        if (kind != null) result = kind
    }
    return result
}

internal fun modelInitial(modelName: String): String =
    modelName.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
