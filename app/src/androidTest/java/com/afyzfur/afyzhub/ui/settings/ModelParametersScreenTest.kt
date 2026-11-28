package com.afyzfur.afyzhub.ui.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.AiProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ModelParametersScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun menuShowsSummariesAndOpensCategoryWithExpandedInputs() {
        compose.setContent {
            var category by remember { mutableStateOf<Int?>(null) }
            MaterialTheme {
                ModelParametersContent(GenerationParameters(mapOf("max_tokens" to 32000.0)), AiProvider.OPENAI,
                    category = category, onOpenCategory = { category = it },
                    onSetParameter = { _, _ -> }, onSetCustom = { _, _ -> }, onReset = {})
            }
        }
        compose.onNodeWithText("最大生成 Token 数 32 K").assertExists()
        compose.onAllNodesWithText("未设置").assertCountEquals(3)
        compose.onNodeWithText("创造性参数").performClick()
        compose.onNodeWithTag("parameter-value-temperature").assertExists()
        compose.onNodeWithTag("parameter-value-top_p").assertExists()
        compose.onNodeWithTag("parameter-switch-top_p").assertIsEnabled()
        compose.onNodeWithTag("parameter-switch-temperature").performClick()
        compose.onNodeWithTag("parameter-switch-top_p").assertIsEnabled()
    }

    @Test fun unitsConvertExactlyAndSaveIntegerTokens() {
        var stored: Double? = null
        compose.setContent {
            var parameters by remember { mutableStateOf(GenerationParameters(mapOf("max_tokens" to 32000.0))) }
            MaterialTheme {
                ModelParametersContent(parameters, AiProvider.GEMINI, category = 0,
                    onSetParameter = { _, value -> stored = value }, onSetCustom = { _, _ -> }, onReset = {},
                    onSetUnit = { parameters = parameters.copy(tokenUnit = it) })
            }
        }
        compose.onNodeWithTag("parameter-value-max_tokens").assertTextContains("32")
        compose.onNodeWithText("K", substring = false).performClick()
        compose.onNodeWithTag("settings-dropdown-option-1").performClick()
        compose.onNodeWithTag("parameter-value-max_tokens").assertTextContains("0.032")
        compose.onNodeWithTag("parameter-save-max_tokens").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(32000.0, stored) }
    }

    @Test fun customParametersRejectInvalidJsonAndSave() {
        var stored = GenerationParameters()
        compose.setContent {
            var parameters by remember { mutableStateOf(stored) }
            MaterialTheme {
                ModelParametersContent(parameters, AiProvider.ANTHROPIC, category = 3,
                    onSetParameter = { _, _ -> },
                    onSetCustom = { enabled, raw -> parameters = parameters.copy(customEnabled = enabled, customJson = raw); stored = parameters },
                    onReset = {})
            }
        }
        compose.onNodeWithTag("custom-parameters-json").performScrollTo().performTextReplacement("not json")
        compose.onNodeWithText("保存并启用").assertIsNotEnabled()
        compose.onNodeWithTag("custom-parameters-json").performTextReplacement("{\"seed\":42}")
        compose.onNodeWithText("保存并启用").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(stored.customEnabled); assertEquals("{\"seed\":42}", stored.customJson) }
    }
}
