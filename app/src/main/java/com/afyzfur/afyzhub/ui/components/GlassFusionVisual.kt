package com.afyzfur.afyzhub.ui.components

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.min

/** Top-bar contact state. It owns no Shape or material node. */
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
 * Renders a real, backdrop-sampled contact lens in one continuous waist shape.
 * Haze is attached to a fixed full-size sibling; only the outer draw clip follows
 * contact geometry. The overlay therefore matches the two plates' material rather
 * than painting a third colored bubble over them.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
internal fun Modifier.glassFusionConnector(
    state: GlassFusionVisualState,
    transparency: Float,
    sourceLimit: Float,
    enabled: Boolean
): Modifier {
    val haze = LocalGlassState.current
    if (!LocalGlassEnabled.current || haze == null) return this
    val plate = MaterialTheme.colorScheme.surfaceContainerHigh
    val strength = transparency.coerceIn(0f, 1f)
    val supported = Build.VERSION.SDK_INT >= 32
    val style = remember(plate, strength) {
        HazeStyle(
            backgroundColor = plate,
            tint = HazeTint(plate.copy(alpha = (1f - strength) * 0.88f)),
            blurRadius = (10f * (1f - strength)).dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(plate.copy(alpha = 1f - strength))
        )
    }
    val sourceFilter = remember(sourceLimit) {
        { area: dev.chrisbanes.haze.HazeArea -> area.zIndex < sourceLimit }
    }
    val density = LocalDensity.current
    return onGloballyPositioned { state.overlayBounds = it.boundsInRoot() }
        .semantics { this[GlassFusionProgress] = state.progress }
        .drawWithContent {
            if (!enabled) {
                drawContent()
                return@drawWithContent
            }
            val left = state.leftBounds.translate(state.leftMotion)
            val right = state.rightBounds.translate(state.rightMotion)
            val gap = right.left - left.right
            val restGap = state.restGap
            val start = restGap * 0.82f
            val full = maxOf(2f, restGap * 0.18f)
            val progress = ((start - gap) / (start - full).coerceAtLeast(1f)).coerceIn(0f, 1f)
            if (progress <= 0f) return@drawWithContent
            val boundsOrigin = state.overlayBounds.topLeft
            val leftLocal = left.translate(Offset(-boundsOrigin.x, -boundsOrigin.y))
            val rightLocal = right.translate(Offset(-boundsOrigin.x, -boundsOrigin.y))
            val centerY = (leftLocal.center.y + rightLocal.center.y) * 0.5f
            val leftInset = min(leftLocal.width * 0.34f, with(density) { 28.dp.toPx() }) * progress
            val rightInset = min(rightLocal.width * 0.18f, with(density) { 34.dp.toPx() }) * progress
            val leftAnchor = leftLocal.right - leftInset
            val rightAnchor = rightLocal.left + rightInset
            val span = (rightAnchor - leftAnchor).coerceAtLeast(1f)
            val circleRadius = leftLocal.height * 0.5f
            val topAtLeft = centerY - circleRadius * (0.72f + 0.12f * progress)
            val bottomAtLeft = centerY + circleRadius * (0.72f + 0.12f * progress)
            val topAtRight = centerY - rightLocal.height * 0.28f
            val bottomAtRight = centerY + rightLocal.height * 0.28f
            val waist = min(leftLocal.height * (0.10f + 0.12f * progress), leftLocal.height * 0.24f)
            val pull = ((state.leftMotion.y + state.rightMotion.y) * 0.12f)
                .coerceIn(-leftLocal.height * 0.12f, leftLocal.height * 0.12f)
            val contact = Path().apply {
                moveTo(leftAnchor, topAtLeft)
                cubicTo(
                    leftAnchor + span * 0.28f, centerY - waist + pull,
                    rightAnchor - span * 0.28f, centerY - waist + pull,
                    rightAnchor, topAtRight
                )
                lineTo(rightAnchor, bottomAtRight)
                cubicTo(
                    rightAnchor - span * 0.28f, centerY + waist + pull,
                    leftAnchor + span * 0.28f, centerY + waist + pull,
                    leftAnchor, bottomAtLeft
                )
                close()
            }
            // Only the Haze result is clipped. No accent tint, extra rim or flat
            // fill is drawn, so the bridge reads as the same backdrop glass mass.
            // Keep the ContentDrawScope receiver explicitly; clipPath introduces
            // its own DrawScope receiver while the Haze node remains the child.
            val contentScope = this
            clipPath(contact) { contentScope.drawContent() }
        }
        .hazeEffect(haze, style = style) {
            blurEnabled = supported
            canDrawArea = sourceFilter
        }
}
