package com.afyzfur.afyzhub

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.data.remote.provider.applyGenerationParameters
import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class GenerationParametersTest {
    private val json = Json { explicitNulls = false }
    private class Store : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
            data.value = transform(data.value); return data.value
        }
    }

    @Test fun valuesPersistAndIndependentUpdatesDoNotOverwriteEachOther() = runTest {
        val store = Store()
        val repository = SettingsRepository(store, backgroundScope)
        repository.setGenerationParameter("temperature", 0.4)
        repository.setGenerationParameter("top_p", 0.9)
        repository.setCustomGenerationParameters(true, "{\"seed\":42}")
        val reopened = SettingsRepository(store, backgroundScope)
        val parameters = reopened.current().generationParameters
        assertEquals(0.4, parameters.values["temperature"])
        assertEquals(0.9, parameters.values["top_p"])
        assertTrue(parameters.customEnabled)
        reopened.setGenerationParameter("temperature", null)
        assertNull(reopened.current().generationParameters.values["temperature"])
        assertEquals(0.9, reopened.current().generationParameters.values["top_p"])
        reopened.resetGenerationParameters()
        assertEquals(GenerationParameters(), reopened.current().generationParameters)
    }

    @Test fun invalidParametersNeverReplaceSavedSettings() = runTest {
        val repository = SettingsRepository(Store(), backgroundScope)
        repository.setGenerationParameter("temperature", 0.4)
        for ((key, value) in listOf("temperature" to Double.NaN, "top_p" to 1.1, "top_k" to 1.5, "max_tokens" to 0.0)) {
            try { repository.setGenerationParameter(key, value); fail("Invalid parameter accepted") }
            catch (_: IllegalArgumentException) { }
        }
        assertEquals(mapOf("temperature" to 0.4), repository.current().generationParameters.values)
    }

    @Test fun customThinkingFlagCannotOverrideGuidanceOrOff() {
        val custom = GenerationParameters(customEnabled = true, customJson = """{"enable_thinking":true,"seed":42}""")
        for (guided in listOf(false, true)) {
            val settings = AppSettings(provider = AiProvider.OPENAI, model = "qwen3-32b", thinkingEnabled = false,
                thinkingGuidanceEnabled = guided, generationParameters = custom)
            val body = applyGenerationParameters("{}", settings, json)
            val result = json.parseToJsonElement(com.afyzfur.afyzhub.data.remote.provider.applyOpenAiThinking(body, settings, json)).jsonObject
            assertFalse(result.getValue("enable_thinking").jsonPrimitive.boolean)
            assertEquals(42, result.getValue("seed").jsonPrimitive.int)
        }
    }

    @Test fun customJsonRetainsTypesAndCannotOverrideCoreFields() {
        for (raw in listOf("[]", "bad", "{\"messages\":[]}", "{\"temperature\":1}", "{\"thinkingConfig\":{}}")) {
            assertNotNull(validateCustomParameters(raw))
        }
        val settings = AppSettings(generationParameters = GenerationParameters(customEnabled = true, customJson = "{\"seed\":42,\"options\":{\"enabled\":true},\"stop\":[\"end\"]}"))
        val request = json.parseToJsonElement(applyGenerationParameters("{\"model\":\"x\"}", settings, json)).jsonObject
        assertEquals(42, request["seed"]?.jsonPrimitive?.int)
        assertEquals(true, request["options"]?.jsonObject?.get("enabled")?.jsonPrimitive?.boolean)
        assertEquals("end", request["stop"]?.jsonArray?.first()?.jsonPrimitive?.content)
    }

    @Test fun tokenUnitsConvertExactlyAndRejectFractionsOrOverflow() {
        assertEquals(32000.0, TokenUnit.K.parse("32"))
        assertEquals(32000.0, TokenUnit.M.parse("0.032"))
        assertEquals("0.004096", TokenUnit.M.display(4096.0))
        assertEquals(4096.0, TokenUnit.K.parse("4.096"))
        assertNull(TokenUnit.K.parse("0.0001"))
        assertNull(TokenUnit.M.parse("2148"))
        assertNull(TokenUnit.K.parse("NaN"))
        assertEquals("未设置", GenerationParameters().summary(0))
        assertTrue(GenerationParameters(mapOf("max_tokens" to 32000.0)).summary(0).contains("32 K"))
    }

    @Test fun disabledValueAndUnitSurviveReopening() = runTest {
        val store = Store()
        val repository = SettingsRepository(store, backgroundScope)
        repository.setGenerationParameter("max_tokens", 32000.0)
        repository.setTokenUnit(TokenUnit.M)
        repository.setGenerationParameter("max_tokens", null)
        val reopened = SettingsRepository(store, backgroundScope).current().generationParameters
        assertNull(reopened.values["max_tokens"])
        assertEquals(32000.0, reopened.savedValues["max_tokens"])
        assertEquals(TokenUnit.M, reopened.tokenUnit)
        assertEquals("未设置", reopened.summary(0))
    }

    @Test fun defaultValuesAreSentWhenEnabledWithoutCustomValues() {
        val defaults = GenerationParameter.entries.associate { it.apiName to it.initial }
        val settings = AppSettings(generationParameters = GenerationParameters(defaults))
        val result = json.parseToJsonElement(applyGenerationParameters("{}", settings, json)).jsonObject
        assertEquals(4096, result["max_tokens"]?.jsonPrimitive?.int)
        assertEquals(0.7, result["temperature"]?.jsonPrimitive?.double)
        assertEquals(0.9, result["top_p"]?.jsonPrimitive?.double)
        assertEquals(40, result["top_k"]?.jsonPrimitive?.int)
        assertEquals(0.0, result["presence_penalty"]?.jsonPrimitive?.double)
        assertEquals(0.0, result["frequency_penalty"]?.jsonPrimitive?.double)
        assertEquals(1.0, result["repetition_penalty"]?.jsonPrimitive?.double)
    }

    @Test fun enabledDefaultsAreAppliedToProviderRequest() {
        val values=GenerationParameter.entries.associate { it.apiName to it.initial }
        val result=json.parseToJsonElement(applyGenerationParameters("{}",AppSettings(generationParameters=GenerationParameters(values)),json)).jsonObject
        assertEquals(4096,result["max_tokens"]?.jsonPrimitive?.int)
        assertEquals(0.7,result["temperature"]?.jsonPrimitive?.double)
        assertEquals(0.9,result["top_p"]?.jsonPrimitive?.double)
        assertEquals(40,result["top_k"]?.jsonPrimitive?.int)
    }

    @Test fun disabledParametersLeaveRequestUnchanged() {
        val body = "{\"model\":\"x\",\"stream\":true}"
        assertEquals(json.parseToJsonElement(body), json.parseToJsonElement(applyGenerationParameters(body, AppSettings(), json)))
    }

    @Test fun reasoningModelsOmitTemperatureAndUseCompletionLimit() {
        val settings = AppSettings(model = "o3-mini", generationParameters = GenerationParameters(mapOf("temperature" to 0.8, "max_tokens" to 2000.0)))
        val result = json.parseToJsonElement(applyGenerationParameters("{}", settings, json)).jsonObject
        assertNull(result["temperature"])
        assertNull(result["max_tokens"])
        assertEquals(2000, result["max_completion_tokens"]?.jsonPrimitive?.int)
    }

    @Test fun geminiPreservesThinkingAndMapsSamplingFields() {
        val settings = AppSettings(provider = AiProvider.GEMINI, generationParameters = GenerationParameters(mapOf("top_p" to 0.8, "top_k" to 10.0, "presence_penalty" to 1.0)))
        val result = json.parseToJsonElement(applyGenerationParameters("{\"generationConfig\":{\"thinkingConfig\":{\"thinkingBudget\":0}}}", settings, json)).jsonObject["generationConfig"]?.jsonObject
        assertNotNull(result?.get("thinkingConfig"))
        assertEquals(10, result?.get("topK")?.jsonPrimitive?.int)
        assertEquals(1.0, result?.get("presencePenalty")?.jsonPrimitive?.double)
    }

    @Test fun claudeThinkingRejectsOutputBelowBudgetAndOmitsSampling() {
        val settings = AppSettings(provider = AiProvider.ANTHROPIC, model = "claude-sonnet-4-20250514", thinkingEnabled = true,
            generationParameters = GenerationParameters(mapOf("temperature" to 0.5, "top_p" to 0.9, "max_tokens" to 4096.0)))
        val body = "{\"max_tokens\":10000,\"thinking\":{\"budget_tokens\":1024}}"
        val result = json.parseToJsonElement(applyGenerationParameters(body, settings, json)).jsonObject
        assertNull(result["temperature"])
        assertNull(result["top_p"])
        assertEquals(4096, result["max_tokens"]?.jsonPrimitive?.int)
        try {
            applyGenerationParameters(body, settings.copy(generationParameters = GenerationParameters(mapOf("max_tokens" to 1000.0))), json)
            fail("Output budget must exceed thinking budget")
        } catch (_: IllegalArgumentException) { }
    }
}
