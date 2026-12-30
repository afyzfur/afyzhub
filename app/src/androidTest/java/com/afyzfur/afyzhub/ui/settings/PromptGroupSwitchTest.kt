package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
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
            compose.setContent {
                MaterialTheme {
                    vm.store.collectAsState().value.active?.let { current ->
                        Column {
                            PromptGroupSelector(current, true, "当前预设", Icons.Default.Info, vm)
                            PromptTextFieldItem(current.id, current.activePrompt.id, "role", "角色", current.activePrompt.role, vm)
                        }
                    }
                }
            }
            fun awaitEditor(value: String) = compose.waitUntil(5_000) {
                compose.onAllNodes(hasSetTextAction() and hasText(value)).fetchSemanticsNodes().isNotEmpty()
            }
            awaitEditor("原文")
            compose.onNode(hasSetTextAction()).performTextReplacement("保留最后输入")
            compose.onNodeWithText("同名 · 1").performClick()
            compose.onNodeWithTag("settings-dropdown-option-1").performClick()
            awaitEditor("第二组")
            compose.onNode(hasSetTextAction()).performTextReplacement("只改第二个预设")
            compose.onNodeWithText("同名 · 2").performClick()
            compose.onNodeWithTag("settings-dropdown-option-0").performClick()
            awaitEditor("保留最后输入")
            compose.onNodeWithText("同名 · 1").performClick()
            compose.onNodeWithTag("settings-dropdown-option-1").performClick()
            awaitEditor("只改第二个预设")
            val saved = runBlocking { repo.currentProfiles().active?.promptGroups }
            org.junit.Assert.assertEquals(listOf("保留最后输入", "只改第二个预设"), saved?.map { it.role })
        } finally {
            compose.runOnUiThread { owner.clear() }
            scope.cancel()
        }
    }
}
