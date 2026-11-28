package com.afyzfur.afyzhub

import androidx.lifecycle.viewModelScope
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.ui.settings.ModelParametersViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ModelParametersViewModelTest {
    private class SlowStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        val mutex = Mutex()
        var fail = false
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = mutex.withLock {
            delay(200)
            if (fail) error("write failed")
            transform(data.value).also { data.value = it }
        }
    }

    @Test fun rapidSwitchesUpdateImmediatelyWhileWritesRemainQueued() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val store = SlowStore()
            val repository = SettingsRepository(store, backgroundScope)
            val vm = ModelParametersViewModel(repository, dispatcher)
            val owner = androidx.lifecycle.ViewModelStore()
            owner.put("parameters", vm)
            try {
                vm.parameters.filterNotNull().first()
                assertNotNull(vm.parameters.value)
                vm.setParameter("temperature", 0.4)
                vm.setParameter("top_p", 0.8)
                vm.setParameter("temperature", null)
                vm.setParameter("top_k", 25.0)
                assertEquals(0.8, vm.parameters.value?.values?.get("top_p"))
                assertEquals(25.0, vm.parameters.value?.values?.get("top_k"))
                assertNull(vm.parameters.value?.values?.get("temperature"))
                assertEquals(0.4, vm.parameters.value?.savedValues?.get("temperature"))
                vm.awaitPendingWrites()
                assertEquals(vm.parameters.value, repository.current().generationParameters)
                assertTrue(vm.errors.value.isEmpty())
            } finally { vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin(); owner.clear() }
        } finally { scope.cancel(); Dispatchers.resetMain() }
    }

    @Test fun writeFailureRestoresPersistedValueAndReportsOnlyFailedItem() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val store = SlowStore()
            val repository = SettingsRepository(store, backgroundScope)
            val vm = ModelParametersViewModel(repository, dispatcher)
            val owner = androidx.lifecycle.ViewModelStore()
            owner.put("parameters", vm)
            try {
                vm.parameters.filterNotNull().first()
                advanceTimeBy(250)
                runCurrent()
                store.fail = true
                vm.setParameter("temperature", 0.4)
                assertEquals(0.4, vm.parameters.value?.values?.get("temperature"))
                vm.awaitPendingWrites()
                assertNull(vm.parameters.value?.values?.get("temperature"))
                assertTrue(vm.errors.value.containsKey("temperature"))
                assertFalse(vm.errors.value.containsKey("top_p"))
            } finally { vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin(); owner.clear() }
        } finally { Dispatchers.resetMain() }
    }
    @Test fun queuedEditsCaptureGroupEvenWhenSelectionChangesImmediately() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repository = SettingsRepository(SlowStore(), backgroundScope)
            val second = repository.addParameterGroup("另一组")
            val vm = ModelParametersViewModel(repository, dispatcher)
            val owner = androidx.lifecycle.ViewModelStore()
            owner.put("parameters", vm)
            try {
                vm.parameters.filterNotNull().first()
                val first = vm.selectedGroup.value
                vm.setParameter("temperature", 0.2)
                vm.selectGroup(second)
                vm.setParameter("temperature", 0.8)
                vm.awaitPendingWrites()
                val groups = repository.currentParameterGroups()
                assertEquals(0.2, groups.groups.first { it.id == first }.parameters.values["temperature"])
                assertEquals(0.8, groups.groups.first { it.id == second }.parameters.values["temperature"])
                assertEquals(0.8, vm.parameters.value?.values?.get("temperature"))
            } finally { vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin(); owner.clear() }
        } finally { Dispatchers.resetMain() }
    }

}
