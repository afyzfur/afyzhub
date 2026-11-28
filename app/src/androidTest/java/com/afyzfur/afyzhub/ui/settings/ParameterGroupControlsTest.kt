package com.afyzfur.afyzhub.ui.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.afyzfur.afyzhub.data.settings.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Rule
import org.junit.Test

class ParameterGroupControlsTest {
    @get:Rule val compose = createComposeRule()
    private class Store : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        private val mutex = Mutex()
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = mutex.withLock {
            transform(data.value).also { data.value = it }
        }
    }
    @Test fun createsRenamesAndDeletesIndependentGroup() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val repository = SettingsRepository(Store(), scope)
        val owner = androidx.lifecycle.ViewModelStore()
        lateinit var vm: ModelParametersViewModel
        compose.runOnUiThread { vm = ModelParametersViewModel(repository); owner.put("parameters", vm) }
        try {
            compose.setContent {
                val store by vm.groups.collectAsState()
                val selected by vm.selectedGroup.collectAsState()
                MaterialTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        ParameterGroupControls(store, selected, "legacy:openai", "OpenAI", vm)
                    }
                }
            }
            compose.waitUntil(10_000) { vm.groups.value.groups.isNotEmpty() }
            compose.onNodeWithText("新建分组").performScrollTo().performClick()
            compose.onNodeWithTag("parameter-group-name").performTextInput("日常")
            compose.onNodeWithText("确定").performClick()
            compose.waitUntil(10_000) { vm.groups.value.groups.any { it.name == "日常" } && vm.groups.value.groups.firstOrNull { it.id == vm.selectedGroup.value }?.name == "日常" }
            compose.onNodeWithText("重命名分组").performScrollTo().performClick()
            compose.onNodeWithTag("parameter-group-name").performTextReplacement("工作")
            compose.onNodeWithText("确定").performClick()
            compose.waitUntil(10_000) { vm.groups.value.groups.any { it.name == "工作" } }
            compose.onNodeWithText("删除分组").performScrollTo().performClick()
            compose.onNodeWithText("确定").performClick()
            compose.waitUntil(10_000) { vm.groups.value.groups.none { it.name == "工作" } }
        } finally { compose.runOnUiThread { owner.clear() }; scope.cancel() }
    }
}
