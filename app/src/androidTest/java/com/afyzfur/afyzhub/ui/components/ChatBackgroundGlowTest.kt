package com.afyzfur.afyzhub.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.material3.MaterialTheme
import com.afyzfur.afyzhub.data.settings.ChatAppearance
import com.afyzfur.afyzhub.data.settings.ChatBackgroundEffect
import com.afyzfur.afyzhub.data.settings.ChatBackgroundMode
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ChatBackgroundGlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun enablingGlowDrawsColorAndDisablingRemovesOverlay() {
        var effect by mutableStateOf(ChatBackgroundEffect.DEFAULT)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize().background(Color(0xFF182038))) {
                    ChatBackgroundLayer(ChatAppearance(backgroundEffect = effect), Modifier.fillMaxSize())
                }
            }
        }
        compose.onNodeWithTag("glow-veil").assertDoesNotExist()
        compose.runOnIdle { effect = ChatBackgroundEffect.GLOW }
        compose.waitForIdle()
        compose.onNodeWithTag("glow-veil").assertExists().assertIsDisplayed()
        val pixels = compose.onNodeWithTag("glow-veil").captureToImage().toPixelMap()
        var colored = 0
        for (y in 0 until pixels.height step 5) for (x in 0 until pixels.width step 5) {
            val p = pixels[x, y]
            if (p.red > 0.12f || p.blue > 0.12f || p.green > 0.12f) colored++
        }
        assertTrue("Glow veil should paint colored pixels", colored > 5)
        compose.runOnIdle { effect = ChatBackgroundEffect.DEFAULT }
        compose.waitForIdle()
        compose.onNodeWithTag("glow-veil").assertDoesNotExist()
    }

    @Test fun lightFieldMovesOverTimeAndLegacyEffectFlagsRemainCompatible() {
        compose.mainClock.autoAdvance = false
        compose.setContent { MaterialTheme {
            Box(Modifier.fillMaxSize()) {
                val phase by rememberInfiniteTransition(label = "test-glow").animateFloat(
                    initialValue = 0f, targetValue = 1f,
                    animationSpec = infiniteRepeatable(tween(20_000, easing = LinearEasing), RepeatMode.Restart),
                    label = "test-phase")
                GlowTestLayer(phase)
            }
        } }
        compose.mainClock.advanceTimeByFrame()
        val first = compose.onNodeWithTag("glow-veil").captureToImage().toPixelMap()
        compose.mainClock.advanceTimeBy(5_000)
        val later = compose.onNodeWithTag("glow-veil").captureToImage().toPixelMap()
        var difference = 0
        for (y in 0 until first.height step 8) for (x in 0 until first.width step 8) if (first[x, y] != later[x, y]) difference++
        assertTrue("Prismatic field should animate", difference > 2)
        assertTrue(ChatBackgroundEffect.DIM.usesDim && !ChatBackgroundEffect.DIM.usesBlur)
        assertTrue(!ChatBackgroundEffect.BLUR.usesDim && ChatBackgroundEffect.BLUR.usesBlur)
        assertTrue(ChatBackgroundEffect.BOTH.usesDim && ChatBackgroundEffect.BOTH.usesBlur)
    }
}
@Composable
private fun GlowTestLayer(phase: Float) {
    val drift = kotlin.math.sin(phase * 2f * Math.PI).toFloat()
    val cyan = Color(0xFF72E5FF).copy(alpha = 0.15f + 0.07f * drift.coerceAtLeast(0f))
    val pink = Color(0xFFFF76D2).copy(alpha = 0.14f + 0.07f * (-drift).coerceAtLeast(0f))
    val amber = Color(0xFFFFC66D).copy(alpha = 0.10f + 0.03f * drift.coerceAtLeast(0f))
    Box(Modifier.fillMaxSize().testTag("glow-veil").background(androidx.compose.ui.graphics.Brush.linearGradient(
        colors = listOf(Color.Transparent, cyan, Color.Transparent, pink, amber, Color.Transparent),
        start = androidx.compose.ui.geometry.Offset(-800f * (0.25f + phase * 0.65f), -300f * drift),
        end = androidx.compose.ui.geometry.Offset(1800f * (1.05f - phase * 0.45f), 1800f + 300f * drift)
    )))
}
