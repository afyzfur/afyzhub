package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class InformationDisplayTest {
    @get:Rule val compose = createComposeRule()

    @Test fun controlsKeepTheirColorsWhenEnhancedTransparencyChanges() {
        var enhanced by mutableStateOf(false)
        compose.setContent { MaterialTheme {
            ChatInputBar("hello", {}, {}, {}, "test", false, thinkingEnabled = true,
                transparent = true, seeThrough = 0.6f, deepSeeThrough = enhanced, applyWindowInsets = false)
        } }
        fun color(tag: String): androidx.compose.ui.graphics.Color {
            val pixels = compose.onNodeWithTag(tag).captureToImage().toPixelMap()
            return pixels[pixels.width / 2, pixels.height / 4]
        }
        val thinking = color("thinking-effort-button")
        val send = color("send-button")
        compose.runOnIdle { enhanced = true }
        compose.waitForIdle()
        assertEquals(thinking, color("thinking-effort-button"))
        assertEquals(send, color("send-button"))
    }

    @Test fun legacyStyleAndWallpaperCannotRestoreStatsBackground() {
        var style by mutableStateOf(MetadataStyle.SEPARATE)
        val message = Message(1, 1, "answer", "assistant", createdAt = 0, model = "model-x", promptTokens = 20, completionTokens = 10)
        val backdrop = androidx.compose.ui.graphics.Color(0xFF486254)
        compose.setContent { MaterialTheme {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val speech = remember { ReplySpeech(ctx) }
            val options = MessageDisplayOptions(metadataStyle = style)
            val appearance = if (style == MetadataStyle.COMBINED)
                ChatAppearance(backgroundMode = ChatBackgroundMode.IMAGE, backgroundPath = "wallpaper") else ChatAppearance()
            Box(Modifier.width(280.dp).background(backdrop)) {
                MessageBlock(message, options, appearance, "test") {
                    ReplyActions(message, options, false, speech, {}, {}, { "" }, {})
                }
            }
        } }
        for (mode in listOf(MetadataStyle.SEPARATE, MetadataStyle.COMBINED)) {
            compose.runOnIdle { style = mode }
            compose.onNodeWithTag("metadata-combined").assertDoesNotExist()
            compose.onNodeWithText("model-x").assertExists()
            compose.onNodeWithText("↑20").assertIsDisplayed()
            compose.onNodeWithText("↓10").assertIsDisplayed()
            for (tag in listOf("reply-stats", "reply-actions")) {
                val pixels = compose.onNodeWithTag(tag).captureToImage().toPixelMap()
                assertEquals(backdrop, pixels[1, pixels.height / 2])
                assertEquals(backdrop, pixels[pixels.width / 2, 1])
            }
        }
    }

    @Test fun selectedConversationExpandsAndUnselectedTextScrollsHorizontally() {
        var selected by mutableStateOf<Long?>(null)
        val item = ConversationItem(1, "很长的对话标题".repeat(15), 0, "很长的简介".repeat(30), null)
        compose.setContent { MaterialTheme {
            Box(Modifier.width(250.dp).height(650.dp)) {
                ConversationDrawer(listOf(item), selected, "model", ChatAppearance(showUserAvatar = false),
                    onConversationClick = { selected = it }, onNewConversation = {}, onDeleteConversation = {},
                    onSettingsClick = {}, onModelClick = {})
            }
        } }
        val collapsed = compose.onNodeWithTag("conversation-title-1", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.height
        compose.onNodeWithTag("conversation-title-1", useUnmergedTree = true).performTouchInput { swipeLeft() }
        compose.onNodeWithTag("conversation-title-1", useUnmergedTree = true).performTouchInput { swipeRight() }
        compose.runOnIdle { selected = 1 }
        compose.waitForIdle()
        val expanded = compose.onNodeWithTag("conversation-title-1", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.height
        assertTrue("Selected title remains readable", expanded >= collapsed)
        compose.onNodeWithTag("conversation-title-1", useUnmergedTree = true).performTouchInput { click() }
        compose.onNodeWithText(item.title, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithTag("conversation-summary-1", useUnmergedTree = true).performTouchInput { click() }
        compose.onNodeWithText(item.summary!!, useUnmergedTree = true).assertExists()
    }
}