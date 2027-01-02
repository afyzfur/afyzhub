package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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

    private fun layout(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    @Test fun lightEditorKeepsTypographyAcrossFocusAndExpansion() = checkEditor(false)
    @Test fun darkEditorKeepsTypographyAcrossFocusAndExpansion() = checkEditor(true)

    private fun checkEditor(dark: Boolean) {
        val scheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()
        var value by mutableStateOf("")
        var keyboardRequest by mutableStateOf(0)
        compose.setContent { MaterialTheme(colorScheme = scheme) {
            ChatInputBar(value, { value = it }, {}, {}, "test", false, thinkingEnabled = true,
                thinkingEffort = ThinkingEffort.HIGH, transparent = true, seeThrough = 0.35f,
                focusRequestToken = keyboardRequest, applyWindowInsets = false)
        } }
        val editor = compose.onNodeWithTag("chat-editor")
        val hint = layout("chat-editor-hint")
        val hintStyle = hint.layoutInput.style
        val label = hint.layoutInput.text.text
        compose.runOnIdle { value = label }
        val initial = layout("chat-editor")
        val style = initial.layoutInput.style
        for (s in listOf(hintStyle, style)) {
            assertEquals(16.sp, s.fontSize)
            assertEquals(24.sp, s.lineHeight)
            assertEquals(FontWeight.Normal, s.fontWeight)
            assertTrue(s.shadow == null || s.shadow == Shadow.None)
            assertEquals(1f, s.color.alpha, 0f)
            val a = s.color.luminance()
            val b = scheme.surfaceContainerHigh.luminance()
            val contrast = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
            val minimum = if (s == hintStyle) 5f else 7.5f
            assertTrue("Editor contrast $contrast below $minimum (dark=$dark)", contrast >= minimum)
        }
        assertEquals(hint.firstBaseline, initial.firstBaseline, 1f)
        val body = style.color.luminance()
        val muted = hintStyle.color.luminance()
        assertTrue(if (dark) body > muted && body < 1f else body < muted && body > 0f)
        fun assertStable() {
            val current = layout("chat-editor")
            assertEquals(style, current.layoutInput.style)
            assertEquals(initial.firstBaseline, current.firstBaseline, 1f)
        }
        compose.runOnIdle { keyboardRequest = 1 }
        compose.mainClock.advanceTimeBy(64)
        editor.assertIsFocused()
        assertStable()
        editor.performTextInput("还是")
        editor.performTextInput("ABC123")
        editor.assertTextEquals("还是ABC123$label")
        compose.runOnIdle { keyboardRequest = -2 }
        editor.assertIsFocused()
        assertStable()
        compose.onNodeWithTag("expand-editor").performClick()
        assertStable()
        compose.onNodeWithTag("collapse-editor").performClick()
        assertStable()
    }

    @Test fun previewMatchesLiveToolbarWhileRemainingNonInteractive() {
        var preview by mutableStateOf(false)
        var value by mutableStateOf("消息")
        var loading by mutableStateOf(false)
        var dark by mutableStateOf(false)
        compose.setContent { MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme()
            else androidx.compose.material3.lightColorScheme()) {
            ChatInputBar(value, {}, {}, {}, "test", loading, modelName = "claude", thinkingEnabled = true,
                previewOnly = preview, applyWindowInsets = false)
        } }
        fun snapshot(tag: String): List<androidx.compose.ui.graphics.Color> {
            val map = compose.onNodeWithTag(tag, useUnmergedTree = true).captureToImage().toPixelMap()
            return buildList {
                for (y in 2 until map.height - 2 step 3) for (x in 2 until map.width - 2 step 3) add(map[x,y])
            }
        }
        val tags = listOf("model-picker-button", "thinking-effort-button", "attach-menu-button", "send-button")
        for (night in listOf(false, true)) {
            compose.runOnIdle { dark = night; preview = false; loading = false; value = "消息" }
            val live = tags.associateWith { snapshot(it) }
            compose.runOnIdle { preview = true }
            tags.forEach {
                compose.onNodeWithTag(it, useUnmergedTree = true).assertIsNotEnabled()
                assertEquals(it, live.getValue(it), snapshot(it))
            }
            compose.runOnIdle { preview = false; value = "" }
            compose.onNodeWithTag("send-button").assertIsNotEnabled()
            val empty = snapshot("send-button")
            assertNotEquals(live.getValue("send-button"), empty)
            compose.runOnIdle { loading = true }
            compose.onNodeWithTag("stop-button-content", useUnmergedTree = true).assertIsDisplayed()
            assertNotEquals(empty, snapshot("send-button"))
        }
    }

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