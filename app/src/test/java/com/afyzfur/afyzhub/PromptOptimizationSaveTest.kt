package com.afyzfur.afyzhub

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.lifecycle.ViewModelStore
import com.afyzfur.afyzhub.data.settings.SettingsRepository
import com.afyzfur.afyzhub.domain.model.*
import com.afyzfur.afyzhub.ui.settings.ApiProfilesViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PromptOptimizationSaveTest {
    private class Store : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        private val lock = Mutex()
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            lock.withLock { transform(data.value).also { data.value = it } }
    }
    @Test fun applyAndUndoAreIsolatedAndRejectConflictsOrDeletedGroups() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val owner = ViewModelStore()
        try {
            val repo = SettingsRepository(Store(), backgroundScope)
            val source = PromptGroup("g", "original", role = "original role")
            val other = PromptGroup("other", "other", role = "other role")
            val a = ApiProfile("a", "A", promptGroups = listOf(source, other), activePromptId = "other")
            // 已保存的另一条配置显式关闭流式；应用/撤销都不得改它的字段。
            val b = ApiProfile("b", "B", promptGroups = listOf(source), streamEnabled = false)
            repo.saveProfiles(ApiProfileStore(listOf(a, b), "b"))
            val vm = ApiProfilesViewModel(repo)
            owner.put("vm", vm)
            runCurrent()
            val optimized = source.copy(role = "optimized")
            repo.updateProfiles { it.copy(profiles = it.profiles.map { p ->
                if (p.id == "a") p.copy(promptGroups = listOf(source.copy(name = "renamed", injectionMode = PromptInjectionMode.FIRST_REPLY), other)) else p
            }) }
            assertTrue(vm.applyOptimization("a", source, optimized))
            val saved = repo.currentProfiles()
            assertEquals("b", saved.activeId)
            assertEquals(b, saved.profiles[1])
            assertEquals("other", saved.profiles[0].activePromptId)
            assertEquals(other, saved.profiles[0].availablePrompts[1])
            assertEquals("renamed", saved.profiles[0].availablePrompts[0].name)
            assertEquals(PromptInjectionMode.FIRST_REPLY, saved.profiles[0].availablePrompts[0].injectionMode)
            assertTrue(vm.applyOptimization("a", optimized, source))
            assertFalse(vm.applyOptimization("a", optimized, source))
            repo.updateProfiles { it.copy(profiles = it.profiles.map { p -> if (p.id == "a") p.copy(promptGroups = listOf(other)) else p }) }
            assertFalse(vm.applyOptimization("a", source, optimized))
            assertFalse(vm.applyOptimization("deleted-profile", source, optimized))
            assertEquals(listOf(other), repo.currentProfiles().profiles[0].availablePrompts)
        } finally { owner.clear(); Dispatchers.resetMain() }
    }
}
