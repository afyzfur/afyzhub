package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.ViewModelStore
import com.afyzfur.afyzhub.data.settings.SettingsRepository
import com.afyzfur.afyzhub.domain.model.ApiProfile
import com.afyzfur.afyzhub.domain.model.ApiProfileStore
import com.afyzfur.afyzhub.domain.model.PromptGroup
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Rule
import org.junit.Test

class PromptGroupSwitchTest {
    @get:Rule val compose = createComposeRule()

    @Test fun selectingSameNamedGroupsChangesEditorAndKeepsLastInput() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val owner = ViewModelStore()
        val store = object : DataStore<Preferences> {
            private val mutex = Mutex()
            override val data = MutableStateFlow(emptyPreferences())
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                mutex.withLock { transform(data.value).also { data.value = it } }
        }
        try {
            val repo = SettingsRepository(store, scope)
            val profile = ApiProfile("api", "A", promptGroups = listOf(
                PromptGroup("a", "同名", role = "原文"), PromptGroup("b", "同名", role = "第二组")
            ))
            runBlocking { repo.saveProfiles(ApiProfileStore(listOf(profile), profile.id)) }
            val vm = compose.runOnIdle { ApiProfilesViewModel(repo).also { owner.put("edit", it) } }
            val manage = mutableStateOf(false)
            compose.setContent {
                MaterialTheme {
                    if (manage.value) {
                        PromptAdvancedScreen(profile.id, { manage.value = false }, vm)
                    } else vm.store.collectAsState().value.active?.let { current ->
                        Column { PromptSettingsSection(current, true, vm) { manage.value = true } }
                    }
                }
            }
            fun awaitText(value: String) = compose.waitUntil(5_000) {
                compose.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty()
            }
            fun open(index: Int, role: String) {
                compose.onNodeWithText("同名 · $index").performClick()
                awaitText(role)
                compose.onNode(hasSetTextAction() and hasText(role)).assertExists()
            }
            fun back() = compose.onNodeWithContentDescription("返回").performClick()
            awaitText("管理预设")
            compose.onNodeWithText("管理预设").performClick()
            open(1, "原文")
            compose.onNode(hasSetTextAction() and hasText("原文")).performTextReplacement("保留最后输入")
            back()
            open(2, "第二组")
            compose.onNode(hasSetTextAction() and hasText("第二组")).performTextReplacement("只改第二个预设")
            back()
            open(1, "保留最后输入")
            back()
            open(2, "只改第二个预设")
            back()
            back()
            awaitText("管理预设")
            compose.onNodeWithText("同名 · 1").performClick()
            compose.onNodeWithTag("settings-dropdown-option-1").performClick()
            compose.waitUntil(5_000) { vm.store.value.active?.activePrompt?.id == "b" }
            compose.onNodeWithText("启用当前预设").performClick()
            compose.waitUntil(5_000) { vm.store.value.active?.effectivePromptsEnabled == false }
            compose.onNodeWithText("同名 · 2").performClick()
            compose.onNodeWithTag("settings-dropdown-option-0").performClick()
            compose.waitUntil(5_000) { vm.store.value.active?.activePrompt?.id == "a" }
            org.junit.Assert.assertEquals("保留最后输入", runBlocking { repo.current().systemPrompt })
            val saved = runBlocking { repo.currentProfiles().active?.promptGroups }
            org.junit.Assert.assertEquals(listOf("保留最后输入", "只改第二个预设"), saved?.map { it.role })
            org.junit.Assert.assertEquals(listOf(null, false), saved?.map { it.enabled })
        } finally {
            compose.runOnUiThread { owner.clear() }
            scope.cancel()
        }
    }
}
