package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.ui.components.ModelIconKind
import com.afyzfur.afyzhub.ui.components.matchModelIcon
import com.afyzfur.afyzhub.ui.components.modelInitial
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelIconTest {
    @Test fun relayPrefixesDoNotOverrideTheModel() {
        assertEquals(ModelIconKind.CLAUDE, matchModelIcon("[限时福利]claude-opus-5-thinking"))
        assertEquals(ModelIconKind.GEMINI, matchModelIcon("openrouter/google/gemini-2.0-flash"))
        assertEquals(ModelIconKind.DEEPSEEK, matchModelIcon("ollama/deepseek-chat"))
    }

    @Test fun commonNamesAndVersions() {
        assertEquals(ModelIconKind.OPENAI, matchModelIcon("gpt-4o-mini"))
        assertEquals(ModelIconKind.CLAUDE, matchModelIcon("claude-3-5-sonnet-20241022"))
        assertEquals(ModelIconKind.GEMMA, matchModelIcon("gemma-2-27b"))
        assertEquals(ModelIconKind.GEMINI, matchModelIcon("gemini-1.5-pro"))
        assertEquals(ModelIconKind.QWEN, matchModelIcon("Qwen3.5-32B"))
        assertEquals(ModelIconKind.OLLAMA, matchModelIcon("ollama"))
        assertEquals(ModelIconKind.META, matchModelIcon("Meta"))
        assertNull(matchModelIcon("llama-3.3-70b"))
    }

    @Test fun shortNamesUseTokenBoundaries() {
        assertEquals(ModelIconKind.OPENAI, matchModelIcon("o3-mini"))
        assertNull(matchModelIcon("turbo3x-plus"))
        assertNull(matchModelIcon("metaso"))
    }

    @Test fun aliasesShareMarks() {
        assertEquals(ModelIconKind.QWEN, matchModelIcon("qwq-32b"))
        assertEquals(ModelIconKind.GLM, matchModelIcon("智谱清言"))
        assertEquals(ModelIconKind.GLM, matchModelIcon("ChatGLM3-6B"))
        assertEquals(ModelIconKind.MISTRAL, matchModelIcon("mixtral-8x7b"))
        assertEquals(ModelIconKind.KIMI, matchModelIcon("moonshot/kimi-k2"))
        assertEquals(ModelIconKind.NANO_BANANA, matchModelIcon("nano-banana"))
        listOf("CLAUDE-3-OPUS", "Claude_3_Opus", "claude.3.opus", "  claude  ")
            .forEach { assertEquals(ModelIconKind.CLAUDE, matchModelIcon(it)) }
    }

    @Test fun imageAndVideoModelsOverrideRelayOrVendorPrefixes() {
        val examples = mapOf(
            "openrouter/black-forest-labs/FLUX.1-schnell" to ModelIconKind.FLUX,
            "OpenAI/DALL·E 3" to ModelIconKind.DALLE,
            "MiniMax-Hailuo-02" to ModelIconKind.HAILUO,
            "fal-ai/kling-video/v2.1/pro" to ModelIconKind.KLING,
            "tencent/hunyuan-turbo" to ModelIconKind.HUNYUAN,
            "百度文心一言" to ModelIconKind.WENXIN,
            "siliconflow/01-ai/Yi-1.5-34B" to ModelIconKind.YI
        )
        for ((name, kind) in examples) assertEquals(name, kind, matchModelIcon(name))
        for (name in listOf("wandb", "influx", "z-imagery", "yikes", "falcon-7b")) {
            assertNull(name, matchModelIcon(name))
        }
    }

    @Test fun modelsWithoutTheirOwnLogoUseTheModelInitialNotTheProvider() {
        val examples = mapOf(
            "z-image-turbo" to "Z", "Tongyi-MAI/Z-Image-Turbo" to "Z",
            "[限时福利]Alibaba/Z_Image" to "Z", "google/imagen-4.0-ultra" to "I",
            "google/veo3-fast" to "V", "doubao-seedream-4-0" to "S",
            "volcengine/seedance-1-0-pro" to "S", "Wan-AI/Wan2.2-T2V" to "W",
            "通义万相" to "通", "PixArt-Sigma" to "P", "Stable Diffusion XL" to "S",
            "perplexity/sonar-pro" to "S", "moonshot-v1-8k" to "M",
            "meta-llama/Llama-3.3-70B" to "L", "openrouter/google/custom-v1" to "C",
            "【测试】unlisted" to "U", "HunyuanImage3.0" to "H"
        )
        for ((name, initial) in examples) {
            assertNull(name, matchModelIcon(name))
            assertEquals(name, initial, modelInitial(name))
        }
    }

    @Test fun unknownModelsKeepAVisibleInitial() {
        for ((name, initial) in listOf("[]some-unknown-model-v2" to "S", "[模型]" to "模", "" to "?", "[]---" to "?")) {
            assertNull(matchModelIcon(name))
            assertEquals(initial, modelInitial(name))
        }
    }

    @Test fun everyFamilyHasReachableAliases() {
        for (kind in ModelIconKind.entries) {
            for (name in kind.names) assertEquals(name, kind, matchModelIcon(name))
        }
    }
}
