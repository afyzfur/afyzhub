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
import kotlin.math.max
import kotlin.math.min

/** Top-bar-only contact state. It owns no material, clip or Haze node. */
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
            val start = restGap * 0.82f
            val full = maxOf(2f, restGap * 0.18f)
            return ((start - gap) / (start - full).coerceAtLeast(1f)).coerceIn(0f, 1f)
        }
}

internal val GlassFusionProgress = SemanticsPropertyKey<Float>("GlassFusionProgress")

/**
 * Draws AfyzHub's neutral contact silhouette over the two fixed plates.
 * It is deliberately not a bridge, tint or second Haze surface: the narrow
 * waist hides the two inner rims while the existing plates provide the glass.
 */
internal fun Modifier.glassFusionConnector(
    state: GlassFusionVisualState,
    materialColor: Color,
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
        val start = restGap * 0.82f
        val full = maxOf(2f, restGap * 0.18f)
        val progress = ((start - gap) / (start - full).coerceAtLeast(1f)).coerceIn(0f, 1f)
        if (progress <= 0f) return@drawWithContent

        val top = maxOf(left.top, right.top)
        val bottom = min(left.bottom, right.bottom)
        if (bottom <= top) return@drawWithContent
        val origin = state.overlayBounds.topLeft
        val overlap = 8.dp.toPx() * progress
        val leftEdge = min(left.right, right.left) - overlap
        val rightEdge = max(left.right, right.left) + overlap
        val bridge = Rect(leftEdge - origin.x, top - origin.y, rightEdge - origin.x, bottom - origin.y)
        val width = bridge.width.coerceAtLeast(1f)
        val centerY = bridge.center.y
        val motionY = (state.leftMotion.y + state.rightMotion.y) * 0.5f
        val bend = (motionY * 0.16f).coerceIn(-bridge.height * 0.16f, bridge.height * 0.16f)
        val bodyHeight = (bridge.height * (0.66f + 0.22f * progress))
            .coerceIn(3.dp.toPx(), bridge.height * 0.90f)
        val endHeight = max(bridge.height * 0.42f, bodyHeight * 0.66f)

        val contact = Path().apply {
            moveTo(bridge.left, centerY - endHeight / 2f)
            cubicTo(
                bridge.left + width * 0.22f, centerY - bodyHeight / 2f + bend,
                bridge.left + width * 0.78f, centerY - bodyHeight / 2f + bend,
                bridge.right, centerY - endHeight / 2f
            )
            lineTo(bridge.right, centerY + endHeight / 2f)
            cubicTo(
                bridge.left + width * 0.78f, centerY + bodyHeight / 2f + bend,
                bridge.left + width * 0.22f, centerY + bodyHeight / 2f + bend,
                bridge.left, centerY + endHeight / 2f
            )
            close()
        }

        // The connector must read as the same dark glass mass, not as a thin
        // accent-colored bridge. Its wide ends disappear under both plates.
        drawPath(contact, materialColor.copy(alpha = 0.26f + 0.10f * progress), style = Fill)

        // A very faint top fold gives the contact volume without making a stripe.
        val fold = Path().apply {
            moveTo(bridge.left + overlap * 0.35f, centerY - endHeight * 0.12f)
            cubicTo(
                bridge.left + width * 0.24f, centerY - bodyHeight * 0.34f + bend,
                bridge.left + width * 0.76f, centerY - bodyHeight * 0.34f + bend,
                bridge.right - overlap * 0.35f, centerY - endHeight * 0.12f
            )
        }
        drawPath(fold, Color.White.copy(alpha = 0.035f * progress), style = Stroke(0.65.dp.toPx()))
    }
