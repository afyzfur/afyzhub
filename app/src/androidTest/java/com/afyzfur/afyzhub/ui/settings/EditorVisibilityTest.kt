package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.DefaultQuickPrompts
import com.afyzfur.afyzhub.data.settings.UiPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EditorVisibilityTest {
    @get:Rule val compose = createComposeRule()

    @Test fun greetingEditorRemainsVisibleAfterKeyboardSizedViewportReduction() {
        var reduced by mutableStateOf(false)
        var saved = emptyList<String>()
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxWidth().requiredHeight(if (reduced) 260.dp else 520.dp)) {
                    GreetingsSettingsContent(UiPreferences(), {}, { saved = it }, {})
                }
            }
        }
        val editor = compose.onNodeWithTag("greeting-editor")
        editor.performScrollTo().performClick()
        compose.runOnIdle { reduced = true }
        compose.waitForIdle()
        // No manual scrolling after resize: focus relocation must do the work.
        editor.assertIsDisplayed().assertIsFocused().performTextInput("愿你今天顺利")
        editor.assertTextContains("愿你今天顺利")
        compose.onNodeWithContentDescription("添加").performClick()
        compose.runOnIdle { assertEquals(DefaultQuickPrompts + "愿你今天顺利", saved) }
        compose.onNodeWithText("问候词", substring = false).assertExists()
    }

    @Test fun sharedSettingEditorRelocatesOnFocusInShortViewport() {
        var stored = ""
        compose.setContent {
            MaterialTheme {
                Column(Modifier.fillMaxWidth().height(240.dp).verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(500.dp))
                    SettingsTextFieldItem("Model", "", { stored = it }, modifier = Modifier)
                    Spacer(Modifier.height(120.dp))
                }
            }
        }
        val editor = compose.onNode(hasSetTextAction())
        editor.performScrollTo().performClick().performTextInput("custom-model")
        editor.assertIsDisplayed().assertIsFocused()
        compose.runOnIdle { assertTrue(stored.contains("custom-model")) }
    }
}
