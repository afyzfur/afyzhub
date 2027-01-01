package com.afyzfur.afyzhub

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.lifecycle.ViewModelStore
import com.afyzfur.afyzhub.data.remote.provider.ChatTurn
import com.afyzfur.afyzhub.data.repository.applyChatPrompt
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.util.Constants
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
    @Test fun streamPreferenceMigratesAndFollowsProfileIdNotGroup() = runTest {
        val raw = Store()
        raw.data.value = preferencesOf(
            booleanPreferencesKey(Constants.KEY_STREAM_ENABLED) to false,
            stringPreferencesKey(Constants.KEY_API_PROFILES) to """{"activeId":"a","profiles":[{"id":"a","name":"A","group":"same"},{"id":"b","name":"B","group":"same"}]}"""
        )
        val repo = SettingsRepository(raw, backgroundScope)
        assertFalse(repo.current().streamEnabled)
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = ViewModelStore()
        try {
            val vm = ApiProfilesViewModel(repo, promptDispatcher = dispatcher)
            owner.put("profiles", vm)
            runCurrent()
            assertEquals(listOf(false, false), repo.currentProfiles().profiles.map { it.streamEnabled })
            raw.edit { it[booleanPreferencesKey(Constants.KEY_STREAM_ENABLED)] = true }
            assertFalse(repo.current().streamEnabled)
            vm.updateProfileLatest("a") { it.copy(streamEnabled = true) }
            runCurrent()
            assertTrue(repo.current().streamEnabled)
            vm.selectProfile("b")
            vm.duplicateProfile("b")
            vm.addProfile()
            runCurrent()
            val reopened = SettingsRepository(raw, backgroundScope)
            assertEquals(listOf(true, false, false, true), reopened.currentProfiles().profiles.map { it.streamEnabled })
            vm.selectProfile("b")
            vm.updateProfileLatest("b") { it.copy(name = "renamed", group = "moved", model = "other") }
            runCurrent()
            assertFalse(reopened.current().streamEnabled)
            vm.updateProfileLatest("b") { it.copy(streamEnabled = true) }
            runCurrent()
            assertTrue(reopened.current().streamEnabled)
            assertEquals(false, reopened.currentProfiles().profiles[2].streamEnabled)
        } finally {
            owner.clear()
            Dispatchers.resetMain()
        }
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
            vm.selectPromptGroup("a", "h")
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
    @Test fun switchThenLeaveAndSendUsesSelectedGroupEvenDuringModelUpdates() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = ViewModelStore()
        try {
            val repo = SettingsRepository(Store(), backgroundScope)
            val first = PromptGroup("g", "同名", role = "旧角色", injectionMode = PromptInjectionMode.FIRST_REPLY)
            val second = PromptGroup("h", "同名", role = "新角色", opening = "欢迎", chat = "简短",
                injectionMode = PromptInjectionMode.CURRENT_MESSAGE, naturalStyle = false)
            val profile = ApiProfile("a", "A", promptGroups = listOf(first, second), activePromptId = "g")
            repo.saveProfiles(ApiProfileStore(listOf(profile), "a"))
            val editor = ApiProfilesViewModel(repo, promptDispatcher = dispatcher)
            val models = ApiProfilesViewModel(repo, promptDispatcher = dispatcher)
            owner.put("editor", editor); owner.put("models", models); runCurrent()
            val turns = listOf(ChatTurn("user", "问题"))
            editor.editPromptText("a", "g", "role", "最后输入")
            editor.selectPromptGroup("a", "h")
            // 不等 UI 刷新，也不推进虚拟时钟就读取下一次发送的配置。
            val settings = repo.current()
            assertEquals("欢迎", settings.openingPrompt)
            assertEquals("新角色\n\n简短", settings.systemPrompt)
            val request = applyChatPrompt(turns, 0, false, settings)
            assertNull(request.system)
            assertEquals("对话参考：\n新角色\n\n简短\n\n用户消息：\n问题", request.turns.single().content)
            assertEquals("问题", turns.single().content)

            models.updateProfileLatest("a") { it.copy(cachedModels = listOf("new")) }
            editor.editPromptText("a", "h", "chat", "新规则")
            editor.selectPromptGroup("a", "g")
            models.selectModelAndProfile("a", "new")
            runCurrent()
            val saved = requireNotNull(repo.currentProfiles().active)
            assertEquals("new", saved.model)
            assertEquals(listOf("new"), saved.cachedModels)
            assertEquals("新规则", saved.promptGroups[1].chat)
            val switched = repo.current()
            assertNull(applyChatPrompt(turns, 0, false, switched).system)
            assertTrue(requireNotNull(applyChatPrompt(turns, 0, true, switched).system).startsWith("最后输入"))

            editor.changePrompts("a") { it.copy(promptsEnabled = false) }
            editor.selectPromptGroup("a", "h")
            editor.editPromptText("a", "h", "opening", "离页前修改")
            editor.flushPromptText()
            owner.clear()
            val disabled = repo.current()
            assertEquals("", disabled.openingPrompt)
            assertEquals("", disabled.systemPrompt)
            assertEquals(second.copy(chat = "新规则", opening = "离页前修改"), repo.currentProfiles().active?.activePrompt)
        } finally { owner.clear(); Dispatchers.resetMain() }
    }

    @Test fun movingAndRemovingPresetsPreservesSelectionAndLastDeletionCreatesBlankPreset() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = ViewModelStore()
        try {
            val repo = SettingsRepository(Store(), backgroundScope)
            val a = PromptGroup("a", "A", role = "A")
            val b = PromptGroup("b", "B", role = "B", enabled = false)
            repo.saveProfiles(ApiProfileStore(listOf(ApiProfile("api", "API", promptGroups = listOf(a, b)))))
            val vm = ApiProfilesViewModel(repo, promptDispatcher = dispatcher)
            owner.put("editor", vm); runCurrent()
            vm.movePreset("api", "b", -1)
            assertEquals(listOf(b, a), repo.currentProfiles().active?.promptGroups)
            assertEquals("A", repo.current().systemPrompt)
            vm.applyPreset("api", "b")
            assertEquals("B", repo.current().systemPrompt)
            vm.movePreset("api", "b", 1)
            vm.deletePreset("api", "a", "默认预设")
            assertEquals("B", repo.current().systemPrompt)
            vm.deletePreset("api", "b", "默认预设")
            assertEquals("默认预设", repo.currentProfiles().active?.promptGroups?.single()?.name)
            assertEquals("", repo.current().systemPrompt)
        } finally { owner.clear(); Dispatchers.resetMain() }
    }

    @Test fun inactivePresetEditsAndSwitchesDoNotChangeSelectedRequest() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = ViewModelStore()
        try {
            val raw = Store()
            val repo = SettingsRepository(raw, backgroundScope)
            val a = PromptGroup("a", "工作", role = "校对", opening = "开始")
            val b = PromptGroup("b", "闲聊", role = "聊天", opening = "你好")
            val api = ApiProfile("api", "A", promptGroups = listOf(a, b), activePromptId = "a", promptsEnabled = false)
            repo.saveProfiles(ApiProfileStore(listOf(api), api.id))
            val vm = ApiProfilesViewModel(repo, promptDispatcher = dispatcher)
            owner.put("editor", vm); runCurrent()
            vm.changePrompts(api.id) { it.editPrompt(a.id) { preset -> preset.copy(enabled = true) } }
            vm.editPromptText(api.id, b.id, "role", "旅行助手")
            vm.flushPromptText()
            assertEquals("校对", repo.current().systemPrompt)
            assertEquals("开始", repo.current().openingPrompt)
            vm.selectPromptGroup(api.id, b.id)
            assertEquals("", repo.current().systemPrompt)
            assertEquals("", repo.current().openingPrompt)
            vm.changePrompts(api.id) { it.editPrompt(b.id) { preset -> preset.copy(enabled = true) } }
            assertEquals("旅行助手", repo.current().systemPrompt)
            vm.changePrompts(api.id) { it.editPrompt(b.id) { preset -> preset.copy(enabled = false) } }
            vm.selectPromptGroup(api.id, a.id)
            assertEquals("校对", repo.current().systemPrompt)
            val saved = SettingsRepository(raw, backgroundScope).currentProfiles().active
            assertEquals(listOf(a.copy(enabled = true), b.copy(role = "旅行助手", enabled = false)), saved?.promptGroups)
        } finally { owner.clear(); Dispatchers.resetMain() }
    }

    @Test fun presetsWithSharedIdsRemainIndependentAcrossSaveSwitchAndReload() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val owner = ViewModelStore()
        try {
            val raw = Store()
            val repo = SettingsRepository(raw, backgroundScope)
            val first = PromptGroup("default", "同名", role = "原角色", opening = "你好", chat = "原规则")
            val other = PromptGroup("preset-1", "其他", role = "保留")
            val profile = ApiProfile("a", "A", promptGroups = listOf(first, first, other), activePromptId = first.id)
            repo.saveProfiles(ApiProfileStore(listOf(profile), "a"))
            val vm = ApiProfilesViewModel(repo, promptDispatcher = dispatcher)
            owner.put("editor", vm); runCurrent()
            val presets = requireNotNull(repo.currentProfiles().active).availablePrompts
            assertEquals(3, presets.map { it.id }.distinct().size)
            val second = presets[1]
            vm.selectPromptGroup("a", second.id)
            assertEquals(second, repo.currentProfiles().active?.activePrompt)
            vm.editPromptText("a", second.id, "name", "第二个")
            vm.editPromptText("a", second.id, "role", "独立角色")
            vm.editPromptText("a", second.id, "opening", "独立开场")
            vm.editPromptText("a", second.id, "chat", "独立规则")
            vm.changePrompts("a") { p -> p.editPrompt(second.id) {
                it.copy(injectionMode = PromptInjectionMode.CURRENT_MESSAGE, naturalStyle = false)
            } }
            vm.selectPromptGroup("a", first.id)
            assertEquals("原角色\n\n原规则", repo.current().systemPrompt)
            val expected = second.copy(name = "第二个", role = "独立角色", opening = "独立开场", chat = "独立规则",
                injectionMode = PromptInjectionMode.CURRENT_MESSAGE, naturalStyle = false)
            val reloaded = SettingsRepository(raw, backgroundScope).currentProfiles()
            assertEquals(listOf(first, expected, other), reloaded.active?.promptGroups)
        } finally { owner.clear(); Dispatchers.resetMain() }
    }

    @Test fun firstProfileMigrationPreservesLegacyPromptWithoutOverwritingLaterEdits() = runTest {
        val raw = Store()
        raw.data.value = preferencesOf(
            stringPreferencesKey("${Constants.KEY_PREFIX_MODEL}_${AiProvider.DEFAULT.id}") to "legacy-model",
            stringPreferencesKey(Constants.KEY_SYSTEM_PROMPT) to "旧设定"
        )
        val repo = SettingsRepository(raw, backgroundScope)
        repo.migrateProfilesIfNeeded()
        assertEquals("旧设定", repo.currentProfiles().active?.activePrompt?.role)
        repo.updateProfiles { store -> store.copy(profiles = store.profiles.map { profile ->
            profile.editActivePrompt { it.copy(role = "新设定") }
        }) }
        repo.migrateProfilesIfNeeded()
        assertEquals("新设定", repo.current().systemPrompt)
    }

    @Test fun legacyHiddenModelAndSpeedDoNotHideNewReplyHeaderAndStats() = runTest {
        val raw = Store()
        raw.data.value = preferencesOf(
            booleanPreferencesKey(Constants.KEY_SHOW_MODEL_NAME) to false,
            booleanPreferencesKey(Constants.KEY_SHOW_SPEED) to false,
            booleanPreferencesKey(Constants.KEY_SHOW_LATENCY) to false,
            booleanPreferencesKey(Constants.KEY_SHOW_TIMESTAMP) to false
        )
        val repo = SettingsRepository(raw, backgroundScope)
        val options = repo.uiPreferencesFlow.first().messageDisplay
        assertTrue(options.showModelName && options.showTokenUsage && options.showSpeed && options.showLatency)
        assertFalse(options.showTimestamp)
        repo.setMessageDisplay(options.copy(showLatency = false, showSpeed = false))
        val saved = SettingsRepository(raw, backgroundScope).uiPreferencesFlow.first().messageDisplay
        assertFalse(saved.showSpeed || saved.showLatency)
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