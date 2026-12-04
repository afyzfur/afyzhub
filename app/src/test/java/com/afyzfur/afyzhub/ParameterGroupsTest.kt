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
 private class Store(initial:Preferences):DataStore<Preferences>{override val data=MutableStateFlow(initial);private val mutex=Mutex();override suspend fun updateData(transform:suspend(Preferences)->Preferences):Preferences=mutex.withLock{transform(data.value).also{data.value=it}}}
 private val json=Json{encodeDefaults=true}
 private val a=ApiProfile("a","Work",group="Team Alpha")
 private val b=ApiProfile("b","Chat",group=" team   alpha ",providerId=AiProvider.GEMINI.id)
 private val c=ApiProfile("c","Solo")
 private fun disk()=Store(preferencesOf(stringPreferencesKey(Constants.KEY_API_PROFILES) to json.encodeToString(ApiProfileStore.serializer(),ApiProfileStore(listOf(a,b,c),"a")),stringPreferencesKey("generation_parameters_v1") to json.encodeToString(GenerationParameters.serializer(),GenerationParameters(mapOf("temperature" to .3)))) )
@Test fun sameNamedApiGroupsKeepIndependentValuesAndBlankProfilesRemainIndependent()=runTest{
    val store=disk();val repo=SettingsRepository(store,backgroundScope)
    repo.setGenerationParameter("top_p",.8,"a")
    assertNull(repo.parametersForProfile("b").values["top_p"])
    repo.setGenerationParameter("temperature",.9,"c")
    assertEquals(.3,repo.parametersForProfile("a").values["temperature"])
    assertEquals(.9,repo.parametersForProfile("c").values["temperature"])
    assertEquals(setOf("a","c"),repo.currentParameterGroups().values.keys)
  }
  @Test fun previouslySharedGroupValuesAreCopiedToEveryApiAndThenDiverge()=runTest{
    val store=disk()
    store.data.value=store.data.value.toMutablePreferences().apply {
      this[stringPreferencesKey("parameter_groups_v1")]=json.encodeToString(ParameterGroupStore.serializer(),ParameterGroupStore(values=mapOf("team alpha" to GenerationParameters(mapOf("temperature" to .25)))))
    }
    val repo=SettingsRepository(store,backgroundScope)
    assertEquals(.25,repo.parametersForProfile("a").values["temperature"])
    assertEquals(.25,repo.parametersForProfile("b").values["temperature"])
    repo.setGenerationParameter("temperature",.75,"b")
    assertEquals(.25,repo.parametersForProfile("a").values["temperature"])
    assertEquals(.75,repo.parametersForProfile("b").values["temperature"])
  }
  @Test fun thinkingSettingsAlsoRemainScopedToEachApiProfile()=runTest{
    val repo=SettingsRepository(disk(),backgroundScope)
    repo.setThinkingEnabledForApi(true,"a")
    repo.setThinkingEffortForApi(ThinkingEffort.HIGH,"a")
    assertTrue(repo.parametersForProfile("a").thinkingEnabled)
    assertEquals(ThinkingEffort.HIGH,repo.parametersForProfile("a").thinkingEffort)
    assertFalse(repo.parametersForProfile("b").thinkingEnabled)
    assertEquals(ThinkingEffort.DEFAULT,repo.parametersForProfile("b").thinkingEffort)
  }
  @Test fun oldExplicitGroupBindingsAreCopiedPerProfile()=runTest{
    val old=ParameterGroupStore(groups=listOf(ParameterGroup("x","Old A",GenerationParameters(mapOf("temperature" to .25))),ParameterGroup("y","Old B",GenerationParameters(mapOf("top_p" to .75)))),bindings=mapOf("a" to "x","b" to "y"))
    val store=disk();store.data.value=store.data.value.toMutablePreferences().apply{this[stringPreferencesKey("parameter_groups_v1")]=json.encodeToString(ParameterGroupStore.serializer(),old)}
    val repo=SettingsRepository(store,backgroundScope);val migrated=repo.currentParameterGroups()
    assertTrue(migrated.groups.isEmpty())
    assertEquals(.25,repo.parametersForProfile("a").values["temperature"])
    assertNull(repo.parametersForProfile("b").values["temperature"])
    assertEquals(.75,repo.parametersForProfile("b").values["top_p"])
  }
}
