package com.afyzfur.afyzhub

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.*
import com.afyzfur.afyzhub.util.Constants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ParameterGroupsTest {
    private class Store(initial: Preferences) : DataStore<Preferences> {
        override val data = MutableStateFlow(initial); private val mutex=Mutex()
        override suspend fun updateData(transform:suspend (Preferences)->Preferences):Preferences=mutex.withLock { transform(data.value).also { data.value=it } }
    }
    private val json=Json { encodeDefaults=true }
    private val a=ApiProfile("a","Work",group="Team Alpha")
    private val b=ApiProfile("b","Chat",group=" team   alpha ",providerId=AiProvider.GEMINI.id)
    private val c=ApiProfile("c","Solo",group="")
    private fun store()=Store(preferencesOf(stringPreferencesKey(Constants.KEY_API_PROFILES) to json.encodeToString(ApiProfileStore.serializer(),ApiProfileStore(listOf(a,b,c),"a")),stringPreferencesKey("generation_parameters_v1") to json.encodeToString(GenerationParameters.serializer(),GenerationParameters(mapOf("temperature" to .3)))))

    @Test fun sameApiGroupSharesAndBlankApiGroupRemainsIndependent()=runTest {
        val disk=store();val repo=SettingsRepository(disk,backgroundScope)
        repo.setGenerationParameter("top_p",.8,"TEAM ALPHA")
        assertEquals(.8,repo.parametersForProfile("b").values["top_p"])
        assertNull(repo.parametersForProfile("c").values["top_p"])
        repo.setGenerationParameter("temperature",.9,"c")
        assertEquals(.3,repo.parametersForProfile("a").values["temperature"])
        assertEquals(.9,repo.parametersForProfile("c").values["temperature"])
        assertEquals(setOf("team alpha","c"),repo.currentParameterGroups().values.keys)
    }

    @Test fun preexistingParameterGroupBindingsMigrateToApiGroupLabels()=runTest {
        val old=ParameterGroupStore(groups=listOf(ParameterGroup("old-a","A",GenerationParameters(mapOf("temperature" to .25))),ParameterGroup("old-b","B",GenerationParameters(mapOf("top_p" to .75)))),bindings=mapOf("a" to "old-a","b" to "old-b"))
        val disk=store();disk.data.value=disk.data.value.toMutablePreferences().apply { this[stringPreferencesKey("parameter_groups_v1")]=json.encodeToString(ParameterGroupStore.serializer(),old) }
        val repo=SettingsRepository(disk,backgroundScope)
        val values=repo.currentParameterGroups()
        assertTrue(values.groups.isEmpty())
        assertEquals(.25,repo.parametersForProfile("a").values["temperature"])
        assertEquals(.25,repo.parametersForProfile("b").values["temperature"])
        assertNull(repo.parametersForProfile("c").values["temperature"])
    }
}
