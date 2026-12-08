package com.afyzfur.afyzhub

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.afyzfur.afyzhub.util.Constants
import com.afyzfur.afyzhub.data.settings.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class UiSettingsStoreTest {
    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
            val next = transform(data.value)
            data.value = next
            return next
        }
    }

    @Test fun facadeKeepsStoredIdsAndAtomicImageVersion() = runTest {
        val raw = MemoryStore()
        val repository = SettingsRepository(raw, backgroundScope)
        repository.setColorMode(ColorMode.DARK)
        repository.setChatAnimation(ChatAnimation.SLIDE)
        repository.setBackgroundDim(4f)
        repository.setQuickPrompts(listOf("  one  ", "", "two"))
        repository.setUserAvatarPath("/images/avatar.webp")
        repository.setBackgroundPath("/images/background.webp")
        val prefs = repository.uiPreferencesFlow.first()
        assertEquals(ColorMode.DARK, prefs.colorMode)
        assertEquals(ChatAnimation.SLIDE, prefs.chatAppearance.animation)
        assertEquals(1f, prefs.chatAppearance.backgroundDim)
        assertEquals(listOf("one", "two"), prefs.quickPrompts)
        assertEquals(2L, prefs.chatAppearance.imageVersion)
        assertEquals("slide", raw.data.value[stringPreferencesKey("chat_animation")])
        repository.setQuickPrompts(emptyList())
        assertTrue(repository.uiPreferencesFlow.first().quickPrompts.isEmpty())

        raw.data.value = androidx.datastore.preferences.core.preferencesOf(
            stringPreferencesKey(Constants.KEY_QUICK_PROMPTS) to listOf(
                "帮我总结一段文字", "解释一个概念", "润色这段话", "写一段代码",
                "翻译成英文", "列个提纲", "找出这段代码的问题", "换种说法",
                "帮我起个名字", "拆解一个问题", "写条提交信息", "对比两个方案"
            ).joinToString("\n")
        )
        assertEquals(DefaultQuickPrompts, repository.uiPreferencesFlow.first().quickPrompts)
    }
    @Test fun glassSwitchPersistsAndNeverChangesWallpaperOrTransparencyPreferences() = runTest {
        val raw = MemoryStore()
        val store = UiSettingsStore(raw, backgroundScope)
        store.setBackgroundMode(ChatBackgroundMode.IMAGE)
        store.setBackgroundPath("/wallpaper.webp")
        store.setBackgroundEffect(ChatBackgroundEffect.BOTH)
        store.setInputBarSeeThrough(0.63f)
        store.setCondensedGlass(false)
        val restored = UiSettingsStore(raw, backgroundScope).uiPreferencesFlow.first().chatAppearance
        assertFalse(restored.condensedGlass)
        assertEquals("/wallpaper.webp", restored.backgroundPath)
        assertEquals(ChatBackgroundEffect.BOTH, restored.backgroundEffect)
        assertEquals(0.63f, restored.inputBarSeeThrough)
        store.setCondensedGlass(true)
        assertTrue(store.uiPreferencesFlow.first().chatAppearance.condensedGlass)
    }

    @Test fun panelTransparenciesPersistIndependentlyAndClampWithoutChangingInput() = runTest {
        val raw = MemoryStore()
        val store = UiSettingsStore(raw, backgroundScope)
        store.setInputBarSeeThrough(0.6f)
        store.setModelPanelSeeThrough(0.8f)
        store.setThinkingPanelSeeThrough(0.2f)
        val restored = UiSettingsStore(raw, backgroundScope).uiPreferencesFlow.first().chatAppearance
        assertEquals(0.8f, restored.modelPanelSeeThrough)
        assertEquals(0.2f, restored.thinkingPanelSeeThrough)
        assertEquals(0.6f, restored.inputBarSeeThrough)
        store.setModelPanelSeeThrough(2f)
        store.setThinkingPanelSeeThrough(-1f)
        val clamped = store.uiPreferencesFlow.first().chatAppearance
        assertEquals(1f, clamped.modelPanelSeeThrough)
        assertEquals(0f, clamped.thinkingPanelSeeThrough)
    }
}
