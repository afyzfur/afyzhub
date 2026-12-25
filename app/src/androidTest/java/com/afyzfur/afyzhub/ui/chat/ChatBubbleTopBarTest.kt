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
                        ChatBubbleTopBar(title, transparent,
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
        compose.onNodeWithTag("chat-top-subtitle", useUnmergedTree = true).assertDoesNotExist()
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

    @Test fun sharedMaterialOutlineAlignsWithBothForegroundFrames() {
        var inset by mutableStateOf(false)
        compose.setContent { MaterialTheme(colorScheme = darkColorScheme()) {
            val haze = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides haze, LocalGlassEnabled provides true) {
                Box(Modifier.width(360.dp).height(140.dp).testTag("alignment-root")) {
                    Box(Modifier.matchParentSize().glassSource(0f).background(Color.Red))
                    Box(Modifier.padding(start = if (inset) 12.dp else 0.dp,
                        top = if (inset) 8.dp else 0.dp)) {
                        ChatBubbleTopBar("Title", true, {}, {}, applyWindowInsets = false)
                    }
                }
            }
        } }
        val root = compose.onNodeWithTag("alignment-root")
        val density = compose.density.density
        for (placedInset in listOf(false, true)) {
            compose.runOnIdle { inset = placedInset }
            compose.waitForIdle()
            val origin = root.fetchSemanticsNode().boundsInRoot.topLeft
            val image = root.captureToImage().toPixelMap()
            for (tag in listOf("chat-drawer-bubble", "chat-title-bubble")) {
                val b = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                fun pixel(x: Float, y: Float) = image[(x - origin.x).toInt(), (y - origin.y).toInt()]
                val inner = 3f * density
                val outer = 2f * density
                assertNotEquals("Top material must align: $tag", Color.Red, pixel(b.center.x, b.top + inner))
                assertNotEquals("Bottom material must align: $tag", Color.Red, pixel(b.center.x, b.bottom - inner))
                assertNotEquals("Left material must align: $tag", Color.Red, pixel(b.left + inner, b.center.y))
                assertNotEquals("Right material must align: $tag", Color.Red, pixel(b.right - inner, b.center.y))
                assertEquals("No material shifted left: $tag", Color.Red, pixel(b.left - outer, b.center.y))
                assertEquals("No material shifted right: $tag", Color.Red, pixel(b.right + outer, b.center.y))
                assertEquals("No material shifted up: $tag", Color.Red, pixel(b.center.x, b.top - outer))
                assertEquals("No material shifted down: $tag", Color.Red, pixel(b.center.x, b.bottom + outer))
            }
        }
    }

    @Test fun oneMaterialFusesWithoutAnInteriorPatchAndReleases() {
        var backdrop by mutableStateOf(Color.Red)
        compose.setContent { MaterialTheme(colorScheme = darkColorScheme()) {
            val haze = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides haze, LocalGlassEnabled provides true) {
                Box(Modifier.width(360.dp).height(80.dp).testTag("fusion-root")) {
                    Box(Modifier.matchParentSize().glassSource(0f).background(backdrop))
                    ChatBubbleTopBar("Title", true, {}, {}, applyWindowInsets = false)
                }
            }
        } }
        val root = compose.onNodeWithTag("fusion-root")
        val material = compose.onNodeWithTag("top-glass-surface")
        val menu = compose.onNodeWithTag("chat-drawer-bubble")
        val pill = compose.onNodeWithTag("chat-title-bubble")
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(TopGlassMaterial)).assertCountEquals(1)
        material.assert(SemanticsMatcher.expectValue(TopGlassJoined, false))
        val rootBounds = root.fetchSemanticsNode().boundsInRoot
        val left = menu.fetchSemanticsNode().boundsInRoot
        val right = pill.fetchSemanticsNode().boundsInRoot
        val gapX = ((left.right + right.left) / 2 - rootBounds.left).toInt()
        val restY = (left.center.y - rootBounds.top).toInt()
        assertEquals(Color.Red, root.captureToImage().toPixelMap()[gapX, restY])
        compose.mainClock.autoAdvance = false
        menu.performTouchInput {
            down(center)
            moveTo(center + Offset(180f, 0f), 200)
        }
        compose.mainClock.advanceTimeBy(1200)
        compose.waitForIdle()
        material.assert(SemanticsMatcher.expectValue(TopGlassJoined, true))
        val moved = menu.fetchSemanticsNode().boundsInRoot
        val b = pill.fetchSemanticsNode().boundsInRoot
        val y = (moved.center.y - rootBounds.top).toInt()
        val startX = (moved.right - rootBounds.left - 3).toInt()
        val endX = (b.left - rootBounds.left + 8).toInt()
        val red = root.captureToImage().toPixelMap()
        val reference = red[startX, y]
        fun distance(a: Color, b: Color) = kotlin.math.abs(a.red - b.red) +
            kotlin.math.abs(a.green - b.green) + kotlin.math.abs(a.blue - b.blue)
        for (x in startX..endX) {
            assertTrue("Single material must not double-tint the inner seam at $x", distance(reference, red[x,y]) < 0.10f)
        }
        compose.runOnIdle { backdrop = Color.Blue }
        compose.mainClock.advanceTimeBy(48)
        val blue = root.captureToImage().toPixelMap()
        val x = ((moved.right + b.left) / 2 - rootBounds.left).toInt()
        if (Build.VERSION.SDK_INT >= 32) {
            assertTrue("Joined material still samples wallpaper", blue[x,y].blue > red[x,y].blue + 0.04f)
        }
        compose.mainClock.advanceTimeBy(4000)
        val held = root.captureToImage().toPixelMap()
        for (px in startX..endX) assertTrue("No held-frame drift", distance(blue[px,y], held[px,y]) < 0.015f)
        menu.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1600)
        compose.waitForIdle()
        material.assert(SemanticsMatcher.expectValue(TopGlassJoined, false))
        assertEquals(Color.Blue, root.captureToImage().toPixelMap()[gapX, restY])
        compose.mainClock.autoAdvance = true
    }

    @Test fun downwardDragKeepsLowerStripAndOutsideBackgroundLive() {
        var backdrop by mutableStateOf(Color.Red)
        compose.setContent { MaterialTheme(colorScheme = darkColorScheme()) {
            val haze = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides haze, LocalGlassEnabled provides true) {
                Box(Modifier.width(360.dp).height(120.dp).testTag("down-root")) {
                    Box(Modifier.matchParentSize().glassSource(0f).background(backdrop))
                    ChatBubbleTopBar(null, true, {}, {}, applyWindowInsets = false)
                }
            }
        } }
        val root = compose.onNodeWithTag("down-root")
        val menu = compose.onNodeWithTag("chat-drawer-bubble")
        val rb = root.fetchSemanticsNode().boundsInRoot
        val rest = menu.fetchSemanticsNode().boundsInRoot
        val density = compose.density.density
        compose.mainClock.autoAdvance = false
        // Pointer coordinates are pixels; scale this gesture to dp so the
        // rubber-band displacement actually crosses the old 60dp material edge.
        menu.performTouchInput { down(center); moveTo(center + Offset(0f, 480f * density), 200) }
        compose.mainClock.advanceTimeBy(1200)
        compose.waitForIdle()
        // Semantic bounds are clipped to stationary ancestor bounds. Check the
        // delivered motion, then sample the actual root image beyond that crop.
        val travel = menu.fetchSemanticsNode().config[GlassDragOffset]
        assertTrue(travel.y > 7f * density)
        val x = (rest.center.x - rb.left).toInt()
        val startY = (rest.bottom - rb.top + 3f * density).toInt()
        val endY = (rest.bottom - rb.top + 7f * density).toInt()
        assertTrue("Exercise the old 60dp crop boundary", endY > (60f * density).toInt())
        val image = root.captureToImage().toPixelMap()
        for (y in startY..endY) assertNotEquals("Lower material must not be cut off", Color.Red, image[x,y])
        val outsideX = image.width / 2
        val outsideY = (rest.bottom - rb.top + 12f * density).toInt()
        assertEquals("No rectangle over scrolled content", Color.Red, image[outsideX,outsideY])
        compose.runOnIdle { backdrop = Color.Blue }
        compose.mainClock.advanceTimeBy(64)
        val updated = root.captureToImage().toPixelMap()
        assertEquals(Color.Blue, updated[outsideX,outsideY])
        if (Build.VERSION.SDK_INT >= 32) assertTrue(updated[x,endY].blue > image[x,endY].blue + 0.04f)
        menu.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1600)
        assertEquals(Color.Blue, root.captureToImage().toPixelMap()[x,endY])
        compose.mainClock.autoAdvance = true
    }

    @Test fun scrollViewportExtendsAboveTheBubblesButFirstRowStartsBelowThem() {
        val appearance = com.afyzfur.afyzhub.data.settings.ChatAppearance(
            inputBarFloating = true, transparentTopBar = true, showUserAvatar = false)
        val rows = (1L..24L).map { id -> com.afyzfur.afyzhub.domain.model.Message(
            id, 1, "Row $id", com.afyzfur.afyzhub.util.Constants.ROLE_USER, createdAt = 0L) }
        compose.setContent { MaterialTheme {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                ChatContent(title = "Test", summary = "本次会话的摘要", providerLabel = "Provider", modelName = "Model",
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
        compose.onNodeWithTag("chat-top-summary", true).assertTextEquals("本次会话的摘要")
        compose.onNodeWithTag("chat-title-bubble").performClick()
        compose.onNode(hasText("本次会话的摘要") and hasAnyAncestor(isDialog()), useUnmergedTree = true)
            .assertIsDisplayed()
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
                    ChatBubbleTopBar("Title", true, {}, {}, applyWindowInsets = false)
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

    @Test fun singleTitleFillsRemainingWidthAndStaysCenteredAcrossConversations() {
        var title by mutableStateOf("问候交流")
        compose.setContent { MaterialTheme {
            val state = remember { HazeState() }
            CompositionLocalProvider(LocalGlassState provides state, LocalGlassEnabled provides true) {
                Box(Modifier.width(340.dp)) {
                    Box(Modifier.matchParentSize().glassSource(0f).background(Color.DarkGray))
                    ChatBubbleTopBar(title, true, {}, {}, applyWindowInsets = false)
                }
            }
        } }
        fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val menu = bounds("chat-drawer-bubble")
        val pill = bounds("chat-title-bubble")
        val dp = compose.density.density
        assertEquals(8f * dp, pill.left - menu.right, 1f)
        assertEquals(bounds("chat-top-bubbles").right - 14f * dp, pill.right, 1f)
        val text = bounds("chat-top-title")
        assertEquals(pill.center.x, text.center.x, 1f)
        assertEquals(pill.center.y, text.center.y, 1f)
        compose.onNodeWithTag("chat-top-subtitle", true).assertDoesNotExist()
        compose.runOnIdle { title = "已经切换到另一条历史会话".repeat(4) }
        assertEquals(pill, bounds("chat-title-bubble"))
        val label = compose.onNodeWithTag("chat-top-title", true)
        label.assertTextEquals(title)
        val axis = androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange
        assertTrue(label.fetchSemanticsNode().config[axis].maxValue() > 0f)
        label.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertTrue(label.fetchSemanticsNode().config[axis].value() > 0f)
        compose.runOnIdle { title = "另一条长标题".repeat(9) }
        assertEquals(0f, label.fetchSemanticsNode().config[axis].value(), 0.1f)
    }

    @Test fun summaryArrivesBelowTitleAndScrollsIndependentlyAtLargeFont() {
        var summary by mutableStateOf<String?>(null)
        var id by mutableStateOf(1L)
        val longText = "讨论周末出行路线和行程安排".repeat(5)
        compose.setContent { MaterialTheme {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                Box(Modifier.width(320.dp)) {
                    ChatBubbleTopBar("很长的会话标题".repeat(5), true, {}, {}, applyWindowInsets = false,
                        summary = summary, conversationId = id)
                }
            }
        } }
        val detail = compose.onNodeWithTag("chat-top-summary", true)
        val title = compose.onNodeWithTag("chat-top-title", true)
        val pill = compose.onNodeWithTag("chat-title-bubble")
        detail.assertDoesNotExist()
        compose.runOnIdle { summary = longText }
        detail.assertTextEquals(longText)
        val bounds = pill.fetchSemanticsNode().boundsInRoot
        val first = title.fetchSemanticsNode().boundsInRoot
        val second = detail.fetchSemanticsNode().boundsInRoot
        assertTrue(first.top >= bounds.top && second.top >= first.bottom - 1f && second.bottom <= bounds.bottom)
        assertEquals(bounds.height, compose.onNodeWithTag("chat-drawer-bubble").fetchSemanticsNode().boundsInRoot.height, 1f)
        val axis = androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange
        detail.performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertTrue(detail.fetchSemanticsNode().config[axis].value() > 0f)
        assertEquals(0f, title.fetchSemanticsNode().config[axis].value(), 0.1f)
        compose.runOnIdle { id = 2L }
        assertEquals(0f, detail.fetchSemanticsNode().config[axis].value(), 0.1f)
        compose.runOnIdle { summary = "   " }
        detail.assertDoesNotExist()
        assertEquals(pill.fetchSemanticsNode().boundsInRoot.center.y, title.fetchSemanticsNode().boundsInRoot.center.y, 1f)
    }

    @Test fun narrowLargeFontKeepsOneCenteredLineInsideBothEqualHeightBubbles() {
        compose.setContent { MaterialTheme {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                Box(Modifier.width(320.dp)) {
                    ChatBubbleTopBar("很长很长的历史对话标题", true, {}, {}, applyWindowInsets = false)
                }
            }
        } }
        val menu = compose.onNodeWithTag("chat-drawer-bubble").fetchSemanticsNode().boundsInRoot
        val bubble = compose.onNodeWithTag("chat-title-bubble").fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithTag("chat-top-title", true).fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("chat-top-subtitle", true).assertDoesNotExist()
        assertEquals(menu.height, bubble.height, 1f)
        assertTrue(title.top >= bubble.top && title.bottom <= bubble.bottom)
        assertEquals(bubble.center.y, title.center.y, 1f)
        assertTrue(title.width > 0 && title.left >= bubble.left && title.right <= bubble.right)
    }

    @Test fun previewDisablesActionsAndTransparencyOnlyChangesPlates() {
        var transparent by mutableStateOf(false)
        var clicks = 0
        compose.setContent { MaterialTheme {
            Box(Modifier.fillMaxWidth().testTag("preview-root").background(Color.Magenta)) {
                ChatBubbleTopBar("预览标题", transparent, { clicks++ }, { clicks++ },
                    applyWindowInsets = false, previewOnly = true, summary = "预览摘要")
            }
        } }
        val menu = compose.onNodeWithTag("chat-drawer-bubble")
        val pill = compose.onNodeWithTag("chat-title-bubble")
        menu.assertIsNotEnabled(); pill.assertIsNotEnabled()
        compose.onNodeWithTag("chat-top-summary", true).assertTextEquals("预览摘要")
        compose.onNodeWithTag("chat-top-title", true).assertTextEquals("预览标题")
        compose.onNodeWithTag("chat-top-subtitle", true).assertDoesNotExist()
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
