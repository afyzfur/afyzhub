package com.afyzfur.afyzhub.ui.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.afyzfur.afyzhub.data.settings.GenerationParameters
import com.afyzfur.afyzhub.domain.model.AiProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ModelParametersScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun switchesSaveValuesAndRejectInvalidCustomJson() {
        var stored = GenerationParameters()
        compose.setContent {
            var parameters by remember { mutableStateOf(stored) }
            MaterialTheme {
                ModelParametersContent(parameters, AiProvider.OPENAI,
                    onSetParameter = { key, value ->
                        parameters = parameters.copy(values = parameters.values.toMutableMap().apply { if (value == null) remove(key) else put(key, value) })
                        stored = parameters
                    },
                    onSetCustom = { enabled, raw -> parameters = parameters.copy(customEnabled = enabled, customJson = raw); stored = parameters },
                    onReset = { parameters = GenerationParameters(); stored = parameters }
                )
            }
        }
        compose.onNodeWithTag("parameter-switch-max_tokens").performClick()
        compose.runOnIdle { assertEquals(4096.0, stored.values["max_tokens"]) }
        compose.onNodeWithTag("parameter-switch-max_tokens").performClick()
        compose.runOnIdle { assertEquals(emptyMap<String, Double>(), stored.values) }
        compose.onNodeWithText("自定义参数", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("custom-parameters-json").performScrollTo().performTextReplacement("not json")
        compose.onNodeWithText("保存并启用").assertIsNotEnabled()
        compose.onNodeWithTag("custom-parameters-json").performTextReplacement("{\"seed\":42}")
        compose.onNodeWithText("保存并启用").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(true, stored.customEnabled); assertEquals("{\"seed\":42}", stored.customJson) }
    }
}
