package com.afyzfur.afyzhub.ui.chat

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.ui.components.*
import dev.chrisbanes.haze.HazeState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ChatBubbleTopBarTest {
    @get:Rule val compose = createComposeRule()

    @Test fun lightTwoSurfacesKeepActionsAndFullTitle() = checkBubbles(false)
    @Test fun darkTwoSurfacesKeepActionsAndFullTitle() = checkBubbles(true)

    private fun checkBubbles(dark: Boolean) {
        var glass by mutableStateOf(true)
        var transparent by mutableStateOf(true)
        var color by mutableStateOf(Color.Red)
        var title by mutableStateOf<String?>("测试标题与保留历史完整标题内容")
        var drawer = 0
        var reading = 0
        compose.setContent {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                val state = remember { HazeState() }
                CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides glass) {
                    Box(Modifier.fillMaxWidth().testTag("top-test-root")) {
                        Box(Modifier.matchParentSize().glassSource(0f).background(color))
                        ChatBubbleTopBar(title, "gemini-2.5-pro · My API", transparent,
                            { drawer++ }, { reading++ }, applyWindowInsets = false)
                    }
                }
            }
        }
        val menu = compose.onNodeWithTag("chat-drawer-bubble")
        val pill = compose.onNodeWithTag("chat-title-bubble")
        menu.assertHeightIsEqualTo(48.dp)
        pill.assertHeightIsEqualTo(48.dp)
        val a = menu.fetchSemanticsNode().boundsInRoot
        val b = pill.fetchSemanticsNode().boundsInRoot
        assertEquals(a.width, a.height, 1f)
        assertEquals(a.height, b.height, 1f)
        assertEquals(a.top, b.top, 1f)
        assertTrue("Separate bubbles need a visible wallpaper gap", b.left > a.right)
        assertTrue("Long title can use the available width", b.width > a.width * 2)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(GlassBlurSupported)).assertCountEquals(2)
        compose.onNodeWithTag("chat-top-title", useUnmergedTree = true).assertTextEquals(title.orEmpty())
        compose.onNodeWithTag("chat-top-subtitle", useUnmergedTree = true).assertTextEquals("gemini-2.5-pro · My API")
        menu.performClick()
        pill.performClick()
        compose.runOnIdle { assertEquals(1, drawer); assertEquals(1, reading) }
        // A plain press must not light/scale either plate, including its release frame.
        val before = menu.captureToImage().toPixelMap()
        menu.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(96)
        menu.assert(SemanticsMatcher.expectValue(GlassContactScale, 1f))
        val down = menu.captureToImage().toPixelMap()
        for (y in 6 until before.height - 6 step 7) for (x in 6 until before.width - 6 step 7) {
            assertEquals(before[x,y], down[x,y])
        }
        menu.performTouchInput { up() }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals("Plain physical tap opens drawer", 2, drawer) }
        // Actual backdrop changes must reach the plate, not a mock gradient.
        val red = pill.captureToImage().toPixelMap()
        compose.runOnIdle { color = Color.Blue }
        val blue = pill.captureToImage().toPixelMap()
        if (Build.VERSION.SDK_INT >= 32) {
            val x = red.width - 30
            val y = red.height / 2
            assertTrue("Uses real wallpaper", red[x,y].red > blue[x,y].red + 0.04f)
            assertTrue("Uses updated wallpaper", blue[x,y].blue > red[x,y].blue + 0.04f)
        }
        menu.performTouchInput { down(center); moveTo(center + Offset(45f, 35f), 100) }
        compose.mainClock.advanceTimeBy(160)
        val moved = menu.fetchSemanticsNode().config[GlassDragOffset]
        assertTrue("Top bubble follows drag", moved.x > 0 && moved.y > 0)
        menu.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1600)
        menu.assert(SemanticsMatcher("returns to rest") { it.config[GlassDragOffset].getDistance() < 0.5f })
        compose.runOnIdle { assertEquals("Drag does not open drawer", 2, drawer); transparent = false; glass = false }
        menu.assert(SemanticsMatcher("material disabled") { !it.config.contains(GlassBlurSupported) })
        menu.performClick()
        compose.runOnIdle { assertEquals(3, drawer); title = null }
        compose.onNodeWithTag("chat-top-title", useUnmergedTree = true).assertTextEquals("AfyzHub")
        pill.assertIsNotEnabled()
    }

    @Test fun scrollViewportExtendsAboveTheBubblesButFirstRowStartsBelowThem() {
        val appearance = com.afyzfur.afyzhub.data.settings.ChatAppearance(
            inputBarFloating = true, transparentTopBar = true, showUserAvatar = false)
        val rows = (1L..24L).map { id -> com.afyzfur.afyzhub.domain.model.Message(
            id, 1, "Row $id", com.afyzfur.afyzhub.util.Constants.ROLE_USER, createdAt = 0L) }
        compose.setContent { MaterialTheme {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                ChatContent(title = "Test", modelLabel = "Model", providerLabel = "Provider", modelName = "Model",
                    searchEngine = "bing", thinkingEnabled = false,
                    thinkingEffort = com.afyzfur.afyzhub.domain.model.ThinkingEffort.DEFAULT,
                    onOpenThinkingSettings = {}, appearance = appearance, quickPrompts = emptyList(), shufflePrompts = false,
                    displayOptions = com.afyzfur.afyzhub.data.settings.MessageDisplayOptions(showTimestamp = false),
                    messages = rows, isLoading = false, sendPhase = com.afyzfur.afyzhub.domain.model.SendPhase.IDLE,
                    error = null, listState = androidx.compose.foundation.lazy.rememberLazyListState(),
                    focusRequestToken = 0, inputText = "", onInputChange = {}, onOpenDrawer = {},
                    onSend = {}, onStop = {}, onPickModel = {}, onOpenBrowser = {}, onLongPress = {}, onRetry = {}, onClearError = {})
            }
        } }
        val list = compose.onNodeWithTag("chat-message-viewport")
        val top = compose.onNodeWithTag("chat-title-bubble").fetchSemanticsNode().boundsInRoot
        assertTrue(list.fetchSemanticsNode().boundsInRoot.top < top.top)
        val first = compose.onNodeWithText("Row 1", useUnmergedTree = true)
        val before = first.fetchSemanticsNode().boundsInRoot
        assertTrue(before.top >= top.bottom)
        list.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) {
            it(0f, before.center.y - top.center.y)
        }
        compose.waitForIdle()
        val after = first.fetchSemanticsNode().boundsInRoot
        assertTrue("List items can cross the former Scaffold cut line", after.center.y in top.top..top.bottom)
        val model = compose.onNodeWithTag("model-picker-button", true).fetchSemanticsNode().boundsInRoot
        val effort = compose.onNodeWithTag("thinking-effort-button", true).fetchSemanticsNode().boundsInRoot
        assertEquals(8f * compose.density.density, effort.left - model.right, 1.5f)
    }

    @Test fun transparentBubblesSeeLiveMessagesButNotTheEditor() {
        var message by mutableStateOf(Color.Red)
        compose.setContent { MaterialTheme {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.matchParentSize().glassSource(0f).background(Color.Black))
                    Box(Modifier.matchParentSize().glassSource(1f).background(message))
                    Box(Modifier.matchParentSize().glassSource(2f).background(Color.Green))
                    ChatBubbleTopBar("Title", "Model", true, {}, {}, applyWindowInsets = false)
                }
            }
        } }
        val bubbles = listOf("chat-drawer-bubble", "chat-title-bubble").map { compose.onNodeWithTag(it) }
        val before = bubbles.map { it.captureToImage().toPixelMap() }
        compose.runOnIdle { message = Color.Blue }
        bubbles.forEachIndexed { index, node ->
            val after = node.captureToImage().toPixelMap()
            val x = (8 * compose.density.density).toInt()
            val y = after.height / 2
            if (Build.VERSION.SDK_INT >= 32) {
                assertTrue(before[index][x,y].red > after[x,y].red + 0.08f)
                assertTrue(after[x,y].blue > before[index][x,y].blue + 0.08f)
            }
        }
    }

    @Test fun modelSelectionWaitsForSaveThenFadesExactlyOnce() {
        val profile = com.afyzfur.afyzhub.domain.model.ApiProfile("id", "Test API",
            model = "old-model", cachedModels = listOf("old-model", "new-model"))
        val store = com.afyzfur.afyzhub.domain.model.ApiProfileStore(listOf(profile), profile.id)
        var showing by mutableStateOf(true)
        var complete: (() -> Unit)? = null
        var writes = 0
        var closes = 0
        compose.setContent { MaterialTheme {
            if (showing) ModelPickerSheet(store, onSelect = { _, _, done -> writes++; complete = done },
                onDismiss = { closes++; showing = false }, onManageProfiles = {})
        } }
        compose.mainClock.advanceTimeBy(400)
        val popup = compose.onNodeWithTag("model-picker-popup")
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("new-model").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("new-model").assertIsSelected()
        compose.onNodeWithText("old-model").performClick()
        assertEquals(1f, popup.fetchSemanticsNode().config[PanelOpacity], 0.001f)
        compose.runOnIdle { assertEquals(1, writes); requireNotNull(complete).invoke() }
        var fading = false
        repeat(13) {
            compose.mainClock.advanceTimeBy(16)
            val opacity = popup.fetchSemanticsNode().config[PanelOpacity]
            if (opacity > 0f && opacity < 1f) fading = true
        }
        assertTrue("Selection must not skip the dialog exit", fading)
        compose.mainClock.advanceTimeBy(500)
        compose.mainClock.autoAdvance = true
        popup.assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, closes) }
    }

    @Test fun lensMovesActualSourcePixelsAtTheEdgeButNotInTheCentre() {
        if (Build.VERSION.SDK_INT < 33) return
        var stripe by mutableStateOf(Color.Blue)
        compose.setContent {
            val lens = if (Build.VERSION.SDK_INT >= 33) Modifier.edgeLens(
                androidx.compose.foundation.shape.RoundedCornerShape(20.dp), false, 0.35f
            ) else Modifier
            androidx.compose.foundation.Canvas(Modifier.size(144.dp, 80.dp).testTag("edge-probe").then(lens)) {
                drawRect(Color.Red)
                // There is no blue directly underneath the probe at 1dp. A tint or
                // outline alone cannot move the stripe into this red region.
                drawRect(stripe, Offset(0f, 4.dp.toPx()),
                    androidx.compose.ui.geometry.Size(size.width, 5.dp.toPx()))
            }
        }
        val node = compose.onNodeWithTag("edge-probe")
        val before = node.captureToImage().toPixelMap()
        val x = before.width / 2
        val y = compose.density.density.toInt().coerceAtLeast(1)
        assertTrue("Edge must refract the blue stripe", before[x,y].blue > 0.8f)
        assertEquals(Color.Red, before[x,before.height/2])
        compose.runOnIdle { stripe = Color.Green }
        val after = node.captureToImage().toPixelMap()
        assertTrue("Refraction follows live source", after[x,y].green > 0.8f && after[x,y].blue < 0.2f)
        assertEquals(Color.Red, after[x,after.height/2])
    }

    @Test fun topFitsWiderLineWithoutFillingTheRowAndRetainsTwoTargets() {
        var subtitle by mutableStateOf("API")
        compose.setContent { MaterialTheme {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                Box(Modifier.width(340.dp)) {
                    Box(Modifier.matchParentSize().glassSource(0f).background(Color.DarkGray))
                    ChatBubbleTopBar("问候交流", subtitle, true, {}, {}, applyWindowInsets = false)
                }
            }
        } }
        fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val menu = bounds("chat-drawer-bubble")
        val short = bounds("chat-title-bubble")
        val dp = compose.density.density
        assertEquals(2f * dp, short.left - menu.right, 1f)
        assertEquals(bounds("chat-top-title").width + 28f * dp, short.width, 2f)
        compose.runOnIdle { subtitle = "qwen4 · 测试配置组" }
        val expanded = bounds("chat-title-bubble")
        assertTrue(expanded.width > short.width)
        assertEquals(bounds("chat-top-subtitle").width + 28f * dp, expanded.width, 2f)
        assertTrue(expanded.right < bounds("chat-top-bubbles").right - 20f * dp)
    }

    @Test fun narrowLargeFontKeepsBothLinesInsideAndAligned() {
        compose.setContent { MaterialTheme {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                Box(Modifier.width(320.dp)) {
                    ChatBubbleTopBar("很长很长的历史对话标题", "long-model · long-provider", true,
                        {}, {}, applyWindowInsets = false)
                }
            }
        } }
        val menu = compose.onNodeWithTag("chat-drawer-bubble").fetchSemanticsNode().boundsInRoot
        val bubble = compose.onNodeWithTag("chat-title-bubble").fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithTag("chat-top-title", true).fetchSemanticsNode().boundsInRoot
        val subtitle = compose.onNodeWithTag("chat-top-subtitle", true).fetchSemanticsNode().boundsInRoot
        assertEquals(menu.height, bubble.height, 1f)
        assertTrue(title.top >= bubble.top && subtitle.bottom <= bubble.bottom)
        assertTrue(subtitle.top >= title.bottom - 1)
        assertTrue(title.width > 0 && subtitle.width > 0)
    }

    @Test fun previewDisablesActionsAndTransparencyOnlyChangesPlates() {
        var transparent by mutableStateOf(false)
        var clicks = 0
        compose.setContent { MaterialTheme {
            Box(Modifier.fillMaxWidth().testTag("preview-root").background(Color.Magenta)) {
                ChatBubbleTopBar("预览标题", "Preview API", transparent, { clicks++ }, { clicks++ },
                    applyWindowInsets = false, previewOnly = true)
            }
        } }
        val menu = compose.onNodeWithTag("chat-drawer-bubble")
        val pill = compose.onNodeWithTag("chat-title-bubble")
        menu.assertIsNotEnabled(); pill.assertIsNotEnabled()
        val before = menu.captureToImage().toPixelMap()
        compose.runOnIdle { transparent = true }
        val after = menu.captureToImage().toPixelMap()
        assertNotEquals(before[before.width/2, before.height/4], after[after.width/2, after.height/4])
        val root = compose.onNodeWithTag("preview-root").captureToImage().toPixelMap()
        val a = menu.fetchSemanticsNode().boundsInRoot
        val b = pill.fetchSemanticsNode().boundsInRoot
        assertEquals(Color.Magenta, root[((a.right + b.left)/2).toInt(), a.center.y.toInt()])
        compose.runOnIdle { assertEquals(0, clicks) }
    }
}
