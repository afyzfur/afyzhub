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
        assertEquals(ModelIconKind.META, matchModelIcon("llama-3.3-70b"))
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
        assertEquals(ModelIconKind.KIMI, matchModelIcon("moonshot-v1-8k"))
        assertEquals(ModelIconKind.GEMINI, matchModelIcon("nano-banana"))
        listOf("CLAUDE-3-OPUS", "Claude_3_Opus", "claude.3.opus", "  claude  ")
            .forEach { assertEquals(ModelIconKind.CLAUDE, matchModelIcon(it)) }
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
