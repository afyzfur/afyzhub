package com.afyzfur.afyzhub.data.repository

import com.afyzfur.afyzhub.data.remote.provider.ChatTurn
import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.domain.model.ApiProfile
import com.afyzfur.afyzhub.domain.model.PromptGroup
import com.afyzfur.afyzhub.domain.model.PromptInjectionMode
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatPromptTest {
    private val turns = listOf(ChatTurn("user", "Earlier"), ChatTurn("assistant", "Reply"), ChatTurn("user", "Question"))
    private val settings = AppSettings(systemPrompt = "Use a warm tone.")

    @Test fun systemModeKeepsMessagesAndAddsOptionalGuidance() {
        val prompt = applyChatPrompt(turns, 2, false, settings)
        assertEquals(turns, prompt.turns)
        assertTrue(requireNotNull(prompt.system).contains("先回应用户此刻的问题"))
        assertEquals(settings.systemPrompt, applyChatPrompt(turns, 2, false, settings.copy(naturalPromptStyle = false)).system)
    }

    @Test fun messageModeOnlyDecoratesCurrentUserTurn() {
        val config = settings.copy(promptInjectionMode = PromptInjectionMode.CURRENT_MESSAGE)
        val prompt = applyChatPrompt(turns, 2, false, config)
        assertNull(prompt.system)
        assertEquals(turns.take(2), prompt.turns.take(2))
        assertTrue(prompt.turns.last().content.endsWith("用户消息：\nQuestion"))
        assertEquals("Question", turns.last().content)
        assertEquals(turns, applyChatPrompt(turns, 1, false, config).turns)
    }

    @Test fun firstReplyAndBlankPromptDoNotAddUnwantedInstructions() {
        val config = settings.copy(promptInjectionMode = PromptInjectionMode.FIRST_REPLY)
        assertNull(applyChatPrompt(turns, 2, false, config).system)
        assertTrue(requireNotNull(applyChatPrompt(turns, 2, true, config).system).startsWith(settings.systemPrompt))
        for (mode in PromptInjectionMode.entries) {
            assertEquals(ChatPrompt(null, turns), applyChatPrompt(turns, 2, true, config.copy(promptInjectionMode = mode, systemPrompt = "  ")))
        }
    }

    @Test fun oldGroupsRetainDefaultAndNewOptionsRoundTripIndependently() {
        val old = Json.decodeFromString<PromptGroup>("""{"id":"old","name":"Old","role":"Keep this"}""")
        assertEquals(PromptInjectionMode.SYSTEM, old.injectionMode)
        val new = old.copy(id = "new", injectionMode = PromptInjectionMode.CURRENT_MESSAGE, naturalStyle = false)
        val profile = ApiProfile("p", "Profile", promptGroups = listOf(old, new), activePromptId = "new")
        val restored = Json.decodeFromString<ApiProfile>(Json.encodeToString(ApiProfile.serializer(), profile))
        assertEquals(PromptInjectionMode.CURRENT_MESSAGE, restored.effectivePromptInjectionMode)
        assertFalse(restored.effectiveNaturalStyle)
        assertEquals(PromptInjectionMode.SYSTEM, restored.copy(activePromptId = "old").effectivePromptInjectionMode)
        assertTrue(restored.copy(promptsEnabled = false).effectiveSystemPrompt.isEmpty())
    }
}
