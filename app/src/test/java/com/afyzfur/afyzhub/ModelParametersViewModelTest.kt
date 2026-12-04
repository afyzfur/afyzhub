package com.afyzfur.afyzhub

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.lifecycle.viewModelScope
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.*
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
    private class SlowStore:DataStore<Preferences>{override val data=MutableStateFlow(emptyPreferences());private val mutex=Mutex();override suspend fun updateData(transform:suspend(Preferences)->Preferences):Preferences=mutex.withLock{delay(100);transform(data.value).also{data.value=it}}}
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
