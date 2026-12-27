// SPDX-FileCopyrightText: 2026 afyzfur
// SPDX-License-Identifier: AGPL-3.0-only

package com.afyzfur.afyzhub.ui.components

internal enum class ModelIconKind(vararg val names: String) {
    OPENAI("gpt", "chatgpt", "openai"),
    CLAUDE("claude"),
    GEMINI("gemini", "nano-banana"),
    GEMMA("gemma"),
    DEEPSEEK("deepseek", "deep-seek", "深度求索"),
    GROK("grok", "xai"),
    QWEN("qwen", "qwq", "qvq", "通义", "千问"),
    KIMI("kimi", "moonshot", "月之暗面"),
    GLM("glm", "chatglm", "zhipu", "智谱"),
    MINIMAX("minimax", "abab"),
    DOUBAO("doubao", "豆包"),
    HUNYUAN("hunyuan", "混元", "tencent", "腾讯"),
    MISTRAL("mistral", "mixtral"),
    META("llama", "meta"),
    STEPFUN("stepfun", "阶跃"),
    INTERNLM("internlm", "书生"),
    COHERE("cohere", "command"),
    ANTHROPIC("anthropic"),
    NVIDIA("nvidia"),
    BYTEDANCE("bytedance", "字节", "火山"),
    ALIYUN("aliyun", "阿里云", "百炼", "dashscope"),
    GOOGLE("google"),
    OPENROUTER("openrouter"),
    AIHUBMIX("aihubmix"),
    AI302("302", "302ai"),
    GROQ("groq"),
    CEREBRAS("cerebras"),
    OLLAMA("ollama")
}

private val aliases = ModelIconKind.entries.flatMap { kind ->
    kind.names.map { name -> name to kind }
}.toMap()

private val nameParts = Regex(
    aliases.keys.filter { name -> name.any { it == '-' || it.code > 127 } }
        .joinToString("|", postfix = "|[a-z0-9]+") { Regex.escape(it) }
)

/** 中转名称中靠后的模型名优先于平台前缀。允许 Qwen3、Llama3 等紧连版本号。 */
internal fun matchModelIcon(modelName: String): ModelIconKind? {
    var result: ModelIconKind? = null
    for (part in nameParts.findAll(modelName.lowercase())) {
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
