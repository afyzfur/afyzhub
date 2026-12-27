package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.ui.components.ModelIconKind
import com.afyzfur.afyzhub.ui.components.matchModelIcon
import com.afyzfur.afyzhub.ui.components.modelMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelIconTest {
    @Test fun relayPrefixesDoNotOverrideTheModel() {
        assertEquals("CL", modelMark("[限时福利]claude-opus-5-thinking"))
        assertEquals("GI", modelMark("openrouter/google/gemini-2.0-flash"))
        assertEquals("DS", modelMark("ollama/deepseek-chat"))
    }

    @Test fun commonNamesAndVersions() {
        assertEquals("OA", modelMark("gpt-4o-mini"))
        assertEquals("CL", modelMark("claude-3-5-sonnet-20241022"))
        assertEquals("GM", modelMark("gemma-2-27b"))
        assertEquals("GI", modelMark("gemini-1.5-pro"))
        assertEquals("Q", modelMark("Qwen3.5-32B"))
        assertEquals("OL", modelMark("ollama"))
        assertEquals("L", modelMark("llama-3.3-70b"))
    }

    @Test fun shortNamesUseTokenBoundaries() {
        assertEquals("OA", modelMark("o3-mini"))
        assertNull(matchModelIcon("turbo3x-plus"))
        assertNull(matchModelIcon("metaso"))
    }

    @Test fun aliasesShareMarks() {
        assertEquals("Q", modelMark("qwq-32b"))
        assertEquals("GL", modelMark("智谱清言"))
        assertEquals("MI", modelMark("mixtral-8x7b"))
        assertEquals("K", modelMark("moonshot-v1-8k"))
        assertEquals("GI", modelMark("nano-banana"))
        listOf("CLAUDE-3-OPUS", "Claude_3_Opus", "claude.3.opus", "  claude  ")
            .forEach { assertEquals("CL", modelMark(it)) }
    }

    @Test fun unknownModelsKeepAVisibleInitial() {
        assertNull(matchModelIcon("some-unknown-model-v2"))
        assertEquals("S", modelMark("[]some-unknown-model-v2"))
        assertEquals("模", modelMark("[模型]"))
        assertEquals("?", modelMark(""))
        assertEquals("?", modelMark("[]---"))
    }

    @Test fun everyFamilyHasADistinctCompactMarkAndReachableAliases() {
        val kinds = ModelIconKind.entries
        assertEquals(kinds.size, kinds.map { it.code }.distinct().size)
        for (kind in kinds) {
            assertTrue(kind.code.matches(Regex("[A-Z0-9]{1,2}")))
            for (name in kind.names) assertEquals(name, kind, matchModelIcon(name))
        }
    }
}
