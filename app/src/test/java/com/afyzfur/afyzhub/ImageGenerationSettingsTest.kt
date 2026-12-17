package com.afyzfur.afyzhub

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.afyzfur.afyzhub.data.image.*
import com.afyzfur.afyzhub.data.settings.SettingsRepository
import com.afyzfur.afyzhub.domain.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ImageGenerationSettingsTest {
    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }
    @Test fun settingsAreIsolatedByModelAndProfileAndSurviveRepositoryRecreation() = runTest {
        val store = MemoryStore()
        val repo = SettingsRepository(store, backgroundScope)
        val a = ApiProfile("a", "First", model = "image-alias")
        val b = ApiProfile("b", "Second", model = "image-alias")
        repo.saveProfiles(ApiProfileStore(profiles = listOf(a, b), activeId = "a"))
        repo.setImageGeneration("a", "image-alias", ImageGenerationOptions(mode = ImageGenerationMode.IMAGES, count = 3))
        assertEquals(3, repo.current().imageGeneration.count)
        repo.saveProfiles(ApiProfileStore(profiles = listOf(a.copy(model = "chat"), b), activeId = "a"))
        assertEquals(ImageGenerationOptions(), repo.current().imageGeneration)
        repo.saveProfiles(ApiProfileStore(profiles = listOf(a, b), activeId = "b"))
        assertEquals(ImageGenerationOptions(), repo.current().imageGeneration)
        repo.saveProfiles(ApiProfileStore(profiles = listOf(a, b), activeId = "a"))
        val restored = SettingsRepository(store, backgroundScope)
        assertEquals(3, restored.current().imageGeneration.count)
    }
    @Test fun legacyModelSettingsRemainIndependent() = runTest {
        val repo = SettingsRepository(MemoryStore(), backgroundScope)
        repo.save(AiProvider.OPENAI, "test", "custom", "https://example.test/", true)
        repo.setImageGeneration("legacy:openai", "custom", ImageGenerationOptions(mode = ImageGenerationMode.CHAT))
        assertEquals(ImageGenerationMode.CHAT, repo.current().imageGeneration.mode)
        repo.save(AiProvider.OPENAI, "test", "another", "https://example.test/", true)
        assertEquals(ImageGenerationMode.AUTO, repo.current().imageGeneration.mode)
    }
}