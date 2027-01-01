package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
import com.afyzfur.afyzhub.data.image.ChatImages
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.*
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.Message
import com.afyzfur.afyzhub.domain.model.ConversationItem
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class FloatingAndReasoningTest {
    @get:Rule val compose = createComposeRule()

    @Test fun streamGrowthFollowsEndButDoesNotPullReaderBack() {
        val list = androidx.compose.foundation.lazy.LazyListState()
        var text by mutableStateOf("第一行")
        var sending by mutableStateOf(true)
        compose.setContent { MaterialTheme {
            ChatContent(title = "test", providerLabel = "test", modelName = "test", searchEngine = "bing",
                thinkingEnabled = false, thinkingEffort = ThinkingEffort.DEFAULT, onOpenThinkingSettings = {},
                appearance = ChatAppearance(showUserAvatar = false, showAssistantAvatar = false),
                quickPrompts = emptyList(), shufflePrompts = false,
                displayOptions = MessageDisplayOptions(showTimestamp = false, showTokenUsage = false),
                messages = List(35) { Message(it.toLong(), 1, "历史 $it", "user", createdAt = 0) } +
                    Message(99, 1, text, "assistant", status = if (sending) "sending" else "success", createdAt = 0),
                isLoading = sending, sendPhase = com.afyzfur.afyzhub.domain.model.SendPhase.RECEIVING,
                error = null, listState = list, focusRequestToken = 0, inputText = "", onInputChange = {},
                onOpenDrawer = {}, onSend = {}, onStop = {}, onPickModel = {}, onOpenBrowser = {},
                onLongPress = {}, onRetry = {}, onClearError = {})
        } }
        fun bottom() = compose.onAllNodesWithTag("message-body", useUnmergedTree = true)
            .fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom }
        val baseline = bottom()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { text += "连续正文换行测试，验证自动折行后气泡底部仍然保持稳定。".repeat(2) + "\n\n第二行\n\n第三行\n\n第四行" }
        repeat(12) {
            compose.mainClock.advanceTimeByFrame()
            assertEquals("Bottom edge stays fixed on every wrap frame", baseline, bottom(), 1f)
        }
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("第四行", useUnmergedTree = true).assertIsDisplayed()
        val viewport = compose.onNodeWithTag("chat-message-viewport")
        compose.runOnIdle { text += (1..48).joinToString("") { "\n\n阅读段落$it" } }
        compose.mainClock.advanceTimeBy(320)
        compose.onNodeWithText("阅读段落48", true, true).assertIsDisplayed()
        fun browse() = viewport.performTouchInput {
            down(Offset(center.x, height * 0.25f))
            moveBy(Offset(0f, height * 0.33f), 240)
            advanceEventTime(180)
            up()
        }
        browse()
        val inputTop = compose.onNodeWithTag("chat-input-surface").fetchSemanticsNode().boundsInRoot.top
        val marker = compose.onAllNodes(hasText("阅读段落", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().filter { it.boundsInRoot.height > 0 && it.boundsInRoot.bottom < inputTop }
            .minBy { kotlin.math.abs(it.boundsInRoot.center.y - inputTop / 2) }
        val label = marker.config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
        fun markerY() = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        val y = markerY()
        compose.runOnIdle { assertTrue(list.canScrollBackward); text += "\n\n追加一行\n\n" + "继续换行".repeat(45) }
        compose.mainClock.advanceTimeBy(320)
        assertEquals("Visible paragraph stays put inside the growing message", y, markerY(), 1f)
        // The distance back includes every line generated while reading, not just the gesture out.
        repeat(4) {
            if (compose.runOnIdle { list.canScrollBackward }) {
                viewport.performTouchInput { swipe(Offset(center.x, height * 0.63f), Offset(center.x, height * 0.09f), 400) }
            }
        }
        compose.runOnIdle { assertFalse(list.canScrollBackward); text += "\n\n恢复跟随" }
        compose.mainClock.advanceTimeBy(320)
        assertEquals(baseline, bottom(), 1f)
        browse()
        val before = compose.runOnIdle { list.layoutInfo.visibleItemsInfo.first { it.key == 99L }.let { it.offset + it.size } }
        compose.runOnIdle { text += "\n\n最后一段"; sending = false }
        compose.runOnIdle {
            val row = list.layoutInfo.visibleItemsInfo.first { it.key == 99L }
            assertEquals(before, row.offset + row.size)
        }
    }

    @Test fun sentPicturesAlignAboveTextAndGeneratedImagesPageAtOriginalAspect() {
        val ids = List(3) { java.util.UUID.randomUUID().toString() }
        val sizes = listOf(240 to 120, 160 to 160, 160 to 200)
        val files = ids.map { ChatImages.file(it) }
        var user by mutableStateOf(true)
        val refs = ids.joinToString("\n") { ChatImages.reference(it) }
        try {
            files.forEachIndexed { i, file ->
                file.parentFile!!.mkdirs()
                val (w, h) = sizes[i]
                val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
                bitmap.recycle()
            }
            compose.setContent { MaterialTheme {
                Box(Modifier.width(248.dp)) {
                    MessageBlock(Message(70, 1, if (user) "文字\n$refs" else refs, if (user) "user" else "assistant", createdAt = 0),
                        MessageDisplayOptions(showTimestamp = user, showTokenUsage = false), ChatAppearance(showUserAvatar = true, showAssistantAvatar = false), "test")
                }
            } }
            fun image(i: Int) = compose.onNodeWithTag("attachment-${ids[i]}", true)
            val text = compose.onNodeWithTag("message-body").fetchSemanticsNode().boundsInRoot
            val first = image(0).fetchSemanticsNode().boundsInRoot
            val avatar = compose.onNodeWithTag("user-avatar").fetchSemanticsNode().boundsInRoot
            assertTrue(avatar.bottom < first.top)
            assertEquals(avatar.right, text.right, 1f)
            assertEquals(text.right, first.right, 1f)
            assertTrue(first.bottom < text.top && image(1).fetchSemanticsNode().boundsInRoot.right < first.left)
            compose.onNodeWithTag("sent-attachments").performTouchInput { swipeRight() }
            image(2).assertIsDisplayed()
            compose.runOnIdle { user = false }
            compose.onNodeWithTag("message-body").assertDoesNotExist()
            for (i in sizes.indices) {
                if (i > 0) compose.onNodeWithTag("assistant-images").performTouchInput { swipeLeft() }
                image(i).assertIsDisplayed()
                compose.waitUntil(5000) {
                    val rect = image(i).fetchSemanticsNode().boundsInRoot
                    rect.width > first.width && kotlin.math.abs(rect.height - rect.width * sizes[i].second / sizes[i].first) <= 2f
                }
            }
            image(2).performClick()
            compose.onNodeWithText("保存图片").assertIsDisplayed()
            compose.onNodeWithText("分享图片").assertIsDisplayed()
            compose.onNodeWithContentDescription("关闭图片预览").performClick()
        } finally { files.forEach { it.delete() } }
    }

    @Test fun initialEditorPositionIsStartAndLongPressDoesNotInvokeMore() {
        var opened = false
        compose.setContent { MaterialTheme {
            Column {
                com.afyzfur.afyzhub.ui.settings.SettingsTextFieldItem(title = "角色", value = "已保存的角色\n第二行", onValueChange = {}, singleLine = false)
                for (role in listOf("user", "assistant")) {
                    MessageBlock(Message(1, 1, "select $role", role, createdAt = 0), MessageDisplayOptions(showTokenUsage = false),
                        ChatAppearance(showUserAvatar = false, showAssistantAvatar = false), "test", onLongPress = { opened = true })
                }
            }
        } }
        val selection = androidx.compose.ui.semantics.SemanticsProperties.TextSelectionRange
        assertEquals(androidx.compose.ui.text.TextRange.Zero, compose.onNode(hasSetTextAction()).fetchSemanticsNode().config[selection])
        for (role in listOf("user", "assistant")) {
            compose.onNodeWithText("select $role", useUnmergedTree = true).performTouchInput { longClick() }
            compose.runOnIdle { assertFalse(opened) }
        }
    }

    @Test fun actualModelSurvivesSwitchAndStatsMoveTogetherBelowActions() {
        var model by mutableStateOf("会话模型")
        var msg by mutableStateOf(Message(2, 1, "回复", "assistant", createdAt = 0, model = "gpt-4o", parentId = 1,
            promptTokens = 12000, completionTokens = 1000, cachedTokens = 9000, latencyMs = 20000, versions = listOf(2L, 3L)))
        compose.setContent { MaterialTheme {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val speech = remember { ReplySpeech(ctx) }
            val options = MessageDisplayOptions(showModelName = false)
            Box(Modifier.width(280.dp)) {
                MessageBlock(msg, options, ChatAppearance(showAssistantAvatar = true), "配置名", conversationModel = model) {
                    ReplyActions(msg, options, false, speech, {}, {}, { "" }, {})
                }
            }
        } }
        fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("reply-avatar").assertWidthIsEqualTo(30.dp)
        val icon = compose.onNodeWithTag("assistant-model-gpt-4o", useUnmergedTree = true)
        icon.assertWidthIsEqualTo(26.dp).assertHeightIsEqualTo(26.dp)
        assertEquals(bounds("reply-header").center.y, bounds("reply-avatar").center.y, 1f)
        assertTrue(bounds("reply-model").left > bounds("reply-avatar").right)
        assertEquals(bounds("reply-model").left, bounds("reply-time").left, 1f)
        assertTrue(bounds("reply-model").bottom <= bounds("reply-time").top)
        compose.onNodeWithText("gpt-4o").assertIsDisplayed()
        compose.runOnIdle { model = "新选择" }
        compose.onNodeWithText("gpt-4o").assertIsDisplayed()
        compose.onNodeWithTag("metadata-chip").assertDoesNotExist()
        val buttons = bounds("reply-buttons")
        val versions = bounds("reply-versions")
        val stats = bounds("reply-stats")
        assertTrue(buttons.right <= versions.left || buttons.bottom <= versions.top)
        assertTrue(stats.top >= maxOf(buttons.bottom, versions.bottom))
        assertEquals(bounds("reply-actions").right, versions.right, 1f)
        assertEquals(buttons.left + with(compose.density) { 10.dp.roundToPx() }, stats.left, 1f)
        listOf("↑12k", "↓1k", "50 tok/s", "20s", "缓存 9k", "命中 75%").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        compose.runOnIdle { msg = msg.copy(id = 3, model = "另一分支", cachedTokens = 0, latencyMs = null) }
        compose.onNodeWithText("另一分支").assertIsDisplayed()
        compose.onNodeWithText("命中 0%").assertIsDisplayed()
        compose.onNodeWithText("tok/s", substring = true).assertDoesNotExist()
        compose.onNodeWithText("20s").assertDoesNotExist()
        compose.runOnIdle { msg = msg.copy(model = " ") }
        compose.onNodeWithText("新选择").assertIsDisplayed()
        compose.onNodeWithText("配置名").assertDoesNotExist()
    }

    @Test fun fullStatsStayOnOneLineBelowActionsEvenOnWideScreens() {
        val msg = Message(2, 1, "正文", "assistant", createdAt = 0, promptTokens = 512, completionTokens = 25,
            latencyMs = 1000, cachedTokens = 128)
        compose.setContent { MaterialTheme {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val speech = remember { ReplySpeech(ctx) }
            val density = androidx.compose.ui.platform.LocalDensity.current
            CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides Density(density.density / 2, 1f)) {
                Column(Modifier.width(540.dp)) {
                    ReplyActions(msg, MessageDisplayOptions(), false, speech, {}, {}, { "" }, {})
                }
            }
        } }
        fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val buttons = bounds("reply-buttons")
        val stats = bounds("reply-stats")
        compose.onNodeWithTag("reply-versions").assertDoesNotExist()
        assertTrue(stats.top >= buttons.bottom)
        val first = compose.onNodeWithText("↑512").fetchSemanticsNode().boundsInRoot
        val speed = compose.onNodeWithText("25 tok/s").fetchSemanticsNode().boundsInRoot
        val rate = compose.onNodeWithText("命中 25%").fetchSemanticsNode().boundsInRoot
        assertEquals(first.top, speed.top, 1f)
        assertEquals(first.top, rate.top, 1f)
        assertTrue(first.right < speed.left && speed.right < rate.left)
    }

    @Test fun replyVersionControlsTranslateOnlyTheSelectedAnswer() {
        val msg = Message(2, 1, "<think>hidden</think>正文", "assistant", createdAt = 0, model = "test", versions = listOf(2L, 3L), parentId = 1)
        var picked = 0L
        var calls = 0
        var regenerated = 0L
        var more = 0L
        compose.setContent { MaterialTheme {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val speech = remember { ReplySpeech(ctx) }
            Column(Modifier.width(300.dp)) {
                ReplyActions(msg, MessageDisplayOptions(), false, speech, { regenerated = it }, { picked = it },
                    { calls++; "translation" }, { more = it.id })
            }
        } }
        compose.onNodeWithContentDescription("复制正文").performClick()
        compose.onNodeWithContentDescription("朗读").assertIsEnabled().assertHasClickAction()
        compose.onNodeWithContentDescription("重新生成").performClick()
        compose.onNodeWithContentDescription("更多操作").performClick()
        compose.runOnIdle { assertEquals(2L, regenerated); assertEquals(2L, more) }
        assertEquals("正文", msg.plainAnswer())
        assertEquals(listOf("缓存 0", "命中 0%"), cacheReadings(0, 99))
        assertEquals(listOf("缓存 —", "命中 —"), cacheReadings(null, 99))
        assertEquals(listOf("缓存 120", "命中 —"), cacheReadings(120, 99))
        compose.onNodeWithText("1/2").assertIsDisplayed()
        compose.onNodeWithContentDescription("上一版").assertIsNotEnabled()
        compose.onNodeWithContentDescription("翻译").performClick()
        compose.onNodeWithText("translation").assertIsDisplayed()
        compose.onNodeWithText("收起").performClick()
        compose.onNodeWithContentDescription("翻译").performClick()
        compose.onNodeWithContentDescription("下一版").performClick()
        compose.runOnIdle { assertEquals(3L, picked); assertEquals(1, calls) }
    }

    @Test fun horizontalContentOwnsDragEvenAtItsEdge() {
        val owner = HorizontalTouch()
        var opens = 0
        compose.setContent { MaterialTheme {
            CompositionLocalProvider(LocalHorizontalTouch provides owner) {
                Column(Modifier.width(260.dp).pointerInput(owner) {
                    awaitEachGesture {
                        val start = awaitHorizontalOwner(owner)
                        val gesture = ChatGestureState(viewConfiguration.touchSlop, 32f,
                            drawerEligible = drawerGestureEligible(false, false, owner.reserved), drawerInitiallyOpen = false)
                        var last = start.position
                        while (true) {
                            val change = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.first()
                            if (!change.pressed) break
                            val d = change.position - last
                            last = change.position
                            if (gesture.move(d.x, d.y).drawerTarget == true) opens++
                        }
                    }
                }) {
                    com.afyzfur.afyzhub.ui.components.MarkdownText(
                        "| A | B | C | D | E | F |\n| --- | --- | --- | --- | --- | --- |\n| a | b | c | d | e | f |\n\n```kt\n" + "abcdef".repeat(18) + "\n```", Color.Black)
                    androidx.compose.material3.Text("普通正文", Modifier.fillMaxWidth())
                }
            }
        } }
        val colBounds = (0..1).map { r -> (0..1).map { c ->
            compose.onNodeWithTag("cell-$r-$c", true).fetchSemanticsNode().boundsInRoot
        } }
        assertEquals(colBounds[0][0].right, colBounds[1][0].right, 1f)
        assertEquals(colBounds[0][1].left, colBounds[1][1].left, 1f)
        assertEquals(colBounds[1][0].height, colBounds[1][1].height, 1f)
        for (tag in listOf("markdown-table", "markdown-code")) {
            val node = compose.onNodeWithTag(tag, true)
            fun offset() = node.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange].value()
            fun drag(direction: Float) = node.performTouchInput {
                down(center)
                val dx = direction * width * 0.1f
                repeat(4) { moveBy(Offset(dx, 0f), 75) }
                advanceEventTime(200)
                up()
            }
            drag(1f)
            drag(-1f)
            val start = offset()
            assertTrue("$tag must scroll left, offset=$start", start > 0f)
            drag(1f)
            val end = offset()
            assertTrue("$tag must scroll back: $start -> $end", end < start)
        }
        compose.runOnIdle { assertEquals(0, opens) }
        compose.onNodeWithText("普通正文").performTouchInput { swipeRight() }
        compose.runOnIdle { assertEquals(1, opens) }
    }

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

    @Test fun answerOnlyAndEmptyThinkingTagsHaveNoThinkingPlaceholder() {
        var text by mutableStateOf("直接回答")
        compose.setContent { MaterialTheme {
            MessageBlock(Message(1, 1, text, "assistant", createdAt = 0), MessageDisplayOptions(),
                ChatAppearance(showAssistantAvatar = false), "test")
        } }
        for (content in listOf("直接回答", "<think></think>直接回答", "<think>  </think>直接回答", "<think>")) {
            compose.runOnIdle { text = content }
            compose.onNodeWithTag("message-reasoning").assertDoesNotExist()
            compose.onNodeWithTag("reasoning-unavailable").assertDoesNotExist()
            compose.onNodeWithText("思考过程 · 接口未返回").assertDoesNotExist()
        }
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
        assertTrue(bottom.y <= 484)
    }

    @Test fun messageMenuFirstAndLastRowsReachAllPanelEdges() {
        compose.setContent { MaterialTheme {
            MessageActionSheet(false, {}, {}, {}, {})
        } }
        val panel = compose.onNodeWithTag("message-action-popup").fetchSemanticsNode().boundsInRoot
        // Use the actual localized first/last rows rather than a hard-coded menu height.
        val first = compose.onNodeWithText("复制消息").fetchSemanticsNode().boundsInRoot
        assertEquals(panel.left, first.left, 1f)
        assertEquals(panel.right, first.right, 1f)
        assertEquals(panel.top, first.top, 1f)
        val targets = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            .filter { it.boundsInRoot.width >= panel.width - 1f }
        val last = targets.maxBy { it.boundsInRoot.bottom }.boundsInRoot
        assertEquals(panel.bottom, last.bottom, 1f)
        assertTrue("Action targets are not text-height strips", first.height >= 48f)
    }

    @Test fun conversationDeleteRowReachesPanelBottomAndFullWidth() {
        compose.setContent { MaterialTheme {
            ConversationActionSheet(ConversationItem(1, "测试会话", 0, null, null), emptyList(),
                {}, {}, {}, {}, {}, {}, {})
        } }
        val panel = compose.onNodeWithTag("conversation-action-popup").fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithText("测试会话").fetchSemanticsNode().boundsInRoot
        val divider = compose.onNodeWithTag("conversation-header-divider").fetchSemanticsNode().boundsInRoot
        assertEquals(title.top - panel.top, divider.top - title.bottom, 1f)
        val row = compose.onNodeWithTag("conversation-action-删除对话").fetchSemanticsNode().boundsInRoot
        assertEquals(panel.left, row.left, 1f)
        assertEquals(panel.right, row.right, 1f)
        assertEquals(panel.bottom, row.bottom, 1f)
        compose.onNodeWithTag("conversation-action-删除对话").performClick()
        compose.onNodeWithText("测试会话", substring = true).assertExists()
    }

    @Test fun newTextFadesWithoutDimmingEarlierGlyphsOrMovingTheLine() {
        var text by mutableStateOf("旧旧")
        var streaming by mutableStateOf(true)
        compose.setContent { MaterialTheme {
            Box(Modifier.width(260.dp).background(Color.White).testTag("ink")) {
                com.afyzfur.afyzhub.ui.components.MarkdownText(text, Color.Black, streaming = streaming)
            }
        } }
        val ink = compose.onNodeWithTag("ink")
        fun darkness(from: Int, to: Int): Float {
            val pixels = ink.captureToImage().toPixelMap()
            var result = 0f
            for (x in from until to) for (y in 0 until pixels.height) result += 1f - pixels[x,y].red
            return result
        }
        compose.mainClock.advanceTimeBy(250)
        val width = compose.onNodeWithText("旧旧").fetchSemanticsNode().boundsInRoot.width.toInt()
        val old = darkness(0, width)
        assertTrue(old > 0f)
        val height = ink.fetchSemanticsNode().boundsInRoot.height
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { text += "新新" }
        compose.mainClock.advanceTimeBy(32)
        val start = darkness(width, width * 2)
        compose.runOnIdle { text += "字字" }
        compose.mainClock.advanceTimeBy(64)
        val middle = darkness(width, width * 2)
        assertEquals(old, darkness(0, width), 1f)
        assertEquals(height, ink.fetchSemanticsNode().boundsInRoot.height, 0.1f)
        compose.runOnIdle { streaming = false }
        compose.mainClock.advanceTimeByFrame()
        val end = darkness(width, width * 2)
        assertTrue("Expected gradual reveal: $start, $middle, $end", start > 0f && start < middle && middle < end)
        val completed = darkness(0, width * 3)
        compose.mainClock.advanceTimeBy(250)
        assertEquals(completed, darkness(0, width * 3), 1f)
        compose.mainClock.autoAdvance = true
    }

    @Test fun streamingBurstRevealsInStepsAndCompletionImmediatelyShowsFullAnswer() {
        val burst = "这是模型持续返回的中文回答，包含 emoji 😀，并且不会丢失任何文字。"
        var message by mutableStateOf(Message(8, 1, "首段", "assistant", status = "sending", createdAt = 0))
        compose.setContent { MaterialTheme {
            MessageBlock(message, MessageDisplayOptions(), ChatAppearance(), "test")
        } }
        compose.onNodeWithText("首段").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { message = message.copy(content = "首段$burst") }
        val initialNode = compose.onNodeWithTag("message-body").fetchSemanticsNode().id
        compose.mainClock.advanceTimeBy(48)
        compose.onNodeWithText("首段这", substring = true).assertIsDisplayed()
        compose.onNodeWithText("首段$burst").assertDoesNotExist()
        var last = "首段"
        repeat(4) {
            val node = compose.onNodeWithText("首段", substring = true, useUnmergedTree = true).fetchSemanticsNode()
            val current = node.config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
            assertTrue(current.startsWith(last) && "首段$burst".startsWith(current))
            last = current
            compose.mainClock.advanceTimeByFrame()
        }
        compose.runOnIdle { message = message.copy(status = "success") }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("首段$burst").assertIsDisplayed()
        assertEquals(initialNode, compose.onNodeWithTag("message-body").fetchSemanticsNode().id)
        compose.mainClock.autoAdvance = true
    }

    @Test fun assistantPlatesShareColorAndAvatarHasNoDisc() {
        val backdrop = Color(0xFF506070)
        compose.setContent { MaterialTheme {
            Box(Modifier.fillMaxWidth().background(backdrop).testTag("backdrop")) {
                MessageBlock(Message(2, 1, "<think>x</think><web_search>q</web_search>正文", "assistant",
                    createdAt = 0, model = "gpt-4o", latencyMs = 123), MessageDisplayOptions(showTokenUsage = false, showLatency = true),
                    ChatAppearance(showAssistantAvatar = true), "test", bodyOpacity = 0.6f,
                    thinkingOpacity = 0.6f, searchOpacity = 0.6f)
            }
        } }
        fun pixels(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).captureToImage().toPixelMap()
        fun plate(tag: String): Color {
            val map = pixels(tag)
            return map[with(compose.density) { 4.dp.roundToPx() }, map.height / 2]
        }
        val body = plate("message-body")
        assertNotEquals(backdrop, body)
        listOf("message-reasoning", "message-search").forEach { assertEquals(it, body, plate(it)) }
        compose.onNodeWithText("123ms").assertIsDisplayed()
        compose.onNodeWithTag("metadata-chip").assertDoesNotExist()
        val root = pixels("backdrop")
        assertEquals(backdrop, root[with(compose.density) { 1.dp.roundToPx() }, with(compose.density) { 16.dp.roundToPx() }])
    }

    @Test fun pendingAssistantUsesActualModelAndYieldsToReasoningOrAnswer() {
        var message by mutableStateOf(Message(2, 1, "", "assistant", status = "sending", createdAt = 0, model = "gpt-4o"))
        compose.setContent { MaterialTheme {
            MessageBlock(message, MessageDisplayOptions(),
                ChatAppearance(showAssistantAvatar = true), "配置名")
        } }
        compose.onNodeWithTag("assistant-model-gpt-4o", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("assistant-waiting").assertIsDisplayed()
        compose.runOnIdle { message = message.copy(content = "<think>正在分析") }
        compose.onNodeWithTag("assistant-waiting").assertDoesNotExist()
        compose.onNodeWithTag("message-reasoning").assertIsDisplayed()
        compose.runOnIdle { message = message.copy(content = "第一段") }
        compose.onNodeWithText("第一段").assertIsDisplayed()
        compose.onNodeWithTag("assistant-waiting").assertDoesNotExist()
    }

    @Test fun logCardBottomPaddingAndLongPressUseTheWholeCard() {
        var selecting by mutableStateOf(false)
        var toggled = false
        val entry = com.afyzfur.afyzhub.data.log.RequestLogEntry(
            id = 5, startedAt = 0, host = "example.test", provider = null, model = null,
            method = "POST", url = "https://example.test", headers = emptyMap(), requestBody = null,
            statusCode = 200, responseBody = null, error = null, durationMs = 12
        )
        compose.setContent { MaterialTheme {
            com.afyzfur.afyzhub.ui.settings.LogCard(entry, {}, selecting, selecting,
                onLongPress = { selecting = true }, onToggleSelect = { toggled = true })
        } }
        val card = compose.onNodeWithTag("request-log-5")
        card.performTouchInput { click(Offset(center.x, height - 5f)) }
        compose.onNodeWithText("URL", useUnmergedTree = true).assertIsDisplayed()
        card.performTouchInput { longClick(Offset(center.x, 5f)) }
        compose.runOnIdle { assertTrue(selecting) }
        card.performClick()
        compose.runOnIdle { assertTrue(toggled) }
    }

    @Test fun drawerEndsRemainReachableBetweenFixedPanels() {
        val rows = List(24) { ConversationItem(it.toLong(), "标题 $it", 100L - it, "简介", null) }
        var created = 0
        var picked = 0
        var opened = 0
        var modelName by mutableStateOf("qwen-" + "long-model-name-".repeat(8))
        var visible by mutableStateOf(true)
        compose.setContent { MaterialTheme {
            ConversationDrawer(rows, null, modelName, ChatAppearance(), drawerVisible = visible,
                onConversationClick = {}, onNewConversation = { created++ }, onDeleteConversation = {},
                onSettingsClick = { opened++ }, onModelClick = { picked++ },
                modifier = Modifier.width(300.dp).background(Color.Magenta))
        } }
        fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val top = bounds("drawer-top")
        val bottom = bounds("drawer-bottom")
        val actions = compose.onAllNodes(hasAnyAncestor(hasTestTag("drawer-bottom")) and hasClickAction())
        actions.assertCountEquals(2)
        val model = bounds("drawer-model")
        val settings = bounds("drawer-settings")
        val buttonSize = with(compose.density) { 48.dp.toPx() }
        assertEquals(with(compose.density) { 10.dp.toPx() }, settings.left - model.right, 1.5f)
        val search = bounds("drawer-search")
        val groups = bounds("drawer-groups")
        assertTrue(groups.left >= search.right - 1f)
        for (tag in listOf("drawer-search", "drawer-groups")) {
            assertEquals(buttonSize, bounds(tag).width, 1.5f)
            val pixels = compose.onNodeWithTag(tag).captureToImage().toPixelMap()
            assertEquals(Color.Magenta, pixels[pixels.width / 2, pixels.height / 5])
        }
        assertEquals(buttonSize, model.height, 1.5f)
        assertEquals(model.height, settings.height, 1f)
        assertEquals(settings.width, settings.height, 1f)
        assertEquals(model.center.y, settings.center.y, 1f)
        val create = bounds("drawer-new")
        val fill = compose.onNodeWithTag("drawer-new").captureToImage().toPixelMap()
        assertEquals(androidx.compose.material3.lightColorScheme().primaryContainer, fill[fill.width / 8, fill.height / 2])
        val first = bounds("conversation-row-0")
        assertEquals(first.left, create.left, 1f)
        assertEquals(first.right, create.right, 1f)
        assertEquals(first.left, model.left, 1f)
        assertEquals(first.right, settings.right, 1f)
        val label = compose.onNodeWithTag("drawer-new-label", true).fetchSemanticsNode().boundsInRoot
        val plus = compose.onNodeWithTag("drawer-new-icon", true).fetchSemanticsNode().boundsInRoot
        assertEquals(create.center.x, (plus.left + label.right) / 2f, 1.5f)
        assertEquals(with(compose.density) { 8.dp.toPx() }, bounds("conversation-row-1").top - first.bottom, 1.5f)
        val title = compose.onNodeWithTag("conversation-title-0", true).fetchSemanticsNode().boundsInRoot
        val summary = compose.onNodeWithTag("conversation-summary-0", true).fetchSemanticsNode().boundsInRoot
        val inset = with(compose.density) { 11.dp.toPx() }
        assertEquals(inset, title.top - first.top, 1f)
        assertEquals(inset, first.bottom - summary.bottom, 1f)
        assertTrue(first.height >= buttonSize - 1f)
        val card = compose.onNodeWithTag("conversation-row-0").captureToImage().toPixelMap()
        val corner = with(compose.density) { 8.dp.roundToPx() }
        assertEquals(Color.Magenta, card[0, 0])
        assertEquals(card[card.width / 2, corner], card[corner, corner])

        val name = compose.onNodeWithTag("drawer-model-name", useUnmergedTree = true)
        fun offset() = name.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange].value()
        name.assertTextEquals(modelName)
        assertEquals(0f, offset(), 0f)
        name.performTouchInput { swipeLeft() }
        val forward = offset()
        assertTrue(forward > 0f)
        name.performTouchInput { swipeRight() }
        assertTrue(offset() < forward)
        name.performTouchInput { swipeLeft() }
        assertTrue(offset() > 0f)
        compose.runOnIdle { modelName = "other-$modelName" }
        assertEquals(0f, offset(), 0f)
        name.performTouchInput { swipeLeft() }
        assertTrue(offset() > 0f)
        compose.runOnIdle { visible = false }
        compose.runOnIdle { visible = true }
        assertEquals(0f, offset(), 0f)
        assertEquals(model, bounds("drawer-model"))
        assertEquals(settings, bounds("drawer-settings"))
        compose.runOnIdle { assertEquals(0, picked) }
        compose.onNodeWithTag("drawer-new").performClick()
        name.performTouchInput { click() }
        compose.onNodeWithTag("drawer-settings").performClick()
        compose.runOnIdle { assertEquals(listOf(1,1,1), listOf(created,picked,opened)) }
        assertTrue(bounds("conversation-row-0").top >= top.bottom)
        compose.onNodeWithTag("drawer-list").performScrollToNode(hasTestTag("conversation-row-23"))
        compose.onNodeWithTag("conversation-row-23").assertIsDisplayed()
        assertTrue(bounds("conversation-row-23").bottom <= bottom.top)
        assertEquals(top, bounds("drawer-top"))
        assertEquals(bottom, bounds("drawer-bottom"))
    }

    @Test fun selectedConversationLongPressOnTitleUsesWholeRowTarget() {
        compose.setContent { MaterialTheme {
            Box(Modifier.fillMaxSize()) {
                ConversationDrawer(listOf(ConversationItem(9, "选中标题", 0, "简介", null)), 9, "test",
                    ChatAppearance(showUserAvatar = false), onConversationClick = {}, onNewConversation = {},
                    onDeleteConversation = {}, onSettingsClick = {}, onModelClick = {})
            }
        } }
        val row = compose.onNodeWithTag("conversation-row-9").fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithTag("conversation-title-9", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(row.height > title.height)
        compose.onNodeWithTag("conversation-title-9", useUnmergedTree = true).performTouchInput { longClick() }
        compose.onNodeWithTag("conversation-action-popup").assertIsDisplayed()
    }

    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @Test fun fullscreenSharesTextSelectionAttachmentsAndSubmitState() {
        val file = "![示例](afyzhub-file:aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa.txt)"
        var draft by mutableStateOf("甲乙\n丙  \n$file")
        var loading by mutableStateOf(false)
        var sent = ""
        compose.setContent { MaterialTheme {
            ChatInputBar(draft, { draft = it }, { sent = draft; draft = ""; loading = true }, {},
                "test", loading, applyWindowInsets = false)
        } }
        val bar = compose.onNodeWithTag("chat-editor")
        val expand = compose.onNodeWithTag("expand-editor")
        val full = bar
        val normalHeight = bar.fetchSemanticsNode().boundsInRoot.height
        val selection = androidx.compose.ui.semantics.SemanticsProperties.TextSelectionRange
        bar.performTextInputSelection(androidx.compose.ui.text.TextRange(1, 2))
        expand.performClick()
        full.assertIsDisplayed().assertTextEquals("甲乙\n丙  ")
        assertTrue(full.fetchSemanticsNode().boundsInRoot.height > normalHeight)
        compose.onNodeWithTag("send-button").assertIsDisplayed()
        assertEquals(androidx.compose.ui.text.TextRange(1, 2), full.fetchSemanticsNode().config[selection])
        full.performTextInput("中文")
        compose.onNodeWithTag("collapse-editor").performClick()
        bar.assertTextEquals("甲中文\n丙  ")
        assertEquals(androidx.compose.ui.text.TextRange(3), bar.fetchSemanticsNode().config[selection])
        compose.runOnIdle { assertEquals("甲中文\n丙  \n$file", draft) }
        expand.performClick()
        compose.onNodeWithContentDescription("移除附件 示例").performClick()
        compose.runOnIdle { assertEquals("甲中文\n丙  ", draft) }
        full.performTextClearance()
        compose.runOnIdle { assertEquals("", draft) }
        compose.onNodeWithTag("send-button").assertIsNotEnabled()
        full.performTextInput("发送\n正文")
        compose.onNodeWithTag("send-button").performClick()
        compose.onNodeWithTag("collapse-editor").assertDoesNotExist()
        compose.runOnIdle { assertEquals("发送\n正文", sent); assertEquals("", draft) }
    }

    @Test fun thinkingToggleCrossfadePreservesButtonBoundsAndState() {
        var enabled by mutableStateOf(false)
        compose.setContent { MaterialTheme {
            ChatInputBar("", {}, {}, {}, "test", false, thinkingEnabled = enabled,
                thinkingEffort = ThinkingEffort.DEFAULT, applyWindowInsets = false)
        } }
        val expand = compose.onNodeWithTag("expand-editor")
        val editor = compose.onNodeWithTag("chat-editor")
        assertTrue(editor.fetchSemanticsNode().boundsInRoot.right <= expand.fetchSemanticsNode().boundsInRoot.left)
        compose.onNodeWithText("OFF").assertExists()
        val before = compose.onNodeWithTag("thinking-effort-button").fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { enabled = true }
        compose.waitForIdle()
        compose.onNodeWithText("OFF").assertDoesNotExist()
        val after = compose.onNodeWithTag("thinking-effort-button").fetchSemanticsNode().boundsInRoot
        assertEquals(before.height, after.height, 1f)
        compose.runOnIdle { enabled = false }
        compose.onNodeWithText("OFF").assertExists()
    }

    @Test fun floatingCloseWaitsForBriefExitAndDismissesOnce() {
        var opened by mutableStateOf(true)
        var dismisses = 0
        compose.setContent { MaterialTheme {
            Box(Modifier.fillMaxSize())
            if (opened) FloatingPanel(onDismiss = { opened = false; dismisses++ }, tag = "animated-panel") {
                val close = LocalDismissFloatingPanel.current
                androidx.compose.material3.TextButton(onClick = close) { androidx.compose.material3.Text("测试关闭") }
            }
        } }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("测试关闭").performClick()
        compose.mainClock.advanceTimeBy(48)
        compose.onNodeWithTag("animated-panel").assertExists()
        assertEquals(0, dismisses)
        val fading = compose.onNodeWithTag("animated-panel").fetchSemanticsNode().config[PanelOpacity]
        assertTrue("Exit must render an intermediate opacity, not jump", fading > 0f && fading < 1f)
        compose.mainClock.advanceTimeBy(240)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithTag("animated-panel").assertDoesNotExist()
        assertEquals(1, dismisses)
    }

    @Test fun inputPopoversRenderIntermediateOpacityBeforeFullyVisible() {
        var shown by mutableStateOf(false)
        compose.setContent { MaterialTheme {
            Box(Modifier.fillMaxSize())
            if (shown) ThinkingEffortSheet(true, ThinkingEffort.HIGH, false, {}, {}, {}, {})
        } }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { shown = true }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(64)
        val mid = compose.onNodeWithTag("thinking-sheet").fetchSemanticsNode().config[PanelOpacity]
        assertTrue("Enter must fade within the popup window", mid > 0f && mid < 1f)
        compose.mainClock.advanceTimeBy(240)
        assertEquals(1f, compose.onNodeWithTag("thinking-sheet").fetchSemanticsNode().config[PanelOpacity], 0.001f)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("close-thinking-panel").assertDoesNotExist()
        compose.onNodeWithTag("thinking-guidance-summary").assertTextEquals("用提示词引导非原生思考模型")
    }

    @Test fun compactPanelHasSymmetricSafeMarginsOnNarrowWindow() {
        val position = FloatingPanelPosition(Offset(350f, 450f), 24, 12, false, 24)
            .calculatePosition(IntRect.Zero, IntSize(360, 800), LayoutDirection.Ltr, IntSize(268, 420))
        assertTrue(position.x >= 24)
        assertTrue(position.x + 268 <= 336)
        assertTrue(position.y + 420 <= 752)
    }
}
