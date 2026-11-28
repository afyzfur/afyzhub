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
    private class Store(initial: Preferences = emptyPreferences()) : DataStore<Preferences> {
        override val data = MutableStateFlow(initial)
        private val mutex = Mutex()
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = mutex.withLock {
            transform(data.value).also { data.value = it }
        }
    }
    private val json = Json { encodeDefaults = true }
    private val a = ApiProfile("a", "工作")
    private val b = ApiProfile("b", "闲聊", providerId = AiProvider.GEMINI.id)
    private fun initial(): Preferences = preferencesOf(
        stringPreferencesKey(Constants.KEY_API_PROFILES) to json.encodeToString(ApiProfileStore.serializer(), ApiProfileStore(listOf(a, b), "a")),
        stringPreferencesKey("generation_parameters_v1") to json.encodeToString(GenerationParameters.serializer(), GenerationParameters(mapOf("temperature" to 0.3)))
    )

    @Test fun upgradeKeepsOriginalValuesOnActiveApiOnlyAndSurvivesSwitching() = runTest {
        val store = Store(initial())
        val repository = SettingsRepository(store, backgroundScope)
        assertEquals(0.3, repository.current().generationParameters.values["temperature"])
        repository.saveProfiles(ApiProfileStore(listOf(a, b), "b"))
        assertEquals(GenerationParameters(), repository.current().generationParameters)
        val reopened = SettingsRepository(store, backgroundScope)
        reopened.saveProfiles(ApiProfileStore(listOf(a, b), "a"))
        assertEquals(0.3, reopened.current().generationParameters.values["temperature"])
        assertEquals("原有参数", reopened.currentParameterGroups().groupFor("a")?.name)
        assertNull(reopened.currentParameterGroups().groupFor("b"))
    }

    @Test fun differentGroupsStayIsolatedThroughEditsResetCopyRenameAndDeletion() = runTest {
        val repository = SettingsRepository(Store(initial()), backgroundScope)
        val original = requireNotNull(repository.currentParameterGroups().groupFor("a"))
        val second = repository.addParameterGroup("闲聊参数")
        repository.setGenerationParameter("temperature", 0.9, second)
        repository.setTokenUnit(TokenUnit.M, second)
        repository.setCustomGenerationParameters(true, "{\"seed\":42}", second)
        repository.bindParameterGroup("b", second)
        assertEquals(0.3, repository.current().generationParameters.values["temperature"])
        assertEquals(0.9, repository.parametersForProfile("b").values["temperature"])
        val copy = repository.addParameterGroup("副本", second)
        repository.setGenerationParameter("temperature", 0.6, copy)
        assertEquals(0.9, repository.parametersForProfile("b").values["temperature"])
        repository.renameParameterGroup(second, "日常")
        assertEquals("日常", repository.currentParameterGroups().groupFor("b")?.name)
        repository.resetGenerationParameters(copy)
        assertEquals(GenerationParameters(), repository.currentParameterGroups().groups.first { it.id == copy }.parameters)
        assertEquals(TokenUnit.M, repository.parametersForProfile("b").tokenUnit)
        repository.deleteParameterGroup(second)
        assertNull(repository.currentParameterGroups().groupFor("b"))
        assertEquals(GenerationParameters(), repository.parametersForProfile("b"))
        assertEquals(original.parameters, repository.parametersForProfile("a"))
        try { repository.setGenerationParameter("temperature", 0.2, second); fail("Must not recreate deleted group") }
        catch (_: IllegalArgumentException) { }
    }

    @Test fun sharedBindingsAreExplicitAndUnbindingDoesNotAffectOtherApis() = runTest {
        val repository = SettingsRepository(Store(initial()), backgroundScope)
        val group = requireNotNull(repository.currentParameterGroups().groupFor("a")).id
        repository.bindParameterGroup("b", group)
        repository.setGenerationParameter("max_tokens", 32000.0, group)
        assertEquals(32000.0, repository.parametersForProfile("a").values["max_tokens"])
        assertEquals(32000.0, repository.parametersForProfile("b").values["max_tokens"])
        repository.bindParameterGroup("b", null)
        assertEquals(GenerationParameters(), repository.parametersForProfile("b"))
        assertEquals(32000.0, repository.parametersForProfile("a").values["max_tokens"])
    }

    @Test fun legacyProviderMigrationTransfersOnlyTheActiveBinding() = runTest {
        val store = Store(preferencesOf(
            stringPreferencesKey("api_key_openai") to "test",
            stringPreferencesKey("generation_parameters_v1") to json.encodeToString(GenerationParameters.serializer(), GenerationParameters(mapOf("top_p" to 0.7)))
        ))
        val repository = SettingsRepository(store, backgroundScope)
        repository.migrateProfilesIfNeeded()
        assertEquals(0.7, repository.current().generationParameters.values["top_p"])
        assertNotNull(repository.currentParameterGroups().groupFor(repository.current().parameterBindingKey))
    }
}
