package com.afyzfur.afyzhub

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.lifecycle.ViewModelStore
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.*
import com.afyzfur.afyzhub.ui.settings.ApiProfilesViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PromptEditingTest {
    private class Store : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        var writes = 0
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it; writes++ }
    }
    @Test fun fastTypingCoalescesFieldsFlushesOnSwitchAndNeverRestoresDeletedGroups() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = ViewModelStore()
        try {
            val raw = Store()
            val repo = SettingsRepository(raw, backgroundScope)
            val first = PromptGroup("g", "G", role = "old")
            val second = PromptGroup("h", "H")
            repo.saveProfiles(ApiProfileStore(listOf(ApiProfile("a", "A", promptGroups = listOf(first, second)), ApiProfile("b", "B")), "a"))
            val vm = ApiProfilesViewModel(repo, promptDispatcher = dispatcher)
            owner.put("vm", vm); runCurrent()
            val baseline = raw.writes
            repeat(30) { vm.editPromptText("a", "g", "role", "输入$it") }
            vm.editPromptText("a", "g", "chat", "自然聊天")
            vm.editPromptText("b", "default", "opening", "你好")
            runCurrent()
            assertEquals(baseline, raw.writes)
            assertEquals("输入29", vm.promptSnapshot("a", first).role)
            advanceTimeBy(351); runCurrent()
            assertEquals(baseline + 1, raw.writes)
            val profiles = repo.currentProfiles()
            assertEquals("输入29", profiles.profiles[0].availablePrompts[0].role)
            assertEquals("自然聊天", profiles.profiles[0].availablePrompts[0].chat)
            assertEquals("你好", profiles.profiles[1].activePrompt.opening)
            vm.editPromptText("a", "g", "role", "未停顿就切换")
            vm.changePrompts("a") { it.copy(activePromptId = "h") }
            runCurrent()
            assertEquals("未停顿就切换", repo.currentProfiles().profiles[0].availablePrompts[0].role)
            assertEquals("h", repo.currentProfiles().profiles[0].activePromptId)
            repo.updateProfiles { it.copy(profiles = it.profiles.map { p -> if (p.id == "a") p.copy(promptGroups = listOf(second)) else p }) }
            vm.editPromptText("a", "g", "role", "late")
            vm.flushPromptTextNow()
            assertEquals(listOf(second), repo.currentProfiles().profiles[0].promptGroups)
            vm.editPromptText("a", "h", "opening", "离开页面")
            vm.flushPromptText(); runCurrent()
            assertEquals("离开页面", repo.currentProfiles().profiles[0].activePrompt.opening)
        } finally { owner.clear(); Dispatchers.resetMain() }
    }
    @Test fun metadataStylePersistsAndLegacyOrUnknownDefaultsRemainSeparate() = runTest {
        val raw = Store(); val repo = SettingsRepository(raw, backgroundScope)
        assertEquals(MetadataStyle.SEPARATE, repo.uiPreferencesFlow.first().messageDisplay.metadataStyle)
        repo.setMessageDisplay(MessageDisplayOptions(metadataStyle = MetadataStyle.COMBINED, showLatency = true))
        val restored = SettingsRepository(raw, backgroundScope).uiPreferencesFlow.first().messageDisplay
        assertEquals(MetadataStyle.COMBINED, restored.metadataStyle)
        assertTrue(restored.showLatency)
        raw.data.value = preferencesOf(stringPreferencesKey("metadata_style") to "future")
        assertEquals(MetadataStyle.SEPARATE, repo.uiPreferencesFlow.first().messageDisplay.metadataStyle)
    }
}