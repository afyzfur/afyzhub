package com.afyzfur.afyzhub.ui.chat

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.test.filters.SdkSuppress
import com.afyzfur.afyzhub.data.settings.ChatAppearance
import com.afyzfur.afyzhub.data.settings.MessageDisplayOptions
import com.afyzfur.afyzhub.domain.model.Message
import com.afyzfur.afyzhub.domain.model.SendPhase
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import com.afyzfur.afyzhub.util.Constants
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ChatWindowTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()

    @Test @SdkSuppress(minSdkVersion=37)
    fun moreKeepsEditorAndKeyboardAndExpansionMovesWithoutGrowing() {
        val activity=compose.activity
        compose.runOnUiThread {
            WindowCompat.setDecorFitsSystemWindows(activity.window,false)
            activity.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        var inset by mutableIntStateOf(0)
        var menu by mutableStateOf(false)
        compose.setContent {
            val density=LocalDensity.current
            val keyboard=WindowInsets.ime.getBottom(density)
            SideEffect { inset=keyboard }
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    ChatContent(title="测试",providerLabel="测试",modelName="模型",searchEngine="bing",
                        thinkingEnabled=false,thinkingEffort=ThinkingEffort.DEFAULT,onOpenThinkingSettings={},
                        appearance=ChatAppearance(inputBarFloating=true),quickPrompts=emptyList(),shufflePrompts=false,
                        displayOptions=MessageDisplayOptions(),messages=listOf(Message(1,1,"测试回复",Constants.ROLE_ASSISTANT,createdAt=1)),
                        isLoading=false,sendPhase=SendPhase.IDLE,error=null,listState=rememberLazyListState(),
                        focusRequestToken=0,inputText="保留草稿",onInputChange={},onOpenDrawer={},onSend={},onStop={},
                        onPickModel={},onOpenBrowser={},onLongPress={menu=true},onRetry={},onClearError={})
                    if(menu) MessageActionSheet(false,{menu=false},{},{},{})
                }
            }
        }
        fun plate()=compose.onNodeWithTag("chat-input-surface",true).fetchSemanticsNode().boundsInRoot
        val editor=compose.onNodeWithTag("chat-editor")
        editor.performTouchInput { click() }
        compose.waitUntil(7000) { inset>0 }
        editor.assertIsFocused()
        val selection=editor.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        compose.onNodeWithContentDescription("更多操作").assertIsDisplayed().performTouchInput { click() }
        val popup=compose.onNodeWithTag("message-action-popup").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(inset>0)
        assertTrue(popup.bottom<=activity.window.decorView.height-inset+1)
        editor.assertIsFocused().assertTextEquals("保留草稿")
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        compose.waitUntil(5000) { !menu }
        compose.onNodeWithTag("message-action-popup").assertDoesNotExist()
        assertEquals(selection,editor.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange])
        assertTrue(inset>0)
        compose.onNodeWithTag("expand-editor").performClick()
        val up=plate()
        assertEquals(activity.window.decorView.height*.28f,up.height,2f)
        compose.runOnUiThread { activity.window.insetsController?.hide(android.view.WindowInsets.Type.ime()) }
        compose.waitUntil(7000) { inset==0 }
        val down=plate()
        assertTrue(down.top>up.top)
        assertEquals(up.height,down.height,1f)
        editor.assertTextEquals("保留草稿")
    }

    @Test @SdkSuppress(minSdkVersion=37)
    fun measureSplitAndAtomicCompletionFrames() {
        val collected=mutableListOf<Long>()
        val window=compose.activity.window
        val listener=android.view.Window.OnFrameMetricsAvailableListener { _,frame,_ ->
            val nanos=frame.getMetric(android.view.FrameMetrics.TOTAL_DURATION)
            if(nanos>0) collected.add(nanos)
        }
        var generation by mutableIntStateOf(0)
        var status by mutableStateOf("sending")
        var chunk by mutableStateOf("")
        val longText="<think>test</think>"+"段落 **内容**\n\n".repeat(22)+"```kt\nval a=42\n```\n\n|a|b|\n|---|---|\n|1|2|\n\n"
        compose.setContent {
            val msg=Message(100L+generation,1,longText+chunk,"assistant",status=status,createdAt=1,parentId=1,
                versions=listOf(2L,100L+generation),completionTokens=if(status=="success") 600 else null)
            MaterialTheme {
                ChatContent(title="帧测试",providerLabel="测试",modelName="模型",searchEngine="bing",
                    thinkingEnabled=false,thinkingEffort=ThinkingEffort.DEFAULT,onOpenThinkingSettings={},
                    appearance=ChatAppearance(),quickPrompts=emptyList(),shufflePrompts=false,
                    displayOptions=MessageDisplayOptions(),messages=listOf(msg),isLoading=status=="sending",
                    sendPhase=SendPhase.IDLE,error=null,listState=rememberLazyListState(),focusRequestToken=0,
                    inputText="",onInputChange={},onOpenDrawer={},onSend={},onStop={},onPickModel={},
                    onOpenBrowser={},onLongPress={},onRetry={},onClearError={})
            }
        }
        compose.runOnIdle { window.addOnFrameMetricsAvailableListener(listener,android.os.Handler(android.os.Looper.getMainLooper())) }
        try {
            val samples=Array(2) { mutableListOf<Long>() }
            // Only fully rendered frames counted by Android, not synthetic Compose time.
            for(i in 0..8) {
                compose.runOnIdle { generation++;status="sending";chunk="内容" }
                repeat(3) { compose.runOnIdle { chunk+="增量".repeat(18) } }
                compose.runOnIdle { collected.clear() }
                // Compare separate final-delta / success frames with a single committed snapshot.
                val finalText=chunk+"完成正文"
                if(i%2==1) compose.runOnIdle { chunk=finalText }
                compose.runOnIdle { chunk=finalText;status="success" }
                compose.onNodeWithText("完成正文",substring=true,useUnmergedTree=true).assertExists()
                compose.onNodeWithContentDescription("上一版").assertIsEnabled()
                compose.runOnIdle { window.decorView.postInvalidateOnAnimation() }
                compose.waitUntil(3000) { compose.runOnUiThread { collected.isNotEmpty() } }
                compose.runOnIdle { if(i>0) samples[i%2].addAll(collected) }
            }
            for((i,frames) in samples.withIndex()) {
                assertTrue(frames.isNotEmpty())
                android.util.Log.i("AfyzFrames","${if(i==0) "atomic" else "split"} frames=${frames.size} totalUs=${frames.sum()/1000} peakUs=${frames.max()/1000}")
            }
        } finally { compose.runOnUiThread { window.removeOnFrameMetricsAvailableListener(listener) } }
    }

    @Test fun translationUsesCurrentVersionAndNeverReplacesStoredText() {
        val original=Message(2,1,"**English**","assistant",createdAt=1,parentId=1,versions=listOf(2L,3L))
        var message by mutableStateOf(original)
        var mode by mutableStateOf("追加到下方")
        var requests=0
        val gate=kotlinx.coroutines.CompletableDeferred<Unit>()
        compose.setContent {
            val look=com.afyzfur.afyzhub.data.settings.Look(mapOf("translationMode" to mode,"translationSize" to "21"))
            CompositionLocalProvider(com.afyzfur.afyzhub.ui.theme.LocalLook provides look) {
                MaterialTheme {
                    ChatContent(title="翻译",providerLabel="测试",modelName="模型",searchEngine="bing",
                        thinkingEnabled=false,thinkingEffort=ThinkingEffort.DEFAULT,onOpenThinkingSettings={},
                        appearance=ChatAppearance(),quickPrompts=emptyList(),shufflePrompts=false,
                        displayOptions=MessageDisplayOptions(),messages=listOf(message),isLoading=false,
                        sendPhase=SendPhase.IDLE,error=null,listState=rememberLazyListState(),focusRequestToken=0,
                        inputText="",onInputChange={},onOpenDrawer={},onSend={},onStop={},onPickModel={},
                        onOpenBrowser={},onLongPress={},onRetry={},onClearError={},translate={ id ->
                            requests++; gate.await();if(id==3L) error("离线失败") else "译文示例"
                        })
                }
            }
        }
        val translate=compose.onNodeWithContentDescription("翻译")
        translate.performClick().assertIsNotEnabled()
        compose.runOnIdle { gate.complete(Unit) }
        compose.onNodeWithText("English").assertExists()
        compose.onNodeWithText("译文示例").assertIsDisplayed()
        compose.runOnIdle { mode="替换原文" }
        compose.onNodeWithText("English").assertDoesNotExist()
        compose.onNodeWithText("查看原文").performClick()
        compose.onNodeWithText("English").assertIsDisplayed()
        translate.performClick()
        compose.onNodeWithText("译文示例").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1,requests);message=original.copy(id=3,content="Second") }
        compose.onNodeWithTag("translation-result").assertDoesNotExist()
        translate.performClick()
        compose.onNodeWithText("离线失败").assertExists()
        compose.onNodeWithText("Second").assertExists()
        compose.runOnIdle { message=original }
        compose.onNodeWithText("译文示例").assertIsDisplayed()
        assertEquals(2,requests)
        assertEquals("**English**",message.content)
    }

    @Test @SdkSuppress(minSdkVersion=37)
    fun compactExpansionReversesFromCurrentHeight() {
        compose.setContent { MaterialTheme {
            Box(Modifier.fillMaxSize(),contentAlignment=androidx.compose.ui.Alignment.BottomCenter) {
                ChatInputBar("草稿",{},{},{},"test",false,applyWindowInsets=false)
            }
        } }
        fun height()=compose.onNodeWithTag("chat-input-surface",true).fetchSemanticsNode().boundsInRoot.height
        val start=height()
        compose.mainClock.autoAdvance=false
        compose.onNodeWithTag("expand-editor").performClick()
        compose.mainClock.advanceTimeBy(112)
        val mid=height()
        assertTrue(mid>start)
        compose.onNodeWithTag("collapse-editor").performClick()
        compose.mainClock.advanceTimeByFrame()
        assertTrue(height()>=mid-2)
        compose.mainClock.autoAdvance=true
        assertEquals(start,height(),1f)
        compose.onNodeWithTag("chat-editor").assertTextEquals("草稿")
    }

    @Test fun greetingFitsAsAPairOrLeavesRoomForEditor() {
        var height by mutableStateOf(360.dp)
        compose.setContent {
            MaterialTheme { Box(Modifier.statusBarsPadding().height(height)) {
                EmptyChatContent(listOf("今天有什么新鲜事"),avoidEditor=true)
            } }
        }
        compose.onNodeWithTag("daily-greeting").assertIsDisplayed()
        compose.runOnIdle { height=52.dp }
        compose.onNodeWithTag("daily-greeting").assertIsNotDisplayed()
        compose.onNodeWithTag("time-greeting").assertIsNotDisplayed()
        compose.runOnIdle { height=360.dp }
        compose.onNodeWithTag("daily-greeting").assertIsDisplayed()
    }
}
