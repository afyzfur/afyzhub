package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class EditorAcknowledgementTest {
    @get:Rule val compose = createComposeRule()
    @Test fun delayedExternalAcknowledgementDoesNotReplaceFocusedInputOrMoveCursor() {
        var external by mutableStateOf("old")
        var typed = ""
        compose.setContent { MaterialTheme {
            SettingsTextFieldItem(title = "role", value = external, onValueChange = { typed = it }, singleLine = false)
        } }
        val editor = compose.onNode(hasSetTextAction())
        editor.performClick(); editor.performTextReplacement("自然聊天")
        compose.runOnIdle { external = "过时回填" }
        editor.assertTextEquals("自然聊天")
        editor.performTextInput("，不机械")
        assertEquals("自然聊天，不机械", typed)
        compose.runOnIdle { external = typed }
        editor.assertTextEquals(typed)
    }
}