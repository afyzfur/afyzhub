// SPDX-FileCopyrightText: 2026 afyzfur
// SPDX-License-Identifier: AGPL-3.0-only

package com.afyzfur.afyzhub.ui.components

/** 短标记与显示名称分离，同系列不同版本共用一枚标记。 */
internal enum class ModelIconKind(val code: String, vararg val names: String) {
    OPENAI("OA", "gpt", "chatgpt", "openai"),
    CLAUDE("CL", "claude"),
    GEMINI("GI", "gemini", "nano-banana"),
    GEMMA("GM", "gemma"),
    DEEPSEEK("DS", "deepseek"),
    GROK("X", "grok", "xai"),
    QWEN("Q", "qwen", "qwq", "qvq", "通义"),
    KIMI("K", "kimi", "moonshot", "月之暗面"),
    GLM("GL", "glm", "zhipu", "智谱"),
    MINIMAX("MX", "minimax", "abab"),
    DOUBAO("DB", "doubao", "豆包"),
    HUNYUAN("HY", "hunyuan", "混元", "tencent", "腾讯"),
    MISTRAL("MI", "mistral", "mixtral"),
    META("L", "llama", "meta"),
    STEPFUN("SF", "stepfun", "阶跃"),
    INTERNLM("IL", "internlm", "书生"),
    COHERE("CO", "cohere", "command"),
    ANTHROPIC("AN", "anthropic"),
    NVIDIA("NV", "nvidia"),
    BYTEDANCE("BD", "bytedance", "字节", "火山"),
    ALIYUN("AL", "aliyun", "阿里云", "百炼", "dashscope"),
    GOOGLE("G", "google"),
    OPENROUTER("OR", "openrouter"),
    AIHUBMIX("AH", "aihubmix"),
    AI302("3", "302", "302ai"),
    GROQ("GQ", "groq"),
    CEREBRAS("CB", "cerebras"),
    OLLAMA("OL", "ollama")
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

internal fun modelMark(modelName: String): String = matchModelIcon(modelName)?.code
    ?: modelName.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
