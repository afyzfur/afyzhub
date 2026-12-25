package com.afyzfur.afyzhub.ui.components

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import dev.chrisbanes.haze.*
import kotlin.math.*

internal val TopGlassJoined = SemanticsPropertyKey<Boolean>("TopGlassJoined")
internal val TopGlassMaterial = SemanticsPropertyKey<Boolean>("TopGlassMaterial")

@Stable
internal class TopGlassState {
    var left by mutableStateOf(Rect.Zero)
    var right by mutableStateOf(Rect.Zero)
    var origin by mutableStateOf(Offset.Zero)
    var leftMotion by mutableStateOf<() -> Pair<Offset, Float>>({ Offset.Zero to 1f })
    var rightMotion by mutableStateOf<() -> Pair<Offset, Float>>({ Offset.Zero to 1f })

    fun visual(rect: Rect, motion: Pair<Offset, Float>, density: Float): Rect {
        val travel = motion.first
        val stretch = glassGeometry(travel, rect.size, density, false).stretch
        val squeeze = (1f - motion.second) * min(1f, 72f * density / rect.size.maxDimension.coerceAtLeast(1f))
        val w = rect.width * (1f - squeeze + stretch.x)
        val h = rect.height * (1f - squeeze + stretch.y)
        val c = rect.center + travel * 1.14f - origin
        return Rect(c.x - w / 2, c.y - h / 2, c.x + w / 2, c.y + h / 2)
    }

    fun contact(a: Rect, b: Rect, density: Float): Float {
        if (left.width <= 0f || right.width <= 0f) return 0f
        val restGap = (right.left - left.right).coerceAtLeast(0f)
        val start = restGap * 0.82f
        val full = max(density * 0.5f, restGap * 0.15f)
        val proximity = ((start - (b.left - a.right)) / (start - full).coerceAtLeast(1f)).coerceIn(0f, 1f)
        val alignment = (1f - abs(a.center.y - b.center.y) / (min(a.height, b.height) * 0.45f).coerceAtLeast(1f)).coerceIn(0f, 1f)
        return proximity * alignment
    }
}

/**
 * One padded fixed rectangular sampler, one isolated render node, one final outline.
 * Neither peer draws a material. The original peer frames retain their gestures
 * and foregrounds. Motion is read in drawing, not when creating the Haze node.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
internal fun Modifier.topGlassSurface(state: TopGlassState, transparency: Float, sourceLimit: Float): Modifier {
    val haze = LocalGlassState.current ?: return this
    val plate = MaterialTheme.colorScheme.surfaceContainerHigh
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.45f
    val strength = transparency.coerceIn(0f, 1f)
    val style = remember(plate, strength) { HazeStyle(
        backgroundColor = plate,
        tint = HazeTint(plate.copy(alpha = (1f - strength) * 0.88f)),
        blurRadius = (10f * (1f - strength)).dp, noiseFactor = 0f,
        fallbackTint = HazeTint(plate.copy(alpha = 1f - strength))
    ) }
    val filter = remember(sourceLimit) { { area: HazeArea -> area.zIndex < sourceLimit } }
    val density = LocalDensity.current.density
    val supported = Build.VERSION.SDK_INT >= 32
    return layout { measurable, constraints ->
            // Drawing overscan only; do not change the bar layout or hit targets.
            val inset = 16.dp.roundToPx()
            val child = measurable.measure(Constraints.fixed(
                constraints.maxWidth + inset * 2, constraints.maxHeight + inset * 2))
            layout(constraints.maxWidth, constraints.maxHeight) { child.place(-inset, -inset) }
        }
        // Overscan starts outside the parent. Clipped bounds lose the negative
        // origin and displace both outlines away from their foreground content.
        // Use the actual placement without changing the stable padded sampler.
        .onGloballyPositioned { state.origin = it.positionInRoot() }
        .semantics {
            this[TopGlassMaterial] = true
            val a = state.visual(state.left, state.leftMotion(), density)
            val b = state.visual(state.right, state.rightMotion(), density)
            this[TopGlassJoined] = state.contact(a, b, density) > 0f
        }
        .drawWithCache {
            // Reuse paths and the cache block; motion only changes draw commands.
            val outline = Path()
            val peer = Path()
            val neck = Path()
            val combined = Path()
            val rim = Brush.verticalGradient(listOf(
                Color.White.copy(alpha = if (dark) 0.15f else 0.24f),
                Color.White.copy(alpha = 0.025f),
                Color.Black.copy(alpha = if (dark) 0.18f else 0.09f)))
            val stroke = Stroke(0.7.dp.toPx())
            onDrawWithContent {
                val a = state.visual(state.left, state.leftMotion(), density)
                val b = state.visual(state.right, state.rightMotion(), density)
                if (a.width <= 0f || b.width <= 0f) return@onDrawWithContent
                outline.rewind(); peer.rewind(); neck.rewind(); combined.rewind()
                outline.addRoundRect(RoundRect(a, CornerRadius(a.height / 2)))
                peer.addRoundRect(RoundRect(b, CornerRadius(b.height / 2)))
                combined.op(outline, peer, PathOperation.Union)
                val progress = state.contact(a, b, density)
                if (progress > 0f) {
                    // Tangent points on the existing rounded caps. The handles
                    // point inward: top and bottom are CONCAVE, never a third oval.
                    val blend = progress * progress * (3f - 2f * progress)
                    val angle = 54f * sqrt(blend) * (PI.toFloat() / 180f)
                    val ra = a.height / 2f; val rb = b.height / 2f
                    val ax = a.center.x + ra * cos(angle)
                    val bx = b.left + rb - rb * cos(angle)
                    val ay = a.center.y; val by = b.center.y
                    val handle = min((bx - ax).coerceAtLeast(0f) * 0.62f, min(ra, rb) * 0.72f)
                    val hx = sin(angle) * handle; val hy = cos(angle) * handle
                    neck.moveTo(ax, ay - ra * sin(angle))
                    neck.cubicTo(ax + hx, ay - ra * sin(angle) + hy, bx - hx, by - rb * sin(angle) + hy, bx, by - rb * sin(angle))
                    neck.lineTo(bx, by + rb * sin(angle))
                    neck.cubicTo(bx - hx, by + rb * sin(angle) - hy, ax + hx, ay + ra * sin(angle) - hy, ax, ay + ra * sin(angle))
                    neck.close()
                    outline.op(combined, neck, PathOperation.Union)
                } else { outline.rewind(); outline.addPath(combined) }
                // Clip only the already-sampled material. Do not record a second
                // layer here: that extra offscreen pass caused slow drag shimmer.
                val content = this
                clipPath(outline) { content.drawContent() }
                drawPath(outline, rim, style = stroke)
            }
        }
        // A stable isolated render node prevents the dynamic clip from entering
        // Haze recording. The sampler itself always sees an unclipped rectangle.
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .hazeEffect(haze, style = style) { blurEnabled = supported; canDrawArea = filter }
}
