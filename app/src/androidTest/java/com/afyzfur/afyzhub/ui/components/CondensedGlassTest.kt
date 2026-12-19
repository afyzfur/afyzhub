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
import androidx.compose.ui.graphics.asAndroidPath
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

class CondensedGlassTest {
    @get:Rule val compose = createComposeRule()

    @Test fun backdropUpdatesWithoutBlurringOrBlockingForegroundAndSwitchRestoresOldStyle() {
        var enabled by mutableStateOf(true)
        var sourceColor by mutableStateOf(Color.Red)
        var clicks = 0
        compose.setContent { MaterialTheme {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides enabled) {
                Box(Modifier.size(240.dp)) {
                    Box(Modifier.fillMaxSize().glassSource(0f).background(sourceColor))
                    Box(Modifier.fillMaxSize().testTag("sample")
                        .condensedGlass(RoundedCornerShape(24.dp)).clickable { clicks++ }) {
                        Text("前景保持清晰", Modifier.padding(40.dp))
                    }
                }
            }
        } }
        compose.onNodeWithTag("sample").assert(SemanticsMatcher.expectValue(GlassBlurSupported, Build.VERSION.SDK_INT >= 32))
        val first = compose.onNodeWithTag("sample").captureToImage().toPixelMap()
        compose.runOnIdle { sourceColor = Color.Blue }
        compose.waitForIdle()
        val second = compose.onNodeWithTag("sample").captureToImage().toPixelMap()
        if (Build.VERSION.SDK_INT >= 32) {
            val a = first[first.width/2, first.height*3/4]
            val b = second[second.width/2, second.height*3/4]
            assertTrue("The glass must sample the actual changing background", a.red > b.red + 0.08f && b.blue > a.blue + 0.08f)
        }
        compose.onNodeWithText("前景保持清晰").assertIsDisplayed()
        compose.onNodeWithTag("sample").performTouchInput { down(center); moveTo(center + androidx.compose.ui.geometry.Offset(20f, 0f)) }
        compose.onNodeWithTag("sample").assert(SemanticsMatcher.expectValue(GlassPressed, true))
        compose.onNodeWithTag("sample").performTouchInput { up() }
        compose.waitForIdle()
        compose.onNodeWithTag("sample").assert(SemanticsMatcher.expectValue(GlassPressed, false))
        compose.onNodeWithTag("sample").performClick()
        compose.runOnIdle { assertTrue(clicks > 0); enabled = false }
        compose.onNodeWithTag("sample").assert(SemanticsMatcher("disabled has no material semantics") { !it.config.contains(GlassPressed) })
    }

    @Test fun materialStaysIdleWithoutTimerAnimation() {
        compose.setContent { MaterialTheme {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                Box(Modifier.size(200.dp)) {
                    Box(Modifier.fillMaxSize().glassSource(0f).background(Color.Green))
                    Box(Modifier.fillMaxSize().testTag("idle").condensedGlass(RoundedCornerShape(24.dp)))
                }
            }
        } }
        val a = compose.onNodeWithTag("idle").captureToImage().toPixelMap()
        compose.mainClock.advanceTimeBy(4000)
        val b = compose.onNodeWithTag("idle").captureToImage().toPixelMap()
        for (y in 5 until a.height-5 step 15) for (x in 5 until a.width-5 step 15) assertEquals(a[x,y],b[x,y])
    }

    @Test fun actualThinkingPopupSamplesOtherWindowAndKeepsControlsWorking() {
        var color by mutableStateOf(Color.Red)
        var effort by mutableStateOf(ThinkingEffort.LOW)
        var opened by mutableStateOf(true)
        compose.setContent { MaterialTheme {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                Box(Modifier.fillMaxSize().glassSource(0f).background(color))
                if (opened) ThinkingEffortSheet(true, effort, false, {}, { effort = it }, {}, { opened = false })
            }
        } }
        compose.waitForIdle()
        val a = compose.onNodeWithTag("thinking-sheet").captureToImage().toPixelMap()
        compose.runOnIdle { color = Color.Blue }
        compose.waitForIdle()
        val b = compose.onNodeWithTag("thinking-sheet").captureToImage().toPixelMap()
        if (Build.VERSION.SDK_INT >= 32) {
            var changed = 0
            for (y in 8 until a.height-8 step 8) for (x in 8 until a.width-8 step 8) if (a[x,y] != b[x,y]) changed++
            assertTrue("Popup must sample the host window, not use a fake backdrop", changed > 100)
        }
        compose.onNodeWithTag("effort-max").performClick()
        compose.runOnIdle { assertEquals(ThinkingEffort.MAX, effort) }
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("input keyevent 4").use { descriptor ->
                java.io.FileInputStream(descriptor.fileDescriptor).use { it.readBytes() }
            }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(260)
        compose.waitForIdle()
        compose.onNodeWithTag("thinking-sheet").assertDoesNotExist()
    }

    @Test fun enhancedInputAdmitsMessagesButNormalGlassOnlySamplesWallpaperAndControlsStayOpaque() {
        var enhanced by mutableStateOf(false)
        var messageColor by mutableStateOf(Color.Blue)
        var value by mutableStateOf("Editable input")
        var strength by mutableStateOf(0.85f)
        var sends = 0
        compose.setContent { MaterialTheme {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                Box(Modifier.fillMaxWidth().testTag("merged-input")) {
                    Box(Modifier.matchParentSize().glassSource(0f).background(Color.Red))
                    Box(Modifier.matchParentSize().glassSource(1f).background(messageColor))
                    com.afyzfur.afyzhub.ui.chat.ChatInputBar(value = value, onValueChange = { value = it },
                        onSend = { sends++ }, onStop = {}, providerLabel = "test", modelName = "test",
                        isLoading = false, thinkingEnabled = true, transparent = true,
                        seeThrough = strength, floating = true, deepSeeThrough = enhanced,
                        applyWindowInsets = false)
                }
            }
        } }
        fun pixels() = compose.onNodeWithTag("chat-input-surface").captureToImage().toPixelMap()
        fun differences(a: androidx.compose.ui.graphics.PixelMap, b: androidx.compose.ui.graphics.PixelMap): Int {
            var result = 0
            for (y in 8 until a.height-8 step 4) for (x in 8 until a.width-8 step 4)
                if (a[x,y] != b[x,y]) result++
            return result
        }
        val normal = pixels()
        val controls = compose.onNodeWithTag("thinking-effort-button").captureToImage().toPixelMap()
        compose.runOnIdle { messageColor = Color.Green }
        val normalChangedMessage = pixels()
        if (Build.VERSION.SDK_INT >= 32)
            assertEquals("Normal material must not include z1 messages", 0, differences(normal, normalChangedMessage))
        compose.runOnIdle { enhanced = true }
        val deep = pixels()
        val deepControls = compose.onNodeWithTag("thinking-effort-button").captureToImage().toPixelMap()
        assertEquals("Thinking control center keeps identical accent", controls[controls.width/2, controls.height/2],
            deepControls[deepControls.width/2, deepControls.height/2])
        compose.runOnIdle { messageColor = Color.Blue }
        val deepChangedMessage = pixels()
        if (Build.VERSION.SDK_INT >= 32)
            assertTrue("Enhanced material must include actual z1 message changes", differences(deep, deepChangedMessage) > 100)
        compose.runOnIdle { strength = 0.2f }
        assertTrue("Strength must continue affecting enhanced glass", differences(deepChangedMessage, pixels()) > 100)
        compose.onNodeWithText("Editable input").performTextInput(" edited")
        compose.runOnIdle { assertTrue(value.contains("edited")) }
        compose.onNodeWithTag("send-button").performClick()
        compose.runOnIdle { assertEquals(1, sends) }
        compose.runOnIdle { enhanced = false }
        compose.onNodeWithTag("chat-input-surface").assertIsDisplayed()
    }

    @Test fun fullTransparencyHasNoExtraFogAndEditorAndPlaceholderStayVisibleInAllModes() {
        var glass by mutableStateOf(true)
        var deep by mutableStateOf(false)
        var showInput by mutableStateOf(false)
        var value by mutableStateOf("VISIBLE")
        var strength by mutableStateOf(1f)
        compose.setContent { MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme()) {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides glass) {
                Box(Modifier.fillMaxWidth().height(190.dp).testTag("clarity-backdrop")) {
                    androidx.compose.foundation.Canvas(Modifier.matchParentSize().glassSource(0f)) {
                        val tile = 10.dp.toPx()
                        for (row in 0..(size.height / tile).toInt()) for (col in 0..(size.width / tile).toInt()) {
                            drawRect(if ((row + col) % 2 == 0) Color(0xFF193F53) else Color(0xFF59281C),
                                topLeft = androidx.compose.ui.geometry.Offset(col * tile, row * tile),
                                size = androidx.compose.ui.geometry.Size(tile, tile))
                        }
                    }
                    if (showInput) com.afyzfur.afyzhub.ui.chat.ChatInputBar(value = value, onValueChange = { value = it },
                        onSend = {}, onStop = {}, providerLabel = "test", isLoading = false,
                        floating = true, transparent = true, deepSeeThrough = deep, seeThrough = strength,
                        previewOnly = true, applyWindowInsets = false)
                }
            }
        } }
        fun pixels() = compose.onNodeWithTag("clarity-backdrop").captureToImage().toPixelMap()
        fun brightGlyphs(image: androidx.compose.ui.graphics.PixelMap): Int {
            // Editor text line only; no edge, model icon, thinking or send control can satisfy this.
            val d = compose.density.density
            var count = 0
            for (y in (22*d).toInt() until (49*d).toInt())
                for (x in (31*d).toInt() until (195*d).toInt()) {
                    val c = image[x,y]
                    if (c.red > 0.65f && c.green > 0.65f && c.blue > 0.65f) count++
                }
            return count
        }
        for (material in listOf(false, true)) for (enhanced in listOf(false, true)) {
            compose.runOnIdle { glass = material; deep = enhanced; showInput = false; value = "VISIBLE"; strength = 1f }
            val backdrop = pixels()
            compose.runOnIdle { showInput = true }
            val clear = pixels()
            val d = compose.density.density
            var error = 0f
            var samples = 0
            for (y in (24*d).toInt() until (46*d).toInt() step 2)
                for (x in (clear.width * 0.68f).toInt() until (clear.width * 0.85f).toInt() step 2) {
                    val a = backdrop[x,y]; val b = clear[x,y]
                    error += kotlin.math.abs(a.red-b.red) + kotlin.math.abs(a.green-b.green) + kotlin.math.abs(a.blue-b.blue)
                    samples++
                }
            assertTrue("100% must preserve backdrop detail (glass=$material deep=$enhanced), error=" + error/samples,
                error/samples < 0.04f)
            assertTrue("Typed text must remain visible at 100% (glass=$material deep=$enhanced)", brightGlyphs(clear) > 30)
            compose.runOnIdle { value = "" }
            assertTrue("Placeholder must remain visible at 100%", brightGlyphs(pixels()) > 30)
            compose.runOnIdle { strength = 0.2f }
            val tinted = pixels()
            assertNotEquals("Lower strength still changes the backing", clear[clear.width*3/4, (30*d).toInt()],
                tinted[tinted.width*3/4, (30*d).toInt()])
        }
    }

    @Test fun floatingMaterialIsContinuousAcrossContentInsetsInLightAndDarkThemes() {
        var dark by mutableStateOf(false)
        var inset by mutableStateOf(20.dp)
        compose.setContent { MaterialTheme(colorScheme = if (dark)
            androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                Box(Modifier.fillMaxSize().glassSource(0f).background(Color(0xFF397A63)))
                com.afyzfur.afyzhub.ui.chat.FloatingPanel({}, bottom = true, wide = true,
                    tag = "seam-panel") {
                    Box(Modifier.fillMaxWidth().height(260.dp).padding(inset))
                }
            }
        } }
        fun pixels(): androidx.compose.ui.graphics.PixelMap {
            compose.mainClock.advanceTimeBy(260)
            compose.waitForIdle()
            compose.onNodeWithTag("seam-panel").assert(SemanticsMatcher.expectValue(
                com.afyzfur.afyzhub.ui.chat.PanelOpacity, 1f))
            return compose.onNodeWithTag("seam-panel").captureToImage().toPixelMap()
        }
        for (theme in listOf(false, true)) {
            compose.runOnIdle { dark = theme; inset = 20.dp }
            val padded = pixels()
            val dp = compose.density.density
            // A uniform source must stay continuous across the 20dp content inset, not
            // produce the sharp rectangular change in the user's model/thinking screenshots.
            val y = padded.height / 2
            fun distance(a: Color, b: Color) = kotlin.math.abs(a.red-b.red) +
                kotlin.math.abs(a.green-b.green) + kotlin.math.abs(a.blue-b.blue)
            for (side in listOf(false, true)) {
                val inner = if (side) padded.width-(23*dp).toInt() else (23*dp).toInt()
                val outer = if (side) padded.width-(17*dp).toInt() else (17*dp).toInt()
                assertTrue("No inner rectangular edge (dark=$theme side=$side dims=${padded.width}x${padded.height} dp=$dp inner=${padded[inner,y]} outer=${padded[outer,y]})",
                    distance(padded[inner,y], padded[outer,y]) < 0.04f)
            }
            compose.runOnIdle { inset = 0.dp }
            val unpadded = pixels()
            for (py in 12 until padded.height-12 step 13)
                for (px in 12 until padded.width-12 step 13)
                    assertTrue("Content padding must not resize or tint the plate", distance(padded[px,py], unpadded[px,py]) < 0.02f)
        }
    }

    @Test fun restingInputRimRemainsVisibleOnRightInBothThemes() {
        var dark by mutableStateOf(false)
        compose.setContent { MaterialTheme(colorScheme = if (dark)
            androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                Box(Modifier.fillMaxWidth().background(Color(0xFF202020))) {
                    Box(Modifier.matchParentSize().glassSource(0f).background(Color(0xFF202020)))
                    com.afyzfur.afyzhub.ui.chat.ChatInputBar(value = "", onValueChange = {}, onSend = {},
                        onStop = {}, providerLabel = "", isLoading = false, transparent = true,
                        seeThrough = 1f, floating = true, previewOnly = true, applyWindowInsets = false)
                }
            }
        } }
        for (theme in listOf(false, true)) {
            compose.runOnIdle { dark = theme }
            val image = compose.onNodeWithTag("chat-input-surface").captureToImage().toPixelMap()
            val y = image.height / 2
            var brightest = 0f
            for (x in image.width-4 until image.width) {
                val c = image[x,y]
                brightest = maxOf(brightest, (c.red+c.green+c.blue)/3f)
            }
            assertTrue("Resting right edge should be brighter than backdrop (dark=$theme)", brightest > 0.14f)
        }
    }

    @Test fun modelAndThinkingPlateStrengthIsIndependentAndForegroundRemainsReadable() {
        var model by mutableStateOf(0f)
        var thinking by mutableStateOf(0f)
        var modelPanel by mutableStateOf(true)
        compose.setContent { MaterialTheme {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true,
                com.afyzfur.afyzhub.ui.chat.LocalPanelAppearance provides
                    com.afyzfur.afyzhub.data.settings.ChatAppearance(modelPanelSeeThrough = model,
                        thinkingPanelSeeThrough = thinking)) {
                Box(Modifier.fillMaxSize().glassSource(0f).background(Color.Red))
                androidx.compose.runtime.key(modelPanel) {
                    com.afyzfur.afyzhub.ui.chat.FloatingPanel({}, bottom = true, wide = true,
                        tag = if (modelPanel) "model-picker-popup" else "thinking-sheet") {
                        Text("Readable panel", Modifier.padding(40.dp))
                    }
                }
            }
        } }
        fun plate(): androidx.compose.ui.graphics.PixelMap {
            compose.mainClock.advanceTimeBy(300)
            return compose.onNodeWithTag(if (modelPanel) "model-picker-popup" else "thinking-sheet")
                .captureToImage().toPixelMap()
        }
        fun center(image: androidx.compose.ui.graphics.PixelMap) = image[image.width/2, image.height-10]
        val modelOpaque = center(plate())
        compose.runOnIdle { thinking = 1f }
        assertEquals("Thinking preference must not change model panel", modelOpaque, center(plate()))
        compose.runOnIdle { model = 1f }
        assertNotEquals("Model strength must change actual plate pixels", modelOpaque, center(plate()))
        compose.onNodeWithText("Readable panel").assertIsDisplayed()
        compose.runOnIdle { modelPanel = false }
        val thinkingClear = center(plate())
        compose.runOnIdle { thinking = 0f }
        assertNotEquals("Thinking strength must change actual plate pixels", thinkingClear, center(plate()))
        compose.onNodeWithText("Readable panel").assertIsDisplayed()
    }

    @Test fun scrimFadesWithPanelAndNativeDimIsDisabled() {
        var open by mutableStateOf(false)
        var dismisses = 0
        var panelWindow: android.view.Window? = null
        compose.setContent { MaterialTheme {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                Box(Modifier.fillMaxSize().glassSource(0f).background(Color.White))
                if (open) com.afyzfur.afyzhub.ui.chat.FloatingPanel(
                    onDismiss = { open = false; dismisses++ }, bottom = true, tag = "fade-panel"
                ) {
                    val close = com.afyzfur.afyzhub.ui.chat.LocalDismissFloatingPanel.current
                    val view = androidx.compose.ui.platform.LocalView.current
                    SideEffect { panelWindow = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window }
                    androidx.compose.material3.TextButton(onClick = close) { Text("Close fade") }
                }
            }
        } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { open = true }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        val panel = compose.onNodeWithTag("fade-panel")
        panel.assertExists()
        fun opacity() = panel.fetchSemanticsNode().config[com.afyzfur.afyzhub.ui.chat.PanelOpacity]
        var frames = 0
        while (opacity() == 0f && frames++ < 30) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        assertTrue("Enter must render an intermediate opacity: ${opacity()}", opacity() > 0f && opacity() < 1f)
        val scrim = compose.onNodeWithTag("floating-panel-scrim", useUnmergedTree = true)
        assertEquals(opacity() * 0.32f, scrim.fetchSemanticsNode().config[com.afyzfur.afyzhub.ui.chat.ScrimOpacity], 0.001f)
        compose.mainClock.advanceTimeBy(260)
        assertEquals(1f, opacity(), 0.001f)
        compose.runOnIdle {
            assertEquals(0, requireNotNull(panelWindow).attributes.flags and android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        compose.onNodeWithText("Close fade").performClick()
        compose.mainClock.advanceTimeBy(48)
        assertTrue("Exit must render intermediate opacity: ${opacity()}", opacity() > 0f && opacity() < 1f)
        assertEquals(opacity() * 0.32f, scrim.fetchSemanticsNode().config[com.afyzfur.afyzhub.ui.chat.ScrimOpacity], 0.001f)
        assertEquals(0, dismisses)
        compose.mainClock.advanceTimeBy(260)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        panel.assertDoesNotExist()
        assertEquals(1, dismisses)
    }

    @Test fun inputBoundsReportActualPlateAndUpdateForFloatingLayoutAndDispose() {
        var bounds: androidx.compose.ui.geometry.Rect? = null
        var floating by mutableStateOf(false)
        var visible by mutableStateOf(true)
        val report: (androidx.compose.ui.geometry.Rect?) -> Unit = { bounds = it }
        compose.setContent { MaterialTheme {
            CompositionLocalProvider(com.afyzfur.afyzhub.ui.chat.LocalInputSurfaceBounds provides report) {
                Box(Modifier.fillMaxSize()) {
                    if (visible) com.afyzfur.afyzhub.ui.chat.ChatInputBar(
                        value = "Editable", onValueChange = {}, onSend = {}, onStop = {},
                        providerLabel = "Model", isLoading = false, floating = floating,
                        previewOnly = true, applyWindowInsets = false,
                        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
                }
            }
        } }
        compose.waitForIdle()
        val full = requireNotNull(bounds)
        assertTrue(full.width > 0f && full.height > 0f)
        compose.runOnIdle { floating = true }
        compose.waitForIdle()
        val inset = requireNotNull(bounds)
        assertTrue("Exclude the plate, not its outer floating margin", inset.left > full.left && inset.right < full.right)
        assertTrue(inset.contains(inset.center))
        assertFalse(inset.contains(androidx.compose.ui.geometry.Offset(inset.left - 1f, inset.center.y)))
        compose.runOnIdle { visible = false }
        compose.waitForIdle()
        assertNull("Detached input must clear its bounds", bounds)
    }

    @Test fun floatingPreviewChangesLiveAndKeepsIndependentStrengthsInLightTheme() = checkFloatingPreview(false)
    @Test fun floatingPreviewChangesLiveAndKeepsIndependentStrengthsInDarkTheme() = checkFloatingPreview(true)

    private fun checkFloatingPreview(dark: Boolean) {
        var model by mutableStateOf(0f)
        var thinking by mutableStateOf(0f)
        var glass by mutableStateOf(true)
        var savedModel = 0f
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                Column(Modifier.fillMaxSize()) {
                    com.afyzfur.afyzhub.ui.settings.FloatingPanelsPreview(
                        com.afyzfur.afyzhub.data.settings.ChatAppearance(condensedGlass = glass,
                            modelPanelSeeThrough = model, thinkingPanelSeeThrough = thinking))
                    com.afyzfur.afyzhub.ui.settings.AppearancePercentSlider(
                        title = "Preview strength", value = savedModel, hint = "Live",
                        onPreview = { if (it != null) model = it }, onChange = { savedModel = it; model = it })
                }
            }
        }
        fun pixels() = compose.onNodeWithTag("preview-floating-plate").captureToImage().toPixelMap()
        fun difference(a: androidx.compose.ui.graphics.PixelMap, b: androidx.compose.ui.graphics.PixelMap): Int {
            var changed = 0
            for (y in 8 until a.height-8 step 4) for (x in 8 until a.width-8 step 4) {
                val c = a[x,y]; val d = b[x,y]
                if (kotlin.math.abs(c.red-d.red)+kotlin.math.abs(c.green-d.green)+kotlin.math.abs(c.blue-d.blue) > 0.08f) changed++
            }
            return changed
        }
        val opaque = pixels()
        compose.onNodeWithTag("appearance-slider-Preview strength").performTouchInput {
            down(center); moveTo(androidx.compose.ui.geometry.Offset(width-1f, center.y))
        }
        compose.waitForIdle()
        val dragging = pixels()
        assertEquals("No disk/save callback before release", 0f, savedModel, 0f)
        assertTrue("Dragging must immediately change rendered model plate", difference(opaque, dragging) > 20)
        compose.onNodeWithTag("appearance-slider-Preview strength").performTouchInput { up() }
        compose.runOnIdle { assertTrue(savedModel > 0.9f) }
        compose.onNodeWithTag("preview-select-thinking").performClick()
        val thinkingOpaque = pixels()
        compose.runOnIdle { thinking = 1f }
        compose.waitForIdle()
        val thinkingClear = pixels()
        assertTrue("Thinking strength changes its own plate", difference(thinkingOpaque, thinkingClear) > 20)
        compose.onNodeWithTag("effort-max").performClick()
        val effortUpdated = pixels()
        assertTrue("Effort selection updates while panel is previewed", difference(thinkingClear, effortUpdated) > 0)
        compose.onNodeWithTag("preview-select-model").performClick()
        val modelBefore = pixels()
        compose.onNodeWithTag("preview-select-thinking").performClick()
        val thinkingAfter = pixels()
        assertTrue("Thinking opacity remains after switching tabs", difference(thinkingClear, thinkingAfter) > 0)
        compose.onNodeWithTag("preview-select-model").performClick()
        assertEquals("Switching preview targets must keep model plate stable", 0, difference(modelBefore, pixels()))
        compose.runOnIdle { glass = false; model = 0f }
        val plainOpaque = pixels()
        compose.runOnIdle { model = 1f }
        assertTrue("Preview also reflects non-glass transparency", difference(plainOpaque, pixels()) > 20)
        compose.onNodeWithText("✓  GPT-4o").assertIsDisplayed()
    }

    @Test fun contactFillFollowsInsidePlateAndFadesWithoutTintingForegroundLight() = checkContactFill(false)
    @Test fun contactFillFollowsInsidePlateAndFadesWithoutTintingForegroundDark() = checkContactFill(true)

    private fun checkContactFill(dark: Boolean) {
        val background = Color(0xFF405570)
        val foreground = Color(0xFFDA3050)
        var clicks = 0
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                val state = remember { HazeState() }
                CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                    Box(Modifier.size(280.dp, 180.dp)) {
                        Box(Modifier.fillMaxSize().glassSource(0f).background(background))
                        Box(Modifier.fillMaxSize().testTag("contact-plate")
                            .condensedGlass(RoundedCornerShape(24.dp), transparency = 1f, adjustable = true)) {
                            Box(Modifier.align(androidx.compose.ui.Alignment.TopCenter).padding(top = 12.dp)
                                .size(24.dp).background(foreground).clickable { clicks++ }.testTag("contact-control"))
                        }
                    }
                }
            }
        }
        val node = compose.onNodeWithTag("contact-plate")
        fun image() = node.captureToImage().toPixelMap()
        fun luminanceAt(p: androidx.compose.ui.graphics.PixelMap, x: Float, y: Float): Float {
            val c = p[(p.width*x).toInt(),(p.height*y).toInt()]
            return (c.red + c.green + c.blue)/3f
        }
        val idle = image()
        node.performTouchInput { down(androidx.compose.ui.geometry.Offset(width*0.25f,height*0.65f)) }
        compose.mainClock.advanceTimeBy(500)
        val left = image()
        assertTrue("Centre must react, not only rim", luminanceAt(left,0.25f,0.65f) > luminanceAt(idle,0.25f,0.65f)+0.025f)
        assertTrue("Contact should be localized", luminanceAt(left,0.25f,0.65f)>luminanceAt(left,0.75f,0.65f)+0.01f)
        node.performTouchInput { moveTo(androidx.compose.ui.geometry.Offset(width*0.75f,height*0.65f)) }
        compose.mainClock.advanceTimeBy(500)
        val right = image()
        assertTrue("Interior light follows the finger", luminanceAt(right,0.75f,0.65f)>luminanceAt(right,0.25f,0.65f)+0.01f)
        // No hard rectangular boundary across the interior radial field.
        val y = (right.height*0.65f).toInt()
        for (x in right.width/5 until right.width*4/5-1) {
            val a=right[x,y];val b=right[x+1,y]
            assertTrue("No interior seam", kotlin.math.abs(a.red-b.red)+kotlin.math.abs(a.green-b.green)+kotlin.math.abs(a.blue-b.blue)<0.035f)
        }
        val control=compose.onNodeWithTag("contact-control").captureToImage().toPixelMap()
        assertEquals("Foreground must not receive glass tint",foreground,control[control.width/2,control.height/2])
        node.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1000)
        val released = image()
        assertEquals("Clear idle endpoint restored",luminanceAt(idle,0.5f,0.65f),luminanceAt(released,0.5f,0.65f),0.005f)
        compose.onNodeWithTag("contact-control").performClick()
        compose.runOnIdle { assertEquals(1,clicks) }
    }

    @Test fun unifiedPreviewShowsOneCanvasAndSelectedTargetsLight() = checkUnifiedPreview(false)
    @Test fun unifiedPreviewShowsOneCanvasAndSelectedTargetsDark() = checkUnifiedPreview(true)
    private fun checkUnifiedPreview(dark: Boolean) {
        var target by mutableStateOf(0)
        var strength by mutableStateOf(0f)
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                Column(Modifier.fillMaxSize().widthIn(max = 360.dp)) {
                    com.afyzfur.afyzhub.ui.settings.AppearanceLivePreview(
                        section = com.afyzfur.afyzhub.ui.settings.AppearanceSection.INPUT,
                        appearance = com.afyzfur.afyzhub.data.settings.ChatAppearance(modelPanelSeeThrough = strength),
                        target = target, onTargetChange = { target = it })
                    Box(Modifier.fillMaxWidth().weight(1f).testTag("controls-space"))
                }
            }
        }
        compose.onAllNodesWithTag("appearance-preview-card").assertCountEquals(1)
        compose.onNodeWithTag("preview-input-bar").assertIsDisplayed()
        val available = compose.onNodeWithTag("controls-space").fetchSemanticsNode().boundsInRoot.height
        assertTrue("Preview must leave useful control space", available > 100f)
        compose.onNodeWithTag("preview-target-1").performClick().assertIsSelected()
        compose.onNodeWithTag("preview-input-bar").assertDoesNotExist()
        compose.onAllNodesWithTag("preview-floating-plate").assertCountEquals(1)
        compose.onAllNodesWithText("AfyzHub · 背景内容预览").assertCountEquals(0)
        val opaque = compose.onNodeWithTag("preview-floating-plate").captureToImage().toPixelMap()
        compose.runOnIdle { strength = 1f }
        val clear = compose.onNodeWithTag("preview-floating-plate").captureToImage().toPixelMap()
        assertNotEquals(opaque[opaque.width/2,opaque.height-10],clear[clear.width/2,clear.height-10])
        compose.onNodeWithTag("preview-target-2").performClick().assertIsSelected()
        compose.onNodeWithTag("effort-track").assertIsDisplayed()
        compose.onNodeWithTag("preview-target-0").performClick().assertIsSelected()
        compose.onNodeWithTag("preview-input-bar").assertIsDisplayed()
        compose.onNodeWithTag("preview-floating-plate").assertDoesNotExist()
    }
    @Test fun compactPreviewHasNoCroppedControlsLight() = checkCompactPreview(false, 1f)
    @Test fun compactPreviewHasNoCroppedControlsDarkLargeFont() = checkCompactPreview(true, 1.5f)

    private fun checkCompactPreview(dark: Boolean, fontScale: Float) {
        var target by mutableStateOf(0)
        var floating by mutableStateOf(true)
        compose.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
                androidx.compose.ui.unit.Density(density.density, fontScale)) {
                MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                    Column(Modifier.width(320.dp).height(600.dp)) {
                        com.afyzfur.afyzhub.ui.settings.AppearanceLivePreview(
                            com.afyzfur.afyzhub.ui.settings.AppearanceSection.INPUT,
                            com.afyzfur.afyzhub.data.settings.ChatAppearance(inputBarFloating = floating,
                                condensedGlass = true, inputBarDeepSeeThrough = true),
                            target = target, onTargetChange = { target = it })
                        com.afyzfur.afyzhub.ui.settings.AppearanceControlsViewport(Modifier.weight(1f)) {
                            Box(Modifier.fillMaxWidth().height(700.dp).background(Color.Magenta))
                        }
                    }
                }
            }
        }
        fun bounds(tag: String): androidx.compose.ui.geometry.Rect {
            val node = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
            val c = node.layoutInfo.coordinates
            return androidx.compose.ui.geometry.Rect(c.localToRoot(androidx.compose.ui.geometry.Offset.Zero),
                c.localToRoot(androidx.compose.ui.geometry.Offset(c.size.width.toFloat(), c.size.height.toFloat())))
        }
        fun inside(parent: String, child: String) {
            val p = bounds(parent); val c = bounds(child)
            assertTrue("$child must fit entirely in $parent: $c vs $p",
                c.left >= p.left - 1 && c.right <= p.right + 1 && c.top >= p.top - 1 && c.bottom <= p.bottom + 1)
        }
        repeat(2) {
            inside("preview-input-bar", "thinking-effort-button")
            inside("preview-input-bar", "send-button")
            inside("appearance-preview-card", "preview-input-bar")
            assertTrue("Toolbar and editor must not overlap", bounds("preview-top-bar").bottom <= bounds("preview-input-bar").top + 1)
            compose.runOnIdle { floating = false }
        }
        val before = compose.onNodeWithTag("appearance-preview-card").captureToImage().toPixelMap()
        compose.onNodeWithTag("appearance-controls-scroll").performTouchInput { swipeUp() }
        val after = compose.onNodeWithTag("appearance-preview-card").captureToImage().toPixelMap()
        assertEquals(before.width, after.width)
        for (y in 0 until before.height step 8) for (x in 0 until before.width step 8) {
            assertEquals("Scrolled settings must not paint over preview", before[x,y], after[x,y])
        }
        for (choice in 1..2) {
            compose.onNodeWithTag("preview-target-$choice").performClick()
            inside("appearance-preview-card", "preview-floating-plate")
            if (choice == 2) inside("preview-floating-plate", "effort-track")
        }
    }

    @Test fun threeContinuousSlidersShareBoundsAndDisplayedPercent() {
        var saved = -1f
        compose.setContent {
            MaterialTheme {
                Column(Modifier.width(320.dp)) {
                    listOf("Model", "Thinking", "Input").forEach { title ->
                        com.afyzfur.afyzhub.ui.settings.AppearancePercentSlider(
                            title = title, value = 0.3f, hint = title, snapToPercent = true,
                            onChange = { saved = it })
                    }
                }
            }
        }
        val tags = listOf("Model", "Thinking", "Input").map { "appearance-slider-$it" }
        val first = compose.onNodeWithTag(tags[0]).fetchSemanticsNode().boundsInRoot
        tags.forEach {
            val node = compose.onNodeWithTag(it)
            val b = node.fetchSemanticsNode().boundsInRoot
            assertEquals(first.left, b.left, 0.5f)
            assertEquals(first.right, b.right, 0.5f)
            val range = node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo]
            assertEquals("Original continuous slider, no ticks", 0, range.steps)
            assertEquals(0.3f, range.current, 0.001f)
        }
        compose.onNodeWithTag(tags[0]).performTouchInput {
            down(center); moveTo(androidx.compose.ui.geometry.Offset(width * 0.61f, center.y)); up()
        }
        compose.runOnIdle {
            assertTrue(saved > 0.3f)
            assertEquals("Saved percent must match thumb", saved * 100, kotlin.math.round(saved * 100), 0.001f)
        }
    }

    @Test fun elasticContactCompressesReboundsAndResetsLight() {
        var clicks = 0
        compose.setContent { MaterialTheme {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                Box(Modifier.size(300.dp, 180.dp)) {
                    Box(Modifier.fillMaxSize().glassSource(0f).background(Color(0xFF405570)))
                    Box(Modifier.fillMaxSize().condensedGlass(RoundedCornerShape(24.dp), 1f, adjustable = true)
                        .testTag("elastic").clickable { clicks++ })
                }
            }
        } }
        val node = compose.onNodeWithTag("elastic")
        fun scale() = node.fetchSemanticsNode().config[GlassContactScale]
        assertEquals(1f, scale(), 0.0001f)
        compose.mainClock.autoAdvance = false
        node.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(100)
        assertTrue("Compression must be subtle and visible", scale() in 0.986f..0.998f)
        compose.mainClock.advanceTimeBy(500)
        node.performTouchInput { up() }
        var bounced = false
        repeat(24) {
            compose.mainClock.advanceTimeBy(16)
            val current = scale()
            assertTrue("Never visibly stretch the editor", current in 0.986f..1.0031f)
            if (current > 1.0001f) bounced = true
        }
        assertTrue("Release must gently overshoot before settling", bounced)
        compose.mainClock.advanceTimeBy(1500)
        assertEquals("No idle deformation", 1f, scale(), 0.0001f)
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { assertEquals("Do not consume click", 1, clicks) }
        node.performTouchInput { down(androidx.compose.ui.geometry.Offset(width*0.8f,height*0.7f)) }
        compose.mainClock.advanceTimeBy(500)
        val pixels = node.captureToImage().toPixelMap()
        fun brightness(x: Float): Float {
            val c=pixels[(pixels.width*x).toInt(),(pixels.height*0.7f).toInt()]
            return c.red+c.green+c.blue
        }
        assertTrue("New contact starts near new finger, not old origin", brightness(0.8f)>brightness(0.2f)+0.03f)
        node.performTouchInput { up() }
    }

    @Test fun idleRimIsSubtleInBothThemesAndHasNoSecondRing() {
        var dark by mutableStateOf(false)
        val background = Color(0xFF405570)
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                val state = remember { HazeState() }
                CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                    Box(Modifier.size(280.dp,180.dp).testTag("soft-rim")) {
                        Box(Modifier.fillMaxSize().background(background).glassSource(0f))
                        Box(Modifier.fillMaxSize().condensedGlass(RoundedCornerShape(24.dp),1f,adjustable=true))
                    }
                }
            }
        }
        repeat(2) {
            val pixels=compose.onNodeWithTag("soft-rim").captureToImage().toPixelMap()
            for (y in 0..2) for (x in pixels.width/3 until pixels.width*2/3) {
                val c=pixels[x,y]
                assertTrue("Idle edge is not an opaque white band", kotlin.math.abs(c.red-background.red)<0.25f)
            }
            val centre=pixels[pixels.width/2,pixels.height/2]
            assertEquals("Keep the fully transparent idle centre",background,centre)
            compose.runOnIdle { dark = true }
        }
    }

    @Test fun uninterruptedDragMovesSurfaceAndLightEveryFrameLight() = checkContinuousDrag(false)
    @Test fun uninterruptedDragMovesSurfaceAndLightEveryFrameDark() = checkContinuousDrag(true)

    private fun checkContinuousDrag(dark: Boolean) {
        var clicks = 0
        val scroll = androidx.compose.foundation.ScrollState(0)
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                val state = remember { HazeState() }
                CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                    Box(Modifier.size(300.dp,260.dp)) {
                        Box(Modifier.fillMaxSize().background(Color(0xFF405570)).glassSource(0f))
                        Box(Modifier.padding(30.dp).fillMaxSize().testTag("drag-observer")
                            .condensedGlass(RoundedCornerShape(24.dp),1f,adjustable=true)) {
                            Box(Modifier.fillMaxSize().testTag("moving-child"))
                            Column(Modifier.fillMaxWidth().height(80.dp).verticalScroll(scroll).testTag("inner-scroll")) {
                                repeat(20) { Text("Scroll row $it",Modifier.height(32.dp)) }
                            }
                            Box(Modifier.align(androidx.compose.ui.Alignment.BottomCenter).size(36.dp)
                                .background(Color.Red).clickable { clicks++ }.testTag("drag-click"))
                        }
                    }
                }
            }
        }
        val node=compose.onNodeWithTag("drag-observer")
        val child=compose.onNodeWithTag("moving-child")
        val start=child.fetchSemanticsNode().boundsInRoot.topLeft
        val bounds=node.fetchSemanticsNode().boundsInRoot
        fun offset()=node.fetchSemanticsNode().config[GlassDragOffset]
        fun light()=node.fetchSemanticsNode().config[GlassLightPosition]
        compose.mainClock.autoAdvance=false
        node.performTouchInput { down(androidx.compose.ui.geometry.Offset(width*0.25f,height*0.75f)) }
        compose.mainClock.advanceTimeBy(64)
        // One continuous gesture, never waitForIdle/settle between move samples.
        repeat(12) { step ->
            val x=bounds.width*(0.25f+0.04f*(step+1))
            val y=bounds.height*(0.75f-0.035f*(step+1))
            node.performTouchInput { moveTo(androidx.compose.ui.geometry.Offset(x,y),16) }
            compose.mainClock.advanceTimeBy(16)
            assertEquals("Light follows EACH move without waiting for settle",x,light().x,1f)
            assertEquals(y,light().y,1f)
        }
        val moved=offset()
        assertTrue("Drag right moves right",moved.x>1f)
        assertTrue("Drag up moves up",moved.y < -1f)
        val childMoved=child.fetchSemanticsNode().boundsInRoot.topLeft
        assertTrue("Rendered content moves, not only a stored semantic target",childMoved.y<start.y-1f)
        // Reverse direction without lifting: not a one-shot down animation.
        repeat(12) { step ->
            node.performTouchInput { moveTo(androidx.compose.ui.geometry.Offset(width*(0.73f-0.055f*(step+1)),height*(0.33f+0.05f*(step+1))),16) }
            compose.mainClock.advanceTimeBy(16)
        }
        assertTrue("Reverse is visible before a settling wait",offset().x<0f && offset().y>0f)
        compose.mainClock.advanceTimeBy(160)
        assertTrue("Drag left reverses surface",offset().x<0f)
        assertTrue("Drag down reverses surface",offset().y>0f)
        node.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(16)
        assertTrue("Release is animated rather than jumping to origin",offset().getDistance()>0.1f)
        compose.mainClock.advanceTimeBy(1800)
        assertEquals(0f,offset().getDistance(),0.1f)
        assertEquals(start.y,child.fetchSemanticsNode().boundsInRoot.top,0.5f)
        compose.mainClock.autoAdvance=true
        // A second gesture must still work, even when a child consumes its scroll.
        compose.onNodeWithTag("inner-scroll").performTouchInput { swipeUp(durationMillis=400) }
        compose.runOnIdle { assertTrue("Scroll ownership remains with child",scroll.value>0) }
        assertEquals(0f,offset().getDistance(),0.1f)
        compose.onNodeWithTag("drag-click").performTouchInput { click() }
        compose.runOnIdle { assertEquals("Child click survives drag observer",1,clicks) }
    }

    @Test fun threeInputButtonsAndContentsDragIndependentlyLight() = checkInputButtons(false)
    @Test fun threeInputButtonsAndContentsDragIndependentlyDark() = checkInputButtons(true)

    private fun checkInputButtons(dark: Boolean) {
        var loading by mutableStateOf(false)
        var preview by mutableStateOf(false)
        var glass by mutableStateOf(true)
        var picks=0; var thinks=0; var sends=0; var stops=0
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                val state=remember { HazeState() }
                CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides glass) {
                    Box(Modifier.width(320.dp).height(220.dp)) {
                        Box(Modifier.fillMaxSize().glassSource(0f).background(Color(0xFF405570)))
                        com.afyzfur.afyzhub.ui.chat.ChatInputBar(
                            value="Hello",onValueChange={},onSend={sends++},onStop={stops++},
                            providerLabel="Provider",isLoading=loading,modelName="gpt-4o",
                            onPickModel={picks++},onOpenThinkingSettings={thinks++},
                            floating=true,previewOnly=preview,applyWindowInsets=false,
                            modifier=Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
                    }
                }
            }
        }
        val buttons=listOf("model-picker-button","thinking-effort-button","send-button")
        val contents=listOf("model-button-content","thinking-button-content","send-button-content")
        val parent=compose.onNodeWithTag("chat-input-surface",useUnmergedTree=true)
        fun offset(node: SemanticsNodeInteraction)=node.fetchSemanticsNode().config[GlassDragOffset]
        buttons.forEachIndexed { index, tag ->
            val node=compose.onNodeWithTag(tag,useUnmergedTree=true)
            val child=compose.onNodeWithTag(contents[index],useUnmergedTree=true)
            val before=child.fetchSemanticsNode().boundsInRoot.center
            compose.mainClock.autoAdvance=false
            node.performTouchInput { down(center) }
            repeat(8) { n ->
                node.performTouchInput { moveTo(center+androidx.compose.ui.geometry.Offset((n+1)*4f,-(n+1)*5f),16) }
                compose.mainClock.advanceTimeBy(16)
            }
            compose.mainClock.advanceTimeBy(160)
            val delta=offset(node)
            assertTrue("Each button moves right/up",delta.x>0.5f && delta.y < -0.5f)
            assertEquals("Input plate must not double-drag",0f,offset(parent).getDistance(),0.1f)
            val after=child.fetchSemanticsNode().boundsInRoot.center
            assertEquals("Icon/text travels WITH the button",delta.x,after.x-before.x,1.2f)
            assertEquals(delta.y,after.y-before.y,1.2f)
            buttons.filter { it!=tag }.forEach {
                assertEquals("Other buttons remain still",0f,offset(compose.onNodeWithTag(it,useUnmergedTree=true)).getDistance(),0.1f)
            }
            node.performTouchInput { up() }
            compose.mainClock.advanceTimeBy(1500)
            assertEquals("Button springs to its original position",0f,offset(node).getDistance(),0.1f)
            compose.mainClock.autoAdvance=true
        }
        // Drags cross slop, so none of them sends or opens a sheet by mistake.
        compose.runOnIdle { assertEquals(listOf(0,0,0),listOf(picks,thinks,sends)) }
        buttons.forEach { compose.onNodeWithTag(it,useUnmergedTree=true).performTouchInput { click() } }
        compose.runOnIdle { assertEquals(listOf(1,1,1),listOf(picks,thinks,sends)); loading=true }
        compose.onNodeWithTag("model-picker-button",useUnmergedTree=true).assertIsNotEnabled()
        compose.onNodeWithTag("thinking-effort-button",useUnmergedTree=true).assertIsNotEnabled()
        compose.onNodeWithTag("stop-button-content",useUnmergedTree=true).assertIsDisplayed()
        compose.onNodeWithTag("send-button",useUnmergedTree=true).performTouchInput { click() }
        compose.runOnIdle { assertEquals(1,stops);loading=false;preview=true }
        buttons.forEach { tag ->
            val node=compose.onNodeWithTag(tag,useUnmergedTree=true)
            node.performTouchInput { down(center);moveTo(center+androidx.compose.ui.geometry.Offset(0f,-12f)) }
            compose.mainClock.advanceTimeBy(200)
            assertEquals("Preview buttons do not animate as active controls",0f,offset(node).getDistance(),0.1f)
            node.performTouchInput { up() }
        }
        compose.runOnIdle { glass=false;preview=false }
        buttons.forEach { tag ->
            compose.onNodeWithTag(tag,useUnmergedTree=true).assert(SemanticsMatcher("Old style has no glass") {
                !it.config.contains(GlassDragOffset)
            })
        }
    }

    @Test fun thinkingPopupControlsActuallyUseGlassLight() = checkThinkingPopupGlass(false)
    @Test fun thinkingPopupControlsActuallyUseGlassDark() = checkThinkingPopupGlass(true)

    private fun checkThinkingPopupGlass(dark: Boolean) {
        var mode by mutableStateOf(true)
        var guidance by mutableStateOf(false)
        var effort by mutableStateOf(com.afyzfur.afyzhub.domain.model.ThinkingEffort.LOW)
        var enabled by mutableStateOf(true)
        var saves = 0
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                val state = remember { HazeState() }
                CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides enabled) {
                    Box(Modifier.fillMaxSize().glassSource(0f).background(Color(0xFF405570)))
                    com.afyzfur.afyzhub.ui.chat.ThinkingEffortSheet(mode, effort, guidance,
                        { mode = it }, { effort = it; saves++ }, { guidance = it }, {})
                }
            }
        }
        val tags = listOf("thinking-mode-switch-track", "thinking-guidance-switch-track", "thinking-info-button",
            "effort-glass-track", "effort-low", "effort-medium", "effort-high", "effort-xhigh", "effort-max")
        tags.forEach { tag ->
            compose.onNodeWithTag(tag, useUnmergedTree = true).assertIsDisplayed()
                .assert(SemanticsMatcher("Real popup control has glass, not only outer plate") { it.config.contains(GlassDragOffset) })
        }
        val label = compose.onNodeWithTag("effort-high", useUnmergedTree = true)
        val content = compose.onNodeWithTag("effort-high-content", useUnmergedTree = true)
        val before = content.fetchSemanticsNode().boundsInRoot.center
        compose.mainClock.autoAdvance = false
        label.performTouchInput { down(center) }
        repeat(8) { n ->
            label.performTouchInput { moveTo(center + androidx.compose.ui.geometry.Offset(0f, -(n+1)*4f), 16) }
            compose.mainClock.advanceTimeBy(16)
        }
        compose.mainClock.advanceTimeBy(160)
        val moved = label.fetchSemanticsNode().config[GlassDragOffset]
        assertTrue("Visible child motion", moved.y < -2f)
        assertEquals(moved.y, content.fetchSemanticsNode().boundsInRoot.center.y - before.y, 1.5f)
        label.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1500)
        assertEquals(0f, label.fetchSemanticsNode().config[GlassDragOffset].getDistance(), 0.1f)
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { assertEquals("Dragging labels must not save", 0, saves) }
        compose.onNodeWithTag("effort-max").performClick()
        compose.runOnIdle { assertEquals(com.afyzfur.afyzhub.domain.model.ThinkingEffort.MAX, effort); assertEquals(1, saves) }
        val track = compose.onNodeWithTag("effort-track")
        track.performTouchInput { down(androidx.compose.ui.geometry.Offset(width*0.99f, height/2f)); moveTo(androidx.compose.ui.geometry.Offset(width*0.01f, height/2f)) }
        compose.runOnIdle { assertEquals("No save until track release", 1, saves) }
        track.performTouchInput { up() }
        compose.runOnIdle { assertEquals(com.afyzfur.afyzhub.domain.model.ThinkingEffort.LOW, effort); assertEquals(2, saves) }
        compose.onNodeWithTag("thinking-mode-switch").performClick().assertIsOff()
        compose.onNodeWithTag("effort-max").assertIsNotEnabled()
        compose.onNodeWithTag("thinking-mode-switch").performClick().assertIsOn()
        compose.onNodeWithTag("thinking-guidance-switch").performClick().assertIsOn()
        val touch = compose.onNodeWithTag("thinking-mode-switch").fetchSemanticsNode().boundsInRoot
        val visual = compose.onNodeWithTag("thinking-mode-switch-track", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val knob = compose.onNodeWithTag("thinking-mode-switch-thumb", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("Visual switch is lighter than its accessible touch target", visual.height < touch.height * 0.65f)
        assertTrue("Thumb is fully inside track", knob.left >= visual.left-1 && knob.right <= visual.right+1 && knob.top >= visual.top-1 && knob.bottom <= visual.bottom+1)
        compose.onNodeWithTag("thinking-save-note").assertTextEquals("按当前 API 保存 · 仅展示实际返回的思考内容")
        val glassPixels = compose.onNodeWithTag("thinking-mode-switch").captureToImage().toPixelMap()
        compose.runOnIdle { enabled = false }
        compose.waitForIdle()
        val plainPixels = compose.onNodeWithTag("thinking-mode-switch").captureToImage().toPixelMap()
        var difference = 0
        for (y in 2 until minOf(glassPixels.height, plainPixels.height)-2 step 2)
            for (x in 2 until minOf(glassPixels.width, plainPixels.width)-2 step 2)
                if (glassPixels[x,y] != plainPixels[x,y]) difference++
        assertTrue("Glass ON/OFF must visibly change actual switch pixels", difference > 30)
    }

    @Test fun quietControlsDoNotResampleWallpaperOrPaintInactiveBubblesLight() = checkQuietControlSkin(false)
    @Test fun quietControlsDoNotResampleWallpaperOrPaintInactiveBubblesDark() = checkQuietControlSkin(true)

    private fun checkQuietControlSkin(dark: Boolean) {
        var wallpaper by mutableStateOf(Color.Red)
        val parentTone = Color(0xFF607080)
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                val state = remember { HazeState() }
                CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                    Box(Modifier.width(240.dp).height(180.dp)) {
                        Box(Modifier.fillMaxSize().glassSource(0f).background(wallpaper))
                        Column(Modifier.fillMaxSize().background(parentTone)) {
                            Box(Modifier.width(200.dp).height(44.dp).glassControl(androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                MaterialTheme.colorScheme.primaryContainer, quiet = true).testTag("quiet-inactive"))
                            Box(Modifier.width(200.dp).height(44.dp).glassControl(androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                MaterialTheme.colorScheme.primaryContainer, quiet = true, selected = true).testTag("quiet-selected"))
                            Box(Modifier.width(200.dp).height(44.dp).glassControl(androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                MaterialTheme.colorScheme.primaryContainer).testTag("tonal-control"))
                        }
                    }
                }
            }
        }
        fun image(tag: String) = compose.onNodeWithTag(tag).captureToImage().toPixelMap()
        val inactive = image("quiet-inactive")
        val selected = image("quiet-selected")
        val tonal = image("tonal-control")
        val x = inactive.width / 2; val y = inactive.height / 2
        assertEquals("Inactive options must merge into the SINGLE parent plate", parentTone, inactive[x,y])
        assertTrue("Selected row remains distinguishable", selected[x,y] != inactive[x,y])
        // Same shade throughout the inactive row: no bevel, capsule halo or extra sample.
        assertEquals(inactive[x,y], inactive[x,y/2])
        compose.runOnIdle { wallpaper = Color.Blue }
        val afterInactive = image("quiet-inactive"); val afterSelected = image("quiet-selected"); val afterTonal = image("tonal-control")
        assertEquals("Raw wallpaper must not leak through inactive row", inactive[x,y], afterInactive[x,y])
        assertEquals("Selected row must not resample raw wallpaper", selected[x,y], afterSelected[x,y])
        assertEquals("Toolbar tone is independent of raw wallpaper", tonal[x,y], afterTonal[x,y])
    }

    @Test fun inputTapDoesNotFlashAndCompactControlsKeepOwnFeedbackLight() = checkTapFit(false)
    @Test fun inputTapDoesNotFlashAndCompactControlsKeepOwnFeedbackDark() = checkTapFit(true)

    private fun checkTapFit(dark: Boolean) {
        var clicks = 0
        var sends = 0
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                val state = remember { HazeState() }
                CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                    Box(Modifier.width(320.dp).height(220.dp)) {
                        Box(Modifier.fillMaxSize().glassSource(0f).background(Color(0xFF405570)))
                        com.afyzfur.afyzhub.ui.chat.ChatInputBar("", {}, { sends++ }, {}, "Provider", false,
                            modelName = "deepseek-chat", onPickModel = { clicks++ }, floating = true,
                            applyWindowInsets = false, modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
                    }
                }
            }
        }
        val parent = compose.onNodeWithTag("chat-input-surface", useUnmergedTree = true)
        fun scale() = parent.fetchSemanticsNode().config[GlassContactScale]
        fun offset() = parent.fetchSemanticsNode().config[GlassDragOffset]
        val idle = parent.captureToImage().toPixelMap()
        compose.mainClock.autoAdvance = false
        repeat(2) {
            parent.performTouchInput { down(androidx.compose.ui.geometry.Offset(width * 0.8f, height * 0.5f)) }
            repeat(5) {
                compose.mainClock.advanceTimeBy(16)
                assertEquals("Tap must never compress the entire input bar", 1f, scale(), 0.0001f)
                assertEquals(0f, offset().getDistance(), 0.001f)
            }
            val held = parent.captureToImage().toPixelMap()
            // A clear background patch away from text/caret must not flash brighter on down.
            for (x in (idle.width*0.6f).toInt() until (idle.width*0.9f).toInt() step 5) {
                val y = (idle.height*0.45f).toInt()
                assertEquals("No tap-induced material brightness flash", idle[x,y], held[x,y])
            }
            parent.performTouchInput { up() }
            compose.mainClock.advanceTimeBy(200)
            assertEquals(1f, scale(), 0.0001f)
        }
        val button = compose.onNodeWithTag("model-picker-button", useUnmergedTree = true)
        val send = compose.onNodeWithTag("send-button", useUnmergedTree = true)
        assertEquals("Model and effort use the smaller tier, send is slightly larger", 34f / 42f,
            button.fetchSemanticsNode().boundsInRoot.width / send.fetchSemanticsNode().boundsInRoot.width, 0.02f)
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(96)
        assertEquals("A simple button tap must not start the drag deformation", 1f, button.fetchSemanticsNode().config[GlassContactScale], 0.0001f)
        assertEquals("Button press never flashes the parent", 1f, scale(), 0.0001f)
        button.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1200)
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { assertEquals(1, clicks) }
        // Crossing threshold still starts real input drag, rather than disabling feedback entirely.
        parent.performTouchInput { down(androidx.compose.ui.geometry.Offset(width*0.75f,height*0.5f)); moveTo(androidx.compose.ui.geometry.Offset(width*0.75f,height*0.5f-40f)) }
        compose.mainClock.advanceTimeBy(200)
        assertTrue("Intentional drag retains elastic displacement", offset().y < -1f)
        parent.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1500)
        assertEquals(0f, offset().getDistance(), 0.1f)
        val emptySend = compose.onNodeWithTag("send-button", useUnmergedTree = true)
        emptySend.performTouchInput { down(center); moveTo(center + androidx.compose.ui.geometry.Offset(0f, 24f), 80) }
        compose.mainClock.advanceTimeBy(120)
        assertTrue("Unavailable empty send control still follows drag", emptySend.fetchSemanticsNode().config[GlassDragOffset].getDistance() > 1f)
        emptySend.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(600)
        compose.runOnIdle { assertEquals("Drag-only release cannot send an empty message", 0, sends) }
    }

    @Test fun thinkingTrackCannotOverlapLabelsDuringDownDragLight() = checkTrackGap(false, 1f)
    @Test fun thinkingTrackCannotOverlapLabelsDuringDownDragDarkLargeFont() = checkTrackGap(true, 1.5f)

    private fun checkTrackGap(dark: Boolean, fontScale: Float) {
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val testDensity = remember(density.density, fontScale) { androidx.compose.ui.unit.Density(density.density, fontScale) }
                val state = remember { HazeState() }
                CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true,
                    androidx.compose.ui.platform.LocalDensity provides testDensity) {
                    Box(Modifier.fillMaxSize().glassSource(0f).background(Color(0xFF607080)))
                    com.afyzfur.afyzhub.ui.chat.ThinkingEffortSheet(true, ThinkingEffort.HIGH, false, {}, {}, {}, {})
                }
            }
        }
        val track = compose.onNodeWithTag("effort-glass-track", useUnmergedTree = true)
        val touch = compose.onNodeWithTag("effort-track", useUnmergedTree = true)
        val labels = ThinkingEffort.entries.map { compose.onNodeWithTag("effort-${it.id}", useUnmergedTree = true) }
        val labelTop = labels.minOf { it.fetchSemanticsNode().boundsInRoot.top }
        val density = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        val idleGap = labelTop - track.fetchSemanticsNode().boundsInRoot.bottom
        assertEquals("Layout reserves a compact 10dp instead of the former 20dp", 10f * density, idleGap, 1.5f)
        fun separated() {
            val bottom = track.fetchSemanticsNode().boundsInRoot.bottom
            assertTrue("Track touch/visual bounds must stay above ALL labels, including during return", bottom < labelTop - 1f)
        }
        separated()
        compose.mainClock.autoAdvance = false
        touch.performTouchInput { down(center) }
        repeat(10) { n ->
            touch.performTouchInput { moveTo(center + androidx.compose.ui.geometry.Offset(0f,(n+1)*12f),16) }
            compose.mainClock.advanceTimeBy(16)
            separated()
        }
        touch.performTouchInput { up() }
        repeat(15) { compose.mainClock.advanceTimeBy(32); separated() }
        compose.mainClock.autoAdvance = true
    }

    @Test fun toolbarControlsShareHeightAndSendIsLargerLight() = checkToolbarHeights(false, 1f)
    @Test fun toolbarControlsShareHeightAndSendIsLargerDarkLargeFont() = checkToolbarHeights(true, 2f)

    private fun checkToolbarHeights(dark: Boolean, fontScale: Float) {
        var effort by mutableStateOf(ThinkingEffort.LOW)
        var thinking by mutableStateOf(false)
        var loading by mutableStateOf(false)
        var unitPx = 1f
        var expectedHeight = 34f
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val testDensity = remember(density.density, fontScale) { androidx.compose.ui.unit.Density(density.density, fontScale) }
                val state = remember { HazeState() }
                CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true,
                    androidx.compose.ui.platform.LocalDensity provides testDensity) {
                    unitPx = testDensity.density
                    expectedHeight = with(testDensity) { maxOf(34.dp, MaterialTheme.typography.labelMedium.lineHeight.toDp() + 10.dp).toPx() }
                    Box(Modifier.width(360.dp).height(240.dp)) {
                        Box(Modifier.fillMaxSize().glassSource(0f).background(Color(0xFF405570)))
                        com.afyzfur.afyzhub.ui.chat.ChatInputBar("Hello", {}, {}, {}, "Provider", loading,
                            modelName = "gpt-4o", thinkingEnabled = thinking, thinkingEffort = effort,
                            floating = true, applyWindowInsets = false,
                            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
                    }
                }
            }
        }
        fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        fun check() {
            val model = bounds("model-picker-button")
            val capsule = bounds("thinking-effort-button")
            val send = bounds("send-button")
            assertEquals("Model circle follows shared height", expectedHeight, model.height, 1.5f)
            assertEquals("Effort capsule and model circle must have equal visible heights", model.height, capsule.height, 1f)
            assertEquals("All controls share a vertical centre", model.center.y, capsule.center.y, 1f)
            assertEquals(model.center.y, send.center.y, 1f)
            assertEquals("Send is only one small size tier larger", 8f * unitPx, send.height - model.height, 1.5f)
            assertTrue("Capsule does not overlap the model", capsule.left > model.right)
            assertTrue("Send does not overlap the capsule", send.left > capsule.right)
            val content = bounds("thinking-button-content")
            assertTrue("Enlarged label content must not escape capsule", content.top >= capsule.top - 1f && content.bottom <= capsule.bottom + 1f)
        }
        check() // OFF
        ThinkingEffort.entries.forEach { value ->
            compose.runOnIdle { effort = value; thinking = true }
            compose.mainClock.advanceTimeBy(200)
            check()
            compose.onNodeWithText(value.id.uppercase()).assertIsDisplayed()
        }
        val before = bounds("send-button")
        compose.runOnIdle { loading = true }
        check()
        assertEquals("Stop keeps the send circle's size", before.height, bounds("send-button").height, 1f)
        compose.onNodeWithTag("stop-button-content", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun toolbarTapsNeverFlashBeforeOrAfterReleaseLight() = checkToolbarTapFrames(false)
    @Test fun toolbarTapsNeverFlashBeforeOrAfterReleaseDark() = checkToolbarTapFrames(true)

    private fun checkToolbarTapFrames(dark: Boolean) {
        var value by mutableStateOf("Hello")
        var loading by mutableStateOf(false)
        var picks = 0; var thinks = 0; var sends = 0; var stops = 0
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                val state = remember { HazeState() }
                CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                    Box(Modifier.width(320.dp).height(220.dp)) {
                        Box(Modifier.fillMaxSize().glassSource(0f).background(Color(0xFF405570)))
                        com.afyzfur.afyzhub.ui.chat.ChatInputBar(value, {}, { sends++ }, { stops++ }, "Provider", loading,
                            modelName = "gpt-4o", onPickModel = { picks++ }, onOpenThinkingSettings = { thinks++ },
                            floating = true, applyWindowInsets = false,
                            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
                    }
                }
            }
        }
        val parent = compose.onNodeWithTag("chat-input-surface", useUnmergedTree = true)
        val tags = listOf("model-picker-button", "thinking-effort-button", "send-button")
        fun image(node: SemanticsNodeInteraction) = node.captureToImage().toPixelMap()
        fun assertStable(node: SemanticsNodeInteraction, before: androidx.compose.ui.graphics.PixelMap) {
            val config = node.fetchSemanticsNode().config
            assertEquals("Tap does not shrink a surface", 1f, config[GlassContactScale], 0.0001f)
            assertEquals("Tap does not translate a surface", 0f, config[GlassDragOffset].getDistance(), 0.001f)
            val after = image(node)
            assertEquals(before.width, after.width); assertEquals(before.height, after.height)
            var different = 0
            for (y in 0 until before.height step 2) for (x in 0 until before.width step 2) {
                if (before[x,y] != after[x,y]) different++
            }
            assertEquals("No bright/dark flash in actual rendered pixels, including release frames", 0, different)
        }
        fun tapFrames(tag: String) {
            val node = compose.onNodeWithTag(tag, useUnmergedTree = true)
            val baseline = image(node)
            val plateBaseline = image(parent)
            compose.mainClock.autoAdvance = false
            repeat(2) {
                node.performTouchInput { down(center) }
                repeat(3) { compose.mainClock.advanceTimeBy(16); assertStable(node, baseline); assertStable(parent, plateBaseline) }
                // Small hand jitter is still a tap, not a drag.
                node.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(1f, 1f),16) }
                compose.mainClock.advanceTimeBy(16)
                assertStable(node, baseline)
                node.performTouchInput { up() }
                repeat(4) { compose.mainClock.advanceTimeBy(16); assertStable(node, baseline); assertStable(parent, plateBaseline) }
            }
            compose.mainClock.autoAdvance = true
        }
        tags.forEach { tapFrames(it) }
        compose.runOnIdle { assertEquals(listOf(2,2,2,0),listOf(picks,thinks,sends,stops)); value = "" }
        tapFrames("send-button")
        compose.runOnIdle { assertEquals("Disabled empty action does not send",2,sends); loading = true }
        tapFrames("send-button")
        compose.runOnIdle { assertEquals("Stop click still works exactly once per tap",2,stops) }
        // Dragging the SAME button still activates light/deformation and returns, without stopping.
        val stop = compose.onNodeWithTag("send-button", useUnmergedTree = true)
        compose.mainClock.autoAdvance = false
        stop.performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f,-28f),80) }
        compose.mainClock.advanceTimeBy(120)
        assertTrue(stop.fetchSemanticsNode().config[GlassDragOffset].y < -1f)
        assertTrue(stop.fetchSemanticsNode().config[GlassContactScale] < 1f)
        stop.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1500)
        assertEquals(0f,stop.fetchSemanticsNode().config[GlassDragOffset].getDistance(),0.1f)
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { assertEquals("Drag release must not activate stop",2,stops) }
    }


    @Test fun interruptedEnterExitsFromCurrentOpacityWithMatchingScrim() {
        var open by mutableStateOf(false)
        var dismisses = 0
        var requestClose: () -> Unit = {}
        compose.setContent { MaterialTheme {
            val haze = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides haze, LocalGlassEnabled provides true) {
                Box(Modifier.fillMaxSize().background(Color.White).glassSource(0f))
                if (open) com.afyzfur.afyzhub.ui.chat.FloatingPanel(onDismiss = { open = false; dismisses++ }, bottom = true, tag = "interrupted-panel") {
                    val close = com.afyzfur.afyzhub.ui.chat.LocalDismissFloatingPanel.current
                    SideEffect { requestClose = close }
                    androidx.compose.material3.TextButton(onClick = close) { Text("Interrupt enter") }
                }
            }
        } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { open = true }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        val panel = compose.onNodeWithTag("interrupted-panel")
        fun opacity() = panel.fetchSemanticsNode().config[com.afyzfur.afyzhub.ui.chat.PanelOpacity]
        var frames = 0
        while (opacity() < 0.2f && frames++ < 30) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        val before = opacity()
        assertTrue(before in 0.2f..0.85f)
        // Semantics performClick does its own synchronization; invoke the same action
        // on the UI thread so an entering window cannot advance before the request.
        compose.runOnIdle { requestClose() }
        compose.mainClock.advanceTimeBy(32)
        val exiting = opacity()
        assertTrue("No snap to full opacity when interrupting enter", exiting <= before + 0.08f)
        val scrim = compose.onNodeWithTag("floating-panel-scrim", useUnmergedTree = true)
        assertEquals(exiting * 0.32f, scrim.fetchSemanticsNode().config[com.afyzfur.afyzhub.ui.chat.ScrimOpacity], 0.001f)
        compose.mainClock.advanceTimeBy(300)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        panel.assertDoesNotExist()
        assertEquals(1, dismisses)
    }

    @Test fun elasticContourBendsLeadingEdgeAndReturnsToTheExactRestOutline() {
        val size = androidx.compose.ui.geometry.Size(240f, 60f)
        val base = RoundedCornerShape(18.dp)
        val units = androidx.compose.ui.unit.Density(1f)
        val direction = androidx.compose.ui.unit.LayoutDirection.Ltr
        fun outline(x: Float, y: Float) = ElasticGlassShape(base,
            { androidx.compose.ui.geometry.Offset(x, y) }, 8f, false).createOutline(size, direction, units)
        assertEquals(base.createOutline(size, direction, units), outline(0f, 0f))
        val up = outline(0f, -8f) as androidx.compose.ui.graphics.Outline.Generic
        val down = outline(0f, 8f) as androidx.compose.ui.graphics.Outline.Generic
        fun region(path: androidx.compose.ui.graphics.Path): android.graphics.Region {
            val scaled = android.graphics.Path(path.asAndroidPath()).apply {
                transform(android.graphics.Matrix().apply { setScale(10f, 10f) })
            }
            return android.graphics.Region().apply {
                setPath(scaled, android.graphics.Region(-50, -50, 2500, 700))
            }
        }
        val upRegion = region(up.path)
        assertFalse("No protruding midpoint tip", upRegion.contains(1200, 3))
        assertFalse("Leading shoulder matches the smooth inset", upRegion.contains(300, 3))
        assertEquals("Straight leading edge has no midpoint bulge",
            upRegion.contains(300, 10), upRegion.contains(1200, 10))
        assertFalse("No downward midpoint tip", region(down.path).contains(1200, 597))
        assertTrue("The live background covers the complete contour", up.path.getBounds().top >= -0.01f)
        val capped = region((outline(0f, -800f) as androidx.compose.ui.graphics.Outline.Generic).path)
        capped.op(upRegion, android.graphics.Region.Op.XOR)
        assertTrue("Contour is capped independently of a large drag", capped.isEmpty)
        val circle = ElasticGlassShape(RoundedCornerShape(50),
            { androidx.compose.ui.geometry.Offset(8f, 0f) }, 8f, true)
            .createOutline(androidx.compose.ui.geometry.Size(40f, 40f), direction, units)
        assertTrue(circle is androidx.compose.ui.graphics.Outline.Generic)
        assertFalse((circle as androidx.compose.ui.graphics.Outline.Generic).path.isEmpty)
    }

    @Test fun fusedPeersUseOneLiveMaterialWithoutAnInteriorSeamAndSplitAgain() {
        var right by mutableStateOf(80.dp)
        var showPeer by mutableStateOf(true)
        var source by mutableStateOf(Color.Red)
        compose.setContent { MaterialTheme {
            val haze = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides haze, LocalGlassEnabled provides true) {
                Box(Modifier.size(240.dp, 120.dp).testTag("fusion-root")) {
                    Box(Modifier.fillMaxSize().glassSource(0f).background(source))
                    GlassFusionGroup(0.35f, 1f, Modifier.fillMaxSize().testTag("fusion-group")) {
                        GlassPlate(RoundedCornerShape(20.dp), 0.35f,
                            Modifier.offset(20.dp, 24.dp).size(80.dp, 60.dp), compactTop = true) { }
                        if (showPeer) GlassPlate(RoundedCornerShape(20.dp), 0.35f,
                            Modifier.offset(right, 24.dp).size(80.dp, 60.dp), compactTop = true) { }
                    }
                }
            }
        } }
        compose.waitForIdle()
        compose.onNodeWithTag("fusion-group").assert(SemanticsMatcher.expectValue(GlassFusionAmount, 1f))
        val density = compose.density.density
        fun pixel(image: androidx.compose.ui.graphics.PixelMap, x: Int, y: Int) = image[(x*density).toInt(), (y*density).toInt()]
        val first = compose.onNodeWithTag("fusion-root").captureToImage().toPixelMap()
        val inside = pixel(first, 55, 54)
        val overlap = pixel(first, 90, 54)
        val delta = kotlin.math.abs(inside.red-overlap.red) + kotlin.math.abs(inside.green-overlap.green) + kotlin.math.abs(inside.blue-overlap.blue)
        assertTrue("Overlap must not acquire a second tint, blur or internal rim", delta < 0.035f)
        compose.runOnIdle { source = Color.Blue }
        val second = compose.onNodeWithTag("fusion-root").captureToImage().toPixelMap()
        if (Build.VERSION.SDK_INT >= 32) assertTrue("The union samples the live backdrop",
            pixel(second, 90, 54).blue > overlap.blue + 0.08f)
        compose.runOnIdle { right = 140.dp }
        compose.waitForIdle()
        compose.onNodeWithTag("fusion-group").assert(SemanticsMatcher.expectValue(GlassFusionAmount, 0f))
        val separated = compose.onNodeWithTag("fusion-root").captureToImage().toPixelMap()
        assertEquals("A detached gap exposes the unpainted backdrop", Color.Blue, pixel(separated, 120, 54))
        compose.runOnIdle { showPeer = false }
        compose.waitForIdle()
        compose.onNodeWithTag("fusion-group").assert(SemanticsMatcher.expectValue(GlassFusionAmount, 0f))
    }

    @Test fun actualPeerDragBendsAndJoinsWithoutIncreasingTravelOrStretchingForeground() {
        compose.setContent { MaterialTheme {
            val haze = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides haze, LocalGlassEnabled provides true) {
                Box(Modifier.size(260.dp, 130.dp)) {
                    Box(Modifier.fillMaxSize().glassSource(0f).background(Color.Cyan))
                    GlassFusionGroup(0.49f, 1f, Modifier.fillMaxSize().testTag("drag-fusion")) {
                        GlassPlate(RoundedCornerShape(24.dp), 0.49f,
                            Modifier.offset(20.dp, 28.dp).size(48.dp).testTag("peer-drag"), compactTop = true) {
                            Box(Modifier.align(androidx.compose.ui.Alignment.Center).size(8.dp)
                                .testTag("peer-foreground").background(Color.Magenta))
                        }
                        GlassPlate(RoundedCornerShape(24.dp), 0.49f,
                            Modifier.offset(76.dp, 28.dp).size(140.dp, 48.dp), compactTop = true) { }
                    }
                }
            }
        } }
        compose.waitForIdle()
        val peer = compose.onNodeWithTag("peer-drag")
        val units = compose.density.density
        val glyph = compose.onNodeWithTag("peer-foreground", true).fetchSemanticsNode().boundsInRoot
        peer.performTouchInput { down(center) }
        peer.assert(SemanticsMatcher.expectValue(GlassContourBow, androidx.compose.ui.geometry.Offset.Zero))
        compose.onNodeWithTag("drag-fusion").assert(SemanticsMatcher.expectValue(GlassFusionAmount, 0f))
        peer.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(80f * units, 0f), 32L) }
        compose.waitForIdle()
        val config = peer.fetchSemanticsNode().config
        assertTrue(config[GlassContourBow].x > 0f)
        assertTrue("The established 8dp drag cap is retained", config[GlassDragOffset].x <= 8f * units)
        assertTrue("Actual touching peer geometry drives fusion",
            compose.onNodeWithTag("drag-fusion").fetchSemanticsNode().config[GlassFusionAmount] > 0f)
        val movedGlyph = compose.onNodeWithTag("peer-foreground", true).fetchSemanticsNode().boundsInRoot
        assertEquals(glyph.width, movedGlyph.width, 0.1f)
        assertEquals(glyph.height, movedGlyph.height, 0.1f)
        peer.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(-160f * units, 0f), 32L) }
        compose.waitForIdle()
        assertTrue(peer.fetchSemanticsNode().config[GlassContourBow].x < 0f)
        compose.onNodeWithTag("drag-fusion").assert(SemanticsMatcher.expectValue(GlassFusionAmount, 0f))
        peer.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1600)
        compose.waitForIdle()
        peer.assert(SemanticsMatcher.expectValue(GlassContourBow, androidx.compose.ui.geometry.Offset.Zero))
        compose.onNodeWithTag("drag-fusion").assert(SemanticsMatcher.expectValue(GlassFusionAmount, 0f))
    }

    @Test fun fusionClosingRoundsTheContactNeckWithoutFillingDistantGaps() {
        fun pill(x: Float) = androidx.compose.ui.graphics.Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(
                androidx.compose.ui.geometry.Rect(x, 0f, x + 48f, 48f),
                androidx.compose.ui.geometry.CornerRadius(24f)))
        }
        fun contains(path: androidx.compose.ui.graphics.Path, x: Int, y: Int): Boolean {
            val region = android.graphics.Region()
            region.setPath(path.asAndroidPath(), android.graphics.Region(-10, -10, 180, 80))
            return region.contains(x, y)
        }
        val joined = smoothGlassUnion(listOf(pill(0f), pill(46f)), 3f)
        assertTrue("The contact has a filled neck", contains(joined, 47, 24))
        assertTrue(contains(joined, 24, 24))
        assertTrue(contains(joined, 70, 24))
        assertFalse("Do not flatten the pair into one rectangular bar", contains(joined, 47, 1))
        val detached = smoothGlassUnion(listOf(pill(0f), pill(64f)), 3f)
        assertFalse(contains(detached, 56, 24))
    }

    @Test fun fusionPathReallyCoversReachableCircleCapsuleGap() {
        fun shape(left: Float, width: Float) = androidx.compose.ui.graphics.Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(
                androidx.compose.ui.geometry.Rect(left, 20f, left + width, 68f),
                androidx.compose.ui.geometry.CornerRadius(24f)))
        }
        val circle = shape(20f, 48f)
        val pill = shape(70f, 140f)
        assertEquals("Narrow reachable gap uses the full shared material", 1f,
            glassFusionFraction(circle.getBounds(), pill.getBounds(), 5f), 0.0001f)
        val joined = smoothGlassUnion(listOf(circle, pill), 12f)
        val mask = android.graphics.Region().apply {
            setPath(joined.asAndroidPath(), android.graphics.Region(0, 0, 240, 100))
        }
        for (x in 66..72) {
            assertTrue("Actual neck covers gap at x=$x", mask.contains(x, 44))
        }
        assertFalse("No full rectangular strip above the neck", mask.contains(69, 20))
        val detached = shape(78f, 140f)
        assertEquals("Resting 10dp gap does not fuse", 0f,
            glassFusionFraction(circle.getBounds(), detached.getBounds(), 5f), 0.0001f)
    }

}