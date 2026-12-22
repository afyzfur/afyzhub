package com.afyzfur.afyzhub.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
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
        val inset = 2.dp.toPx()
        val bridge = Rect(
            left.right - origin.x - inset, top - origin.y,
            right.left - origin.x + inset, bottom - origin.y)
        val width = bridge.width.coerceAtLeast(1f)
        val centerY = bridge.center.y
        val bend = ((state.leftMotion.y + state.rightMotion.y) * 0.18f)
            .coerceIn(-bridge.height * 0.18f, bridge.height * 0.18f)
        val thickness = (bridge.height * (0.18f + 0.55f * progress))
            .coerceIn(2.dp.toPx(), bridge.height * 0.82f)
        val cap = (thickness * 0.34f).coerceAtLeast(1.5f)
        val ribbon = Path().apply {
            moveTo(bridge.left, centerY - cap / 2f)
            cubicTo(
                bridge.left + width * 0.24f, centerY - thickness / 2f + bend,
                bridge.left + width * 0.76f, centerY - thickness / 2f + bend,
                bridge.right, centerY - cap / 2f
            )
            lineTo(bridge.right, centerY + cap / 2f)
            cubicTo(
                bridge.left + width * 0.76f, centerY + thickness / 2f + bend,
                bridge.left + width * 0.24f, centerY + thickness / 2f + bend,
                bridge.left, centerY + cap / 2f
            )
            close()
        }
        drawPath(ribbon, color.copy(alpha = 0.34f * progress), style = Fill)
        val glint = Path().apply {
            moveTo(bridge.left + inset, centerY - cap * 0.18f)
            cubicTo(
                bridge.left + width * 0.28f, centerY - thickness * 0.34f + bend,
                bridge.left + width * 0.72f, centerY - thickness * 0.34f + bend,
                bridge.right - inset, centerY - cap * 0.18f
            )
        }
        drawPath(glint, Color.White.copy(alpha = 0.20f * progress), style = Stroke(0.7.dp.toPx()))
    }
