package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.*
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.Message
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class FloatingAndReasoningTest {
    @get:Rule val compose = createComposeRule()

    @Test fun receivedThinkingRemainsVisibleAsASeparateCollapsibleSectionAfterNewReplyCompletes() {
        var text by mutableStateOf("<think>正在分析")
        var sending by mutableStateOf(true)
        compose.setContent { MaterialTheme {
            Column(Modifier.fillMaxSize()) {
                MessageBlock(Message(1, 1, text, "assistant", status = if (sending) "sending" else "success", createdAt = 0),
                    MessageDisplayOptions(showTimestamp = false, showTokenUsage = false),
                    ChatAppearance(showUserAvatar = false, showAssistantAvatar = false), "test")
            }
        } }
        compose.onNodeWithTag("message-reasoning").assertExists()
        compose.onNodeWithText("正在分析").assertIsDisplayed()
        compose.runOnIdle { text = "<think>正在分析</think>正式回答"; sending = false }
        compose.onNodeWithTag("message-reasoning").assertExists()
        compose.onNodeWithText("正式回答").assertExists()
        compose.onNodeWithTag("reasoning-toggle").performClick()
        compose.onNodeWithText("正在分析").assertIsDisplayed()
        compose.onNodeWithTag("reasoning-unavailable").assertDoesNotExist()
    }

    @Test fun missingThinkingIsExplicitlyDistinguishedFromHiddenThinking() {
        compose.setContent { MaterialTheme {
            MessageBlock(Message(1, 1, "直接回答", "assistant", createdAt = 0), MessageDisplayOptions(),
                ChatAppearance(showAssistantAvatar = false), "test")
        } }
        compose.onNodeWithTag("reasoning-unavailable").assertExists()
        compose.onNodeWithTag("message-reasoning").assertDoesNotExist()
        compose.onNodeWithText("直接回答").assertExists()
    }

    @Test fun messageActionsFloatNearPressAndRemainAwayFromBottomEdge() {
        var opened by mutableStateOf(true)
        compose.setContent { MaterialTheme {
            CompositionLocalProvider(LocalFloatingPress provides Offset(90f, 130f)) {
                Box(Modifier.fillMaxSize())
                if (opened) MessageActionSheet(false, { opened = false }, {}, {}, {})
            }
        } }
        val popup = compose.onNodeWithTag("message-action-popup").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Popup remains near the long press", popup.top < 220f)
        assertTrue("Popup stays inside visible screen", popup.left >= 0f)
        compose.onNodeWithText("复制消息").performClick()
    }

    @Test fun floatingPositionFlipsAtCornersAndBottomPanelLeavesAGap() {
        val provider = FloatingPanelPosition(Offset(390f, 760f), 16, 10, false)
        val result = provider.calculatePosition(IntRect.Zero, IntSize(400, 800), LayoutDirection.Ltr, IntSize(280, 300))
        assertTrue(result.x >= 16); assertTrue(result.y >= 16)
        assertTrue(result.x + 280 <= 384); assertTrue(result.y + 300 <= 784)
        val bottom = FloatingPanelPosition(Offset.Zero, 16, 10, true)
            .calculatePosition(IntRect.Zero, IntSize(400, 800), LayoutDirection.Ltr, IntSize(360, 300))
        assertEquals(484, bottom.y)
    }
}