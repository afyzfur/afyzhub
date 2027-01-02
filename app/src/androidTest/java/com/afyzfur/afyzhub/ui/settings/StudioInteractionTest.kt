package com.afyzfur.afyzhub.ui.settings

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.ui.isLanEndpoint
import com.afyzfur.afyzhub.ui.localBack
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class StudioInteractionTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()

    @Test fun graphiteAndExplicitAccentStayIndependentOfGlass() {
        var dark by mutableStateOf(false)
        var glass by mutableStateOf(true)
        var override by mutableStateOf("")
        var actual=Color.Transparent
        compose.setContent {
            val side=if(dark) "dark." else "light."
            val prefs=UiPreferences().resolve(null,dark,mapOf(side+"dynamic" to "0",side+"palette" to "graphite",side+"accent" to override,"glass" to if(glass) "1" else "0"))
            com.afyzfur.afyzhub.ui.theme.LookTheme(prefs.look) {
                StudioCanvas(prefs) { val ink=studioAccent();SideEffect { actual=ink } }
            }
        }
        repeat(2) {
            compose.runOnIdle { assertEquals(actual.red,actual.green,.01f);assertEquals(actual.green,actual.blue,.01f);glass=false }
            compose.runOnIdle { assertEquals(actual.red,actual.blue,.01f);glass=true;dark=true }
        }
        compose.runOnIdle { override="#FFEE8844" }
        compose.runOnIdle { assertEquals(Color(0xFFEE8844),actual) }
    }

    @Test fun planTargetUsesOneSelectorAndKeepsLongNameAccessible() {
        val name="会话标题很长，需要完整阅读并且不能挤压旁边的操作控件"
        compose.setContent {
            var target by remember { mutableStateOf<Long?>(null) }
            MaterialTheme { Column(Modifier.width(256.dp).statusBarsPadding()) {
                PlanTarget(listOf(com.afyzfur.afyzhub.domain.model.ConversationItem(7,name,0,null,null)),target,false) { target=it }
            } }
        }
        compose.onAllNodesWithText("全局").assertCountEquals(1)
        compose.onNodeWithTag("plan-target").performClick()
        compose.onNodeWithText(name).assertIsDisplayed().performClick()
        compose.onNodeWithTag("plan-target").assertTextContains(name)
        compose.onNodeWithText("全局").assertDoesNotExist()
    }

    @Test fun narrowBubbleOptionsWrapAndKeepAllChoicesReachable() {
        val labels=listOf("默认圆润","小圆角","大圆角","轻直角","非对称","纯文字")
        var choice by mutableStateOf(labels.first())
        compose.setContent {
            val units=androidx.compose.ui.platform.LocalDensity.current
            CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(units.density,1.45f)) {
                MaterialTheme { Box(Modifier.width(252.dp).statusBarsPadding().testTag("choices")) {
                    Options(labels,choice) { choice=it }
                } }
            }
        }
        val bounds=compose.onNodeWithTag("choices").fetchSemanticsNode().boundsInRoot
        val items=labels.map { compose.onNodeWithText(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
        assertTrue(items.last().top>items.first().top)
        assertTrue(items.all { it.left>=bounds.left && it.right<=bounds.right && it.width>0 })
        compose.onNodeWithText("非对称").performClick().assertIsSelected()
    }

    @Test fun studioHomeKeepsFourAlignedGroupsAndSinglePreview() {
        compose.setContent { MaterialTheme { AppearanceHomeScreen({},{}) } }
        val preview=compose.onNodeWithTag("studio-preview",true).fetchSemanticsNode().boundsInRoot
        for(index in listOf(0,3,7,11)) {
            val group=compose.onNodeWithTag("studio-group-$index",true)
            group.performScrollTo()
            val bounds=group.fetchSemanticsNode().boundsInRoot
            assertEquals(preview.left,bounds.left,1f)
            assertEquals(preview.right,bounds.right,1f)
        }
        compose.onAllNodesWithTag("studio-preview",true).assertCountEquals(1)
    }

    @Test fun motionPresetsAndSwitchReflectStoredValuesInBothThemes() {
        val store=object:androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
            override val data=kotlinx.coroutines.flow.MutableStateFlow(androidx.datastore.preferences.core.emptyPreferences())
            override suspend fun updateData(transform:suspend (androidx.datastore.preferences.core.Preferences)->androidx.datastore.preferences.core.Preferences):androidx.datastore.preferences.core.Preferences {
                data.value=transform(data.value)
                return data.value
            }
        }
        val job=kotlinx.coroutines.SupervisorJob()
        val repo=SettingsRepository(store,kotlinx.coroutines.CoroutineScope(job+kotlinx.coroutines.Dispatchers.Main.immediate))
        var dark by mutableStateOf(true)
        try {
            compose.setContent {
                val prefs by repo.uiPreferences.collectAsState()
                val base=androidx.compose.ui.platform.LocalDensity.current
                CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density,if(dark) 1f else 1.35f)) {
                    com.afyzfur.afyzhub.ui.theme.LookTheme(prefs.look.copy(dark=dark)) {
                        Box(Modifier.width(320.dp)) { StudioPage(AppearanceSection.MOTION,repo,prefs,null,{}) {} }
                    }
                }
            }
            compose.onNodeWithTag("studio-toggle").performClick()
            compose.onNodeWithText("标准").assertIsSelected()
            compose.onNodeWithText("快速").performClick().assertIsSelected()
            compose.onNodeWithText("145").assertExists()
            compose.onNodeWithText("无动画").performScrollTo().performClick().assertIsSelected()
            compose.onNodeWithText("重播示例").performScrollTo().performClick()
            compose.onNodeWithText("新的文字正在出现…").assertExists()
            val fade=compose.onNodeWithTag("studio-switch-fade")
            fade.performScrollTo().assertIsOn().performClick().assertIsOff()
            compose.waitUntil(5000) { repo.uiPreferences.value.look["fade"]=="0" }
            compose.runOnIdle { dark=false }
            fade.performScrollTo().assertIsOff()
            compose.onNodeWithText("快速").performScrollTo().assertIsSelected()
            compose.onNodeWithTag("studio-block-animation",true).assertExists()
            compose.onNodeWithTag("studio-block-fade",true).assertExists()
            compose.onNodeWithTag("studio-block-modelTick",true).assertExists()
            compose.onNodeWithText("标准").performScrollTo().performClick().assertIsSelected()
            compose.onNodeWithText("100").assertExists()
            compose.runOnIdle { dark=true }
            compose.onNodeWithText("快速").assertIsNotSelected()
        } finally { job.cancel() }
    }

    @Test fun planDetailReturnsToGroupedList() {
        val job=kotlinx.coroutines.SupervisorJob()
        val store=object:androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
            override val data=kotlinx.coroutines.flow.MutableStateFlow(androidx.datastore.preferences.core.emptyPreferences())
            override suspend fun updateData(transform:suspend (androidx.datastore.preferences.core.Preferences)->androidx.datastore.preferences.core.Preferences):androidx.datastore.preferences.core.Preferences = error("Preview must not save")
        }
        try {
            val repo=SettingsRepository(store,kotlinx.coroutines.CoroutineScope(job+kotlinx.coroutines.Dispatchers.Main.immediate))
            compose.setContent { MaterialTheme { StudioPage(AppearanceSection.TRANSFER,repo,UiPreferences(),null,{}) {} } }
            compose.onNodeWithTag("theme-transfer").assertIsDisplayed()
            compose.onNodeWithTag("plan-${builtInPlans.keys.first()}").performScrollTo().performClick()
            compose.onNodeWithTag("studio-preview",true).assertExists()
            compose.onNodeWithText("选择应用范围").performScrollTo().performClick()
            compose.onNodeWithTag("plan-target").assertIsDisplayed()
            compose.onNodeWithTag("plan-categories",true).assertIsDisplayed()
            val first=compose.onNodeWithText("主题配色").assertIsOn().fetchSemanticsNode().boundsInRoot
            val second=compose.onNodeWithText("界面颜色").assertIsOn().fetchSemanticsNode().boundsInRoot
            assertTrue(first.bottom<=second.top && first.height>0 && second.height>0)
            compose.onNodeWithText("仅排版").performClick()
            compose.onNodeWithText("主题配色").assertIsOff()
            compose.onNodeWithText("取消").performClick()
            compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithTag("theme-transfer").assertExists()
            compose.onNodeWithTag("studio-preview",true).assertDoesNotExist()
        } finally { job.cancel() }
    }

    @Test fun paletteMovesCheckAndColorDialogCancelsWithoutSaving() {
        var choice by mutableStateOf("graphite")
        var open by mutableStateOf(false)
        var saved=false
        compose.setContent {
            MaterialTheme {
                val prefs=UiPreferences().resolve(null,false)
                StudioCanvas(prefs) {
                    Column(Modifier.statusBarsPadding()) {
                        androidx.compose.material3.TextButton(onClick={open=true}) { androidx.compose.material3.Text("选颜色") }
                        StudioPalette(choice) { choice=it }
                    }
                    if(open) ColorPanel(schema.getValue("light.text"),prefs,{}, { _,_ -> saved=true },{},{open=false})
                }
            }
        }
        compose.onNodeWithTag("palette-graphite").assertIsSelected()
        compose.onNodeWithTag("palette-blue").performClick().assertIsSelected()
        compose.onNodeWithTag("palette-graphite").assertIsNotSelected()
        compose.onNodeWithText("选颜色").performClick()
        compose.onNodeWithTag("studio-hsv").performScrollTo().performTouchInput { click(center) }
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithTag("studio-hsv").assertDoesNotExist()
        assertFalse(saved)
    }

    @Test fun fontPreviewUsesWholeCardAndCanCollapseAndReopen() {
        compose.setContent {
            var shown by remember { mutableStateOf(true) }
            MaterialTheme {
                Column(Modifier.fillMaxSize().background(Color.Magenta).statusBarsPadding().padding(top=12.dp)) {
                    val prefs=UiPreferences().resolve(null,false,mapOf("light.bg" to "纯色","light.start" to "#FF112233"))
                    CollapsiblePreview(prefs,"type",shown,{shown=!shown},"重置") {}
                    SessionCard(1L,"会话",0) {}
                }
            }
        }
        val card=compose.onNodeWithTag("studio-preview",true)
        val session=compose.onNodeWithTag("appearance-session-1")
        val wallpaper=compose.onNodeWithTag("studio-wallpaper",true)
        val pixels=card.captureToImage().toPixelMap()
        assertEquals(Color.Magenta,pixels[0,0])
        assertEquals(Color(0xff112233),pixels[3,pixels.height/2])
        assertEquals(Color(0xff112233),pixels[pixels.width-4,pixels.height/2])
        assertEquals(card.fetchSemanticsNode().boundsInRoot.width,wallpaper.fetchSemanticsNode().boundsInRoot.width,1f)
        val image=session.captureToImage().toPixelMap()
        assertEquals(Color.Magenta,image[0,0])
        assertNotEquals(Color.Magenta,image[image.width/2,image.height/2])
        val top=session.fetchSemanticsNode().boundsInRoot.top
        val toggle=compose.onNodeWithTag("studio-toggle")
        toggle.performClick()
        card.assertDoesNotExist()
        assertTrue(session.fetchSemanticsNode().boundsInRoot.top<top)
        toggle.performClick()
        card.assertIsDisplayed()
        assertEquals(top,session.fetchSemanticsNode().boundsInRoot.top,1f)
        compose.mainClock.autoAdvance=false
        try {
            toggle.performClick()
            compose.mainClock.advanceTimeBy(75)
            toggle.performClick()
        } finally { compose.mainClock.autoAdvance=true }
        card.assertIsDisplayed()
        assertEquals(top,session.fetchSemanticsNode().boundsInRoot.top,1f)
    }

    @Test fun overviewFitsWithoutInternalScrollingAndSwitchesToRealSamples() {
        var scene by mutableStateOf("")
        var enlarged by mutableStateOf(false)
        compose.setContent {
            val density=androidx.compose.ui.platform.LocalDensity.current
            CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
                androidx.compose.ui.unit.Density(density.density,if(enlarged) 1.45f else 1f)) {
                MaterialTheme {
                    Column(Modifier.width(320.dp).statusBarsPadding()) {
                        val prefs=UiPreferences().resolve(null,true,mapOf("floating" to if(enlarged) "1" else "0",
                            "dark.bg" to "纯色","dark.start" to "#FF112233","userVisible" to "1","date" to "时分"))
                        StudioPreview(prefs,scene)
                    }
                }
            }
        }
        fun bounds(tag:String):androidx.compose.ui.geometry.Rect {
            val c=compose.onNodeWithTag(tag,true).fetchSemanticsNode().layoutInfo.coordinates
            return androidx.compose.ui.geometry.Rect(c.localToRoot(androidx.compose.ui.geometry.Offset.Zero),
                c.localToRoot(androidx.compose.ui.geometry.Offset(c.size.width.toFloat(),c.size.height.toFloat())))
        }
        repeat(2) {
            val card=bounds("studio-preview")
            val wall=bounds("studio-wallpaper")
            assertEquals(card,wall)
            val top=bounds("chat-top-bubbles")
            val input=bounds("chat-input-surface")
            assertTrue(top.bottom<=bounds("reply-header").top && bounds("user-header").bottom<input.top)
            for(tag in listOf("chat-title-bubble","reply-model","user-avatar","chat-editor","expand-editor","thinking-effort-button","attach-menu-button","send-button")) {
                val rect=bounds(tag)
                assertTrue("$tag $rect in $card",rect.width>0 && rect.height>0 && rect.top>=card.top-1 && rect.bottom<=card.bottom+1 && rect.left>=card.left-1 && rect.right<=card.right+1)
            }
            assertTrue(bounds("chat-editor").bottom<=bounds("send-button").top+1)
            compose.runOnIdle { enlarged=true }
        }
        compose.runOnIdle { scene=previewTarget("layout","drawerCorner") }
        compose.onNodeWithTag("conversation-title--1",true).assertExists()
        compose.runOnIdle { scene=previewTarget("layout","actionsGap") }
        compose.onNodeWithTag("reply-actions",true).assertExists()
        compose.onNodeWithTag("preview-drawer",true).assertDoesNotExist()
        compose.runOnIdle { scene="" }
        compose.onNodeWithTag("studio-preview",true).performTouchInput { click() }
        compose.onNodeWithText("关闭预览").assertIsDisplayed().performClick()
        compose.onNodeWithText("关闭预览").assertDoesNotExist()
    }

    @androidx.test.filters.SdkSuppress(minSdkVersion=34)
    @Test fun predictiveCancelRestoresModeAndCommitFiresOnce() {
        var exits=0
        compose.setContent {
            var active by remember { mutableStateOf(true) }
            Box(Modifier.size(160.dp).then(localBack(active) { exits++; active=false }).testTag("back-sample"))
        }
        val dispatcher=compose.activity.onBackPressedDispatcher
        fun start(edge:Int) {
            compose.runOnIdle { dispatcher.dispatchOnBackStarted(BackEventCompat(1f,1f,0f,edge)) }
            compose.runOnIdle { dispatcher.dispatchOnBackProgressed(BackEventCompat(80f,1f,.7f,edge)) }
        }
        val node=compose.onNodeWithTag("back-sample")
        val initial=node.fetchSemanticsNode().boundsInRoot
        start(BackEventCompat.EDGE_LEFT)
        compose.waitForIdle()
        assertTrue(node.fetchSemanticsNode().boundsInRoot.left>initial.left)
        compose.runOnIdle { dispatcher.dispatchOnBackCancelled() }
        compose.waitForIdle()
        assertEquals(0,exits)
        assertEquals(initial,node.fetchSemanticsNode().boundsInRoot)
        start(BackEventCompat.EDGE_RIGHT)
        compose.runOnIdle { dispatcher.onBackPressed() }
        compose.runOnIdle { assertEquals(1,exits) }
    }

    @Test fun sliderReversesBeforeReleaseAndCommitsLatestTap() {
        var value by mutableIntStateOf(50)
        val commits=mutableListOf<Int>()
        compose.setContent {
            MaterialTheme {
                StudioCanvas(UiPreferences().resolve(null,false)) {
                    Box(Modifier.width(300.dp).padding(top=72.dp)) {
                        StudioSlider(schema.getValue("inputSee"),value.toString(),{value=it},{commits+=value},{})
                    }
                }
            }
        }
        val slider=compose.onNode(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.SetProgress))
        fun thumb()=slider.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo].current
        slider.performTouchInput { down(center);moveTo(center.copy(x=width*.8f),100) }
        compose.runOnIdle { assertTrue(value>65);assertTrue(commits.isEmpty()) }
        slider.performTouchInput { moveTo(center.copy(x=width*.24f),100) }
        compose.runOnIdle { assertTrue(value<35);assertTrue(commits.isEmpty()) }
        val end=thumb()
        slider.performTouchInput { up() }
        assertEquals(end,thumb(),.01f)
        assertEquals(listOf(end.toInt()),commits)
        slider.performTouchInput { click(center.copy(x=width*.5f));click(center.copy(x=width*.88f)) }
        assertTrue(thumb()>75f)
        assertEquals(value.toFloat(),thumb(),.01f)
        assertEquals(value,commits.last())
        for(endValue in listOf(0f,100f)) {
            slider.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(endValue) }
            val track=slider.fetchSemanticsNode().boundsInRoot
            val bead=compose.onNodeWithTag("studio-thumb",true).fetchSemanticsNode().layoutInfo.coordinates
            val left=bead.localToRoot(androidx.compose.ui.geometry.Offset.Zero).x
            assertTrue(left>=track.left-1 && left+bead.size.width<=track.right+1)
            assertEquals(endValue,thumb(),.01f)
        }
    }

    @Test fun delayedWritesStayOrderedAndKeepLatestSliderValue() = kotlinx.coroutines.runBlocking {
        val gate=kotlinx.coroutines.CompletableDeferred<Unit>()
        val store=object:androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
            override val data=kotlinx.coroutines.flow.MutableStateFlow(androidx.datastore.preferences.core.emptyPreferences())
            override suspend fun updateData(transform:suspend (androidx.datastore.preferences.core.Preferences)->androidx.datastore.preferences.core.Preferences):androidx.datastore.preferences.core.Preferences {
                val next=transform(data.value)
                if(next[studioKey]!=null) gate.await()
                data.value=next
                return next
            }
        }
        val job=kotlinx.coroutines.SupervisorJob()
        try {
            val repo=SettingsRepository(store,kotlinx.coroutines.CoroutineScope(job+kotlinx.coroutines.Dispatchers.Main.immediate))
            compose.setContent {
                val prefs by repo.uiPreferences.collectAsState()
                MaterialTheme { StudioPage(AppearanceSection.LAYOUT,repo,prefs,null,{}) {} }
            }
            val slider=compose.onNode(hasAnyAncestor(hasTestTag("look-gap")) and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.SetProgress))
            slider.performScrollTo()
            fun change(n:Float) { slider.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(n) } }
            change(27f)
            compose.onNodeWithText("27").assertExists()
            change(31f)
            compose.onNodeWithText("31").assertExists()
            assertNull(store.data.value[studioKey])
            gate.complete(Unit)
            compose.waitUntil(5000) { repo.uiPreferences.value.studio.revision>=2L }
            compose.onNodeWithText("31").assertExists()
            assertEquals("31",repo.uiPreferences.value.look["gap"])
        } finally { gate.complete(Unit);job.cancel() }
    }

    @Test fun localNetworkIsNotRequestedForPublicOrLoopbackHosts() {
        assertTrue(isLanEndpoint("https://192.168.1.5:8188/v1"))
        assertTrue(isLanEndpoint("https://model.local/api"))
        assertTrue(isLanEndpoint("https://[fd00::1]:443/"))
        assertFalse(isLanEndpoint("https://api.example.org/v1"))
        assertFalse(isLanEndpoint("http://127.0.0.1:5000"))
        assertEquals(37,compose.activity.applicationInfo.targetSdkVersion)
    }
}
