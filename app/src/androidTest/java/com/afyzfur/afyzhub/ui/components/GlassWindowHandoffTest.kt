package com.afyzfur.afyzhub.ui.components

import android.os.Build
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import com.afyzfur.afyzhub.ui.chat.ThinkingEffortSheet
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class GlassWindowHandoffTest {
    @get:Rule val compose = createComposeRule()

    @Test fun realPanelLaunchPreservesBackdropAfterEditorFocusLight() = checkRealPanelLaunch(false)
    @Test fun realPanelLaunchPreservesBackdropAfterEditorFocusDark() = checkRealPanelLaunch(true)

    private fun checkRealPanelLaunch(dark: Boolean) {
        val haze = HazeState()
        var pending by mutableStateOf<String?>(null)
        var opened by mutableStateOf<String?>(null)
        var simulatedIme by mutableStateOf(false)
        var hides = 0
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                val focus = androidx.compose.ui.platform.LocalFocusManager.current
                val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                CompositionLocalProvider(LocalGlassState provides haze, LocalGlassEnabled provides true) {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().glassSource(0f).background(Color(0xFF304860)))
                        com.afyzfur.afyzhub.ui.chat.ChatInputBar("Editable focus", {}, {}, {}, "Provider", false,
                            modelName = "gpt-4o", onPickModel = { pending = "model" },
                            onOpenThinkingSettings = { pending = "thinking" }, floating = true,
                            applyWindowInsets = false, modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
                    }
                    com.afyzfur.afyzhub.ui.chat.InputPanelLaunchEffect(pending, simulatedIme,
                        { focus.clearFocus(); keyboard?.hide(); hides++ }, { opened = it; pending = null })
                    if (opened == "thinking") com.afyzfur.afyzhub.ui.chat.ThinkingEffortSheet(
                        true, ThinkingEffort.HIGH, false, {}, {}, {}, { opened = null })
                    if (opened == "model") com.afyzfur.afyzhub.ui.chat.FloatingPanel(
                        { opened = null }, bottom = true, wide = true, tag = "model-picker-popup") {
                        Text("Model integration window", Modifier.padding(24.dp))
                    }
                }
            }
        }
        val plate = compose.onNodeWithTag("chat-input-surface", useUnmergedTree = true)
        compose.waitForIdle()
        val source = haze.areas.first { it.zIndex == 0f }
        val layer = source.contentLayer
        assertNotNull("Backdrop is recorded before user input", layer)
        compose.onNodeWithText("Editable focus").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Editable focus").assertIsFocused()
        assertSame("Acquiring focus cannot detach or recreate the background source", source, haze.areas.first { it.zIndex == 0f })
        assertSame("Keyboard/focus recomposition retains the recorded layer", layer, source.contentLayer)
        compose.mainClock.autoAdvance = false
        repeat(2) { index ->
            compose.runOnIdle { simulatedIme = true }
            val tag = if (index == 0) "thinking-effort-button" else "model-picker-button"
            compose.onNodeWithTag(tag, useUnmergedTree = true).performTouchInput { click() }
            compose.mainClock.advanceTimeBy(32)
            compose.runOnIdle { assertNull("Do not open while keyboard is still visible", opened); assertTrue("Hide request delivered before opening", hides > index) }
            compose.runOnIdle { simulatedIme = false }
            compose.mainClock.advanceTimeBy(500)
            compose.onNodeWithTag(if (index == 0) "thinking-sheet" else "model-picker-popup").assertIsDisplayed()
            assertSame("Real HazeDialog launch retains source layer", layer, source.contentLayer)
            compose.runOnIdle { opened = null }
            compose.mainClock.advanceTimeBy(200)
            plate.assertIsDisplayed()
            val pixels = plate.captureToImage().toPixelMap()
            val patch = pixels[pixels.width * 3 / 4, pixels.height / 2]
            assertTrue("Input material never clears to a transparent/black frame after window handoff", patch.alpha > 0.99f)
            assertSame(layer, source.contentLayer)
        }
        compose.mainClock.autoAdvance = true
    }
}
