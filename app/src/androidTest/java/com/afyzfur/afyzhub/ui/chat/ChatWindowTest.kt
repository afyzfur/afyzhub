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
        compose.runOnUiThread { activity.window.insetsController?.hide(android.view.WindowInsets.Type.ime()) }
        compose.waitUntil(7000) { inset==0 }
        val down=plate()
        assertTrue(down.top>up.top)
        assertEquals(up.height,down.height,1f)
        editor.assertTextEquals("保留草稿")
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
