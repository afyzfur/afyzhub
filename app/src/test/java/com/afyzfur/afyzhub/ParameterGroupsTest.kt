package com.afyzfur.afyzhub
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.*
import com.afyzfur.afyzhub.util.Constants
import kotlinx.coroutines.flow.first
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
  @Test fun dualModeMigratesOnceBySavedModelAndSubsequentEditsAreAtomicPerApi() = runTest {
    val guide = booleanPreferencesKey("thinking_guidance_enabled")
    val profiles = ApiProfileStore(listOf(
        a.copy(model = "o3-mini", cachedModels = listOf("gpt-4o")),
        a.copy(id = "b", model = "gpt-4o", cachedModels = listOf("o3-mini")), c), "a")
    val old = GenerationParameters(values = mapOf("temperature" to .5), thinkingEnabled = true, thinkingEffort = ThinkingEffort.HIGH)
    val store = Store(preferencesOf(guide to true,
        stringPreferencesKey(Constants.KEY_API_PROFILES) to json.encodeToString(ApiProfileStore.serializer(), profiles),
        stringPreferencesKey("parameter_groups_v1") to json.encodeToString(ParameterGroupStore.serializer(),
            ParameterGroupStore(values = mapOf("a" to old, "b" to old)))))
    val repo = SettingsRepository(store, backgroundScope)
    suspend fun checkMode(id: String, native: Boolean, guided: Boolean) {
        val group = repo.parametersForProfile(id)
        assertEquals(native, group.thinkingEnabled)
        assertEquals(guided, group.thinkingGuidanceEnabled)
        assertEquals(ThinkingEffort.HIGH, group.thinkingEffort)
        assertEquals(.5, group.values["temperature"])
    }
    checkMode("a", true, false)
    checkMode("b", false, true)
    assertTrue(repo.parametersForProfile("c").thinkingGuidanceEnabled)
    repo.setThinkingGuidanceEnabledForApi(true, "a")
    checkMode("a", false, true)
    assertNull(store.data.value[guide])
    repo.setThinkingEnabledForApi(true, "b")
    checkMode("b", true, false)
    repo.setThinkingEnabledForApi(false, "b")
    checkMode("b", false, false)
    repo.setThinkingGuidanceEnabledForApi(false, "a")
    checkMode("a", false, false)
    repo.setThinkingEnabledForApi(true, "a")
    repo.setThinkingGuidanceEnabledForApi(true, "b")
    repo.updateProfiles { it.copy(activeId = "b", profiles = it.profiles.map { p -> p.copy(model = "gpt-4o") } + ApiProfile("d", "new", group = "a")) }
    val reopened = SettingsRepository(store, backgroundScope)
    val first = checkNotNull(reopened.forModel("a", "gpt-4o").first())
    val second = checkNotNull(reopened.forModel("b", "gpt-4o").first())
    assertTrue(first.thinkingEnabled && !first.thinkingGuidanceEnabled)
    assertTrue(!second.thinkingEnabled && second.thinkingGuidanceEnabled)
    assertEquals(ThinkingEffort.HIGH, second.thinkingEffort)
    assertEquals(GenerationParameters(), reopened.parametersForProfile("d"))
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
