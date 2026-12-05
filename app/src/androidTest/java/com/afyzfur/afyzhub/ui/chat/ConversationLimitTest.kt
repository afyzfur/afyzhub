package com.afyzfur.afyzhub.ui.chat

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ConversationLimitTest {
    @get:Rule val compose = createComposeRule()
    @Test fun manualTitleLimitCountsCharactersAndDisablesSavingUntilShortened() {
        var saved: String? = null
        compose.setContent { MaterialTheme {
            TextInputDialog("编辑标题", "", "标题", onConfirm = { saved = it }, onDismiss = {}, maxCharacters = 15)
        } }
        val field = compose.onNode(hasSetTextAction())
        field.performTextReplacement("字".repeat(16))
        // Resource label is localized, use the disabled button semantics independently of label.
        compose.onAllNodes(hasClickAction() and !isEnabled()).assertCountEquals(1)
        field.performTextReplacement("字".repeat(15))
        compose.onAllNodes(hasClickAction() and !isEnabled()).assertCountEquals(0)
        assertNull(saved)
    }
}
