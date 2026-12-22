package com.afyzfur.afyzhub.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.min

/** State for the top-bar-only fusion experiment. It contains no material node. */
@Stable
internal class GlassFusionVisualState {
    var leftBounds by mutableStateOf(Rect.Zero)
    var rightBounds by mutableStateOf(Rect.Zero)
    var leftMotion by mutableStateOf(Offset.Zero)
    var rightMotion by mutableStateOf(Offset.Zero)
    var overlayBounds by mutableStateOf(Rect.Zero)

    val restGap: Float
        get() = (rightBounds.left - leftBounds.right).coerceAtLeast(0f)

    val progress: Float
        get() {
            val gap = rightBounds.left - leftBounds.right - leftMotion.x + rightMotion.x
            val start = restGap * 0.85f
            val full = maxOf(2f, restGap * 0.30f)
            return ((start - gap) / (start - full).coerceAtLeast(1f)).coerceIn(0f, 1f)
        }
}

internal val GlassFusionProgress = SemanticsPropertyKey<Float>("GlassFusionProgress")

/**
 * Draws only a low-contrast connector in the existing gap. It does not sample,
 * blur, clip or create a second material. Both bubbles keep their own fixed Haze
 * node and this layer is placed behind them.
 */
internal fun Modifier.glassFusionConnector(
    state: GlassFusionVisualState,
    color: Color,
    enabled: Boolean
): Modifier = onGloballyPositioned { state.overlayBounds = it.boundsInRoot() }
    .semantics { this[GlassFusionProgress] = state.progress }
    .drawWithContent {
        drawContent()
        if (!enabled) return@drawWithContent
        val left = state.leftBounds.translate(state.leftMotion)
        val right = state.rightBounds.translate(state.rightMotion)
        val restGap = state.restGap
        val gap = right.left - left.right
        val start = restGap * 0.85f
        val full = maxOf(2f, restGap * 0.30f)
        val progress = ((start - gap) / (start - full).coerceAtLeast(1f)).coerceIn(0f, 1f)
        if (progress <= 0f || gap <= 0f) return@drawWithContent
        val top = maxOf(left.top, right.top)
        val bottom = min(left.bottom, right.bottom)
        if (bottom <= top) return@drawWithContent
        val origin = state.overlayBounds.topLeft
        val bridge = Rect(left.right - origin.x, top - origin.y, right.left - origin.x, bottom - origin.y)
        val radius = min(bridge.height / 2f, 10.dp.toPx())
        drawRoundRect(color.copy(alpha = 0.20f * progress), bridge.topLeft, bridge.size,
            CornerRadius(radius), style = androidx.compose.ui.graphics.drawscope.Fill)
        drawRoundRect(color.copy(alpha = 0.07f * progress), bridge.topLeft, bridge.size,
            CornerRadius(radius), style = Stroke(0.5.dp.toPx()))
    }
