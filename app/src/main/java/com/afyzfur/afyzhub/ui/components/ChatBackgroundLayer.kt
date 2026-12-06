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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import com.afyzfur.afyzhub.data.settings.ChatAppearance
import com.afyzfur.afyzhub.data.settings.ChatBackgroundEffect
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun ChatBackgroundLayer(appearance: ChatAppearance, modifier: Modifier = Modifier) {
    if (!appearance.hasBackgroundImage && appearance.backgroundEffect != ChatBackgroundEffect.GLOW) return
    val effect = appearance.backgroundEffect
    Box(modifier.clipToBounds().testTag("chat-background-layer")) {
        if (appearance.hasBackgroundImage) LocalImage(
            path = appearance.backgroundPath.orEmpty(), version = appearance.imageVersion,
            contentDescription = null, contentScale = ContentScale.Crop,
            blur = if (effect.usesBlur) appearance.backgroundBlur else 0f,
            modifier = Modifier.fillMaxSize()
        )
        if (effect == ChatBackgroundEffect.GLOW) {
            val phase by rememberInfiniteTransition(label = "ambient-glow").animateFloat(
                initialValue = 0f, targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(20_000, easing = LinearEasing), RepeatMode.Restart),
                label = "ambient-glow-phase"
            )
            GlowVeil(phase)
        }
        if (effect.usesDim) Box(Modifier.fillMaxSize().background(
            MaterialTheme.colorScheme.surface.copy(alpha = appearance.backgroundDim)
        ))
    }
}

@Composable
private fun GlowVeil(phase: Float) {
    val drift = sin(phase * 2f * PI).toFloat()
    val cyan = Color(0xFF72E5FF).copy(alpha = 0.15f + 0.07f * drift.coerceAtLeast(0f))
    val pink = Color(0xFFFF76D2).copy(alpha = 0.14f + 0.07f * (-drift).coerceAtLeast(0f))
    val amber = Color(0xFFFFC66D).copy(alpha = 0.10f + 0.03f * drift.coerceAtLeast(0f))
    Box(Modifier.fillMaxSize().testTag("glow-veil").background(
        Brush.linearGradient(
            colors = listOf(Color.Transparent, cyan, Color.Transparent, pink, amber, Color.Transparent),
            start = androidx.compose.ui.geometry.Offset(-800f * (0.25f + phase * 0.65f), -300f * drift),
            end = androidx.compose.ui.geometry.Offset(1800f * (1.05f - phase * 0.45f), 1800f + 300f * drift)
        )
    ))
}