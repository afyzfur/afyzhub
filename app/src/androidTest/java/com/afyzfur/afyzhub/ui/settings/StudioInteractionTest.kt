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
