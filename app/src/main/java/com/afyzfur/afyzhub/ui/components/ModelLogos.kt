// SPDX-FileCopyrightText: 2026 afyzfur
// SPDX-License-Identifier: AGPL-3.0-only

package com.afyzfur.afyzhub.ui.components

import androidx.annotation.DrawableRes
import com.afyzhub.chat.R

// 应用主题可以独立于系统夜间模式。没有独立深色版本的品牌图标复用浅色资源。
@DrawableRes
internal fun ModelIconKind.logoResource(dark: Boolean): Int = when (this) {
    ModelIconKind.OPENAI -> if (dark) R.drawable.model_openai_dark else R.drawable.model_openai
    ModelIconKind.CLAUDE -> R.drawable.model_claude
    ModelIconKind.GEMINI -> R.drawable.model_gemini
    ModelIconKind.GEMMA -> R.drawable.model_gemma
    ModelIconKind.DEEPSEEK -> R.drawable.model_deepseek
    ModelIconKind.GROK -> if (dark) R.drawable.model_grok_dark else R.drawable.model_grok
    ModelIconKind.QWEN -> R.drawable.model_qwen
    ModelIconKind.KIMI -> if (dark) R.drawable.model_kimi_dark else R.drawable.model_kimi
    ModelIconKind.GLM -> R.drawable.model_glm
    ModelIconKind.MINIMAX -> R.drawable.model_minimax
    ModelIconKind.DOUBAO -> R.drawable.model_doubao
    ModelIconKind.HUNYUAN -> R.drawable.model_hunyuan
    ModelIconKind.MISTRAL -> R.drawable.model_mistral
    ModelIconKind.META -> R.drawable.model_meta
    ModelIconKind.STEPFUN -> R.drawable.model_stepfun
    ModelIconKind.INTERNLM -> R.drawable.model_internlm
    ModelIconKind.COHERE -> R.drawable.model_cohere
    ModelIconKind.ANTHROPIC -> if (dark) R.drawable.model_anthropic_dark else R.drawable.model_anthropic
    ModelIconKind.NVIDIA -> R.drawable.model_nvidia
    ModelIconKind.BYTEDANCE -> R.drawable.model_bytedance
    ModelIconKind.ALIYUN -> R.drawable.model_aliyun
    ModelIconKind.GOOGLE -> R.drawable.model_google
    ModelIconKind.OPENROUTER -> if (dark) R.drawable.model_openrouter_dark else R.drawable.model_openrouter
    ModelIconKind.AIHUBMIX -> R.drawable.model_aihubmix
    ModelIconKind.AI302 -> if (dark) R.drawable.model_302_dark else R.drawable.model_302
    ModelIconKind.GROQ -> if (dark) R.drawable.model_groq_dark else R.drawable.model_groq
    ModelIconKind.CEREBRAS -> if (dark) R.drawable.model_cerebras_dark else R.drawable.model_cerebras
    ModelIconKind.OLLAMA -> if (dark) R.drawable.model_ollama_dark else R.drawable.model_ollama
}
