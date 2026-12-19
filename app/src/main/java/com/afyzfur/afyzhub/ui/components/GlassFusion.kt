package com.afyzfur.afyzhub.ui.components

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.ExperimentalHazeApi

/** Exposed for regression checks: 0 means fully separate peers, 1 means bridged. */
internal val GlassFusionFraction = SemanticsPropertyKey<Float>("GlassFusionFraction")

/**
 * Layout coordinates and mirrored drag displacement only. Nothing here feeds a
 * Shape, clip or Haze cache, so per-frame motion updates stay in the draw phase
 * and cannot invalidate either peer's material.
 */
@Stable
internal class GlassFusionState {
    var leftBounds by mutableStateOf(Rect.Zero)
    var rightBounds by mutableStateOf(Rect.Zero)
    var leftMotion by mutableStateOf(Offset.Zero)
    var rightMotion by mutableStateOf(Offset.Zero)
}

/**
 * Bridge fusion between two sibling plates. Every surface keeps its own constant
 * Haze bounds; the bridge itself is a fixed-size material layer that only ever
 * changes translation, scale and alpha in the draw phase. No union path, no
 * dynamic clip, no shared-material switching, so the real-device repaint path is
 * the same as any resting plate.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
internal fun BoxScope.GlassFusionOverlay(
    state: GlassFusionState,
    shape: Shape,
    transparency: Float,
    sourceLimit: Float?
) {
    if (!LocalGlassEnabled.current) return
    val hazeState = LocalGlassState.current ?: return
    val density = LocalDensity.current
    val plate = MaterialTheme.colorScheme.surfaceContainerHigh
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.45f
    val supported = Build.VERSION.SDK_INT >= 32
    val strength = transparency.coerceIn(0f, 1f)
    // Peers stay bare until the visual gap closes past this slack.
    val engage = with(density) { 2.dp.toPx() }
    val overlay = remember { mutableStateOf(Rect.Zero) }
    val restGap = remember { derivedStateOf {
        (state.rightBounds.left - state.leftBounds.right).coerceAtLeast(0f) } }
    val span = remember { derivedStateOf { state.leftBounds.height.coerceAtLeast(0f) } }
    // Rubber-banded drags close roughly three quarters of the gap at full stretch,
    // so fusion reaches its full state before the geometry literally touches.
    val fraction = remember(engage) { derivedStateOf {
        val gap = state.rightBounds.left - state.leftBounds.right - state.leftMotion.x + state.rightMotion.x
        val start = restGap.value * 0.85f
        val full = maxOf(engage, restGap.value * 0.30f)
        ((start - gap) / (start - full).coerceAtLeast(1f)).coerceIn(0f, 1f)
    } }
    val level = animateFloatAsState(fraction.value, spring(dampingRatio = 0.82f, stiffness = 540f),
        label = "glass-fusion-bridge")
    val sourceFilter = remember(sourceLimit) {
        sourceLimit?.let { limit -> { area: dev.chrisbanes.haze.HazeArea -> area.zIndex < limit } }
    }
    val style = glassPlateStyle(plate, dark, strength, false, true, 10f, null)
    val material = glassPlateMaterial(hazeState, style, supported, sourceFilter)
    Box(Modifier.matchParentSize()
        .onGloballyPositioned { overlay.value = it.boundsInRoot() }
        .semantics { this[GlassFusionFraction] = level.value }) {
        val width = with(density) { restGap.value.toDp() }
        val height = with(density) { span.value.toDp() }
        if (restGap.value > 0f && span.value > 0f) Box(
            Modifier.graphicsLayer {
                val origin = overlay.value
                val left = state.leftBounds
                // Fixed layout size: only layer properties change while dragging.
                transformOrigin = TransformOrigin(0f, 0.5f)
                translationX = left.right + state.leftMotion.x - origin.left
                translationY = left.top + state.leftMotion.y - origin.top
                val gap = state.rightBounds.left - state.rightMotion.x - left.right - state.leftMotion.x
                scaleX = (gap / restGap.value).coerceIn(0f, 1f)
                alpha = level.value
            }.size(width, height).clip(shape).then(material))
    }
}
