package com.afyzfur.afyzhub

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.lifecycle.viewModelScope
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.*
import com.afyzfur.afyzhub.ui.settings.ModelParametersViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ModelParametersViewModelTest {
    private class SlowStore:DataStore<Preferences>{override val data=MutableStateFlow(emptyPreferences());private val mutex=Mutex();override suspend fun updateData(transform:suspend(Preferences)->Preferences):Preferences=mutex.withLock{delay(100);transform(data.value).also{data.value=it}}}
    private class PausedReadStore : DataStore<Preferences> {
        private val values = MutableStateFlow(emptyPreferences())
        private val mutex = Mutex()
        private var nextRead: Triple<CompletableDeferred<Unit>, CompletableDeferred<Unit>, CompletableDeferred<Unit>>? = null

        fun pauseNextRead(): Triple<CompletableDeferred<Unit>, CompletableDeferred<Unit>, CompletableDeferred<Unit>> =
            synchronized(this) {
                Triple(CompletableDeferred<Unit>(), CompletableDeferred<Unit>(), CompletableDeferred<Unit>())
                    .also { nextRead = it }
            }

        override val data = flow {
            val gate = synchronized(this@PausedReadStore) { nextRead.also { nextRead = null } }
            if (gate != null) {
                val snapshot = values.value
                gate.first.complete(Unit)
                gate.second.await()
                try { emit(snapshot); emitAll(values) }
                finally { gate.third.complete(Unit) }
            } else { emitAll(values) }
        }

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            mutex.withLock { transform(values.value).also { values.value = it } }
    }

    @Test fun incompleteJsonRemainsEditableWithoutReplacingSavedParameters() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val repo = SettingsRepository(SlowStore(), backgroundScope)
            repo.saveProfiles(ApiProfileStore(listOf(ApiProfile("a", "A"), ApiProfile("b", "B")), "a"))
            val vm = ModelParametersViewModel(repo, dispatcher)
            val owner = androidx.lifecycle.ViewModelStore().also { it.put("vm", vm) }
            try {
                vm.profiles.first { it.profiles.size == 2 }
                vm.selectApi("a")
                vm.parameters.filterNotNull().first()
                vm.setCustomJson("{")
                assertEquals("{", vm.customJson.value)
                assertEquals("{}", repo.parametersForProfile("a").customJson)
                assertTrue(vm.errors.value.containsKey("custom"))

                val valid = """{"seed":42}"""
                vm.setCustomJson(valid)
                vm.awaitPendingWrites()
                assertEquals(valid, repo.parametersForProfile("a").customJson)
                assertFalse(vm.errors.value.containsKey("custom"))

                vm.setCustomJson("{unfinished")
                vm.setParameter("temperature", 3.0)
                assertTrue(vm.errors.value.containsKey("temperature"))
                vm.setParameter("temperature", 0.4)
                vm.awaitPendingWrites()
                assertFalse(vm.errors.value.containsKey("temperature"))
                assertEquals("{unfinished", vm.customJson.value)
                assertEquals(valid, repo.parametersForProfile("a").customJson)

                vm.selectApi("b")
                vm.parameters.filterNotNull().first()
                assertEquals("{}", vm.customJson.value)
                assertTrue(vm.errors.value.isEmpty())
            } finally {
                vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
                owner.clear()
            }
        } finally { Dispatchers.resetMain() }
    }

    @Test fun lateReadFromPreviousApiCannotOverwriteNewerEdits() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val store = PausedReadStore()
            val repo = SettingsRepository(store, backgroundScope)
            repo.saveProfiles(ApiProfileStore(listOf(ApiProfile("a", "A"), ApiProfile("b", "B")), "a"))
            repo.setGenerationParameter("temperature", 0.2, "a")
            repo.setGenerationParameter("temperature", 0.8, "b")
            val vm = ModelParametersViewModel(repo, dispatcher)
            val owner = androidx.lifecycle.ViewModelStore().also { it.put("vm", vm) }
            try {
                vm.profiles.first { it.profiles.size == 2 }
                vm.parameters.filterNotNull().first()
                val gate = store.pauseNextRead()
                vm.selectApi("a")
                gate.first.await()
                vm.selectApi("b")
                assertEquals(0.8, vm.parameters.filterNotNull().first().values["temperature"])
                vm.setParameter("temperature", 0.9)
                vm.awaitPendingWrites()
                gate.second.complete(Unit)
                gate.third.await()
                runCurrent()
                assertEquals(0.9, vm.parameters.value?.values?.get("temperature"))
                assertEquals(0.9, repo.parametersForProfile("b").values["temperature"])
                assertEquals(0.2, repo.parametersForProfile("a").values["temperature"])
            } finally {
                vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
                owner.clear()
            }
        } finally { Dispatchers.resetMain() }
    }

    @Test fun eachApiConfigUsesOwnBucketAndQueuesWritesIndependently()=runTest{
        val dispatcher=StandardTestDispatcher(testScheduler);Dispatchers.setMain(dispatcher)
        try{
            val repo=SettingsRepository(SlowStore(),backgroundScope)
            repo.saveProfiles(ApiProfileStore(listOf(ApiProfile("a","A",group="team"),ApiProfile("b","B",group=" team "),ApiProfile("c","C")),"a"))
            val vm=ModelParametersViewModel(repo,dispatcher);val owner=androidx.lifecycle.ViewModelStore();owner.put("vm",vm)
            try{
                vm.profiles.first{it.profiles.size==3}
                vm.selectApi("a"); vm.parameters.filterNotNull().first()
                vm.setParameter("temperature",.2); vm.awaitPendingWrites(); runCurrent()
                vm.selectApi("b"); vm.parameters.filterNotNull().first()
                vm.setParameter("top_p",.8); vm.awaitPendingWrites(); runCurrent()
                vm.setThinkingEffort(ThinkingEffort.HIGH)
                vm.setThinkingEnabled(true)
                vm.setThinkingGuidanceEnabled(true)
                assertFalse(vm.parameters.value!!.thinkingEnabled)
                assertTrue(vm.parameters.value!!.thinkingGuidanceEnabled)
                vm.setThinkingEnabled(true)
                vm.awaitPendingWrites()
                val saved = repo.parametersForProfile("b")
                assertTrue(saved.thinkingEnabled)
                assertFalse(saved.thinkingGuidanceEnabled)
                assertEquals(ThinkingEffort.HIGH, saved.thinkingEffort)
                assertFalse(repo.parametersForProfile("a").thinkingEnabled)
                vm.selectApi("c"); vm.parameters.filterNotNull().first()
                vm.setParameter("temperature",.9); vm.awaitPendingWrites()
                assertEquals(.2,repo.parametersForProfile("a").values["temperature"])
                assertEquals(.8,repo.parametersForProfile("b").values["top_p"])
                assertNull(repo.parametersForProfile("a").values["top_p"])
                assertNull(repo.parametersForProfile("b").values["temperature"])
                assertEquals(.9,repo.parametersForProfile("c").values["temperature"])
            }finally{vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin();owner.clear()}
        }finally{Dispatchers.resetMain()}
    }
}
