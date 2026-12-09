package com.afyzfur.afyzhub.ui.components

import android.os.Build
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

/** Only the chat's background/list/input are sources. A material never samples itself. */
val LocalGlassState = staticCompositionLocalOf<HazeState?> { null }
val LocalGlassEnabled = staticCompositionLocalOf { false }
internal val GlassPressed = SemanticsPropertyKey<Boolean>("GlassPressed")
internal val GlassBlurSupported = SemanticsPropertyKey<Boolean>("GlassBlurSupported")

@Composable
fun Modifier.glassSource(z: Float): Modifier {
    val state = LocalGlassState.current
    return if (LocalGlassEnabled.current && state != null) hazeSource(state, zIndex = z) else this
}

/** Backdrop blur is rendered BEFORE the children; text, caret and icons are never blurred. */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun Modifier.condensedGlass(shape: Shape, transparency: Float = 0.35f,
    enhanced: Boolean = false, sourceLimit: Float? = null, adjustable: Boolean = false): Modifier {
    val state = LocalGlassState.current
    if (!LocalGlassEnabled.current || state == null) return this
    val plate = MaterialTheme.colorScheme.surfaceContainerHigh
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.45f
    val accent = MaterialTheme.colorScheme.primary
    var pressed by remember { mutableStateOf(false) }
    val lightPosition = remember { mutableStateOf(Offset.Unspecified) }
    val followedPosition = animateOffsetAsState(
        lightPosition.value.takeIf { it != Offset.Unspecified } ?: Offset.Zero,
        spring(dampingRatio = 1f, stiffness = 900f), label = "glass-contact-position")
    val response = animateFloatAsState(if (pressed) 1f else 0f,
        spring(dampingRatio = 0.85f, stiffness = 480f), label = "glass-contact")
    val supported = Build.VERSION.SDK_INT >= 32
    val strength = transparency.coerceIn(0f, 1f)
    // Adjustable input and popovers share a genuinely clear endpoint at rest.
    val inputMaterial = sourceLimit != null
    val adjustableMaterial = inputMaterial || adjustable
    val style = remember(plate, dark, strength, enhanced, adjustableMaterial) { HazeStyle(
        backgroundColor = plate,
        tint = HazeTint(plate.copy(alpha = if (adjustableMaterial) (1f - strength) * (if (enhanced) 0.72f else 0.88f)
            else (if (dark) 0.88f else 0.82f) - 0.55f * strength)),
        blurRadius = if (adjustableMaterial) (24f * (1f - strength)).dp else 24.dp,
        noiseFactor = 0f,
        fallbackTint = HazeTint(plate.copy(alpha = if (adjustableMaterial) 1f - strength else 0.96f - 0.38f * strength))
    ) }
    return clip(shape)
        .hazeEffect(state, style = style) {
            blurEnabled = supported
            // Null retains Haze's ancestor-z rule for popovers. Input explicitly separates
            // wallpaper-only (z0) from enhanced message sampling (z0/z1); never samples z2 self.
            canDrawArea = sourceLimit?.let { limit -> { area -> area.zIndex < limit } }
        }
        .semantics { this[GlassPressed] = pressed; this[GlassBlurSupported] = supported }
        .pointerInput(state) {
            // Observe without consuming: editor selection, sliders, scroll and clicks keep ownership.
            awaitPointerEventScope {
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val contact = event.changes.firstOrNull { it.pressed }
                        pressed = contact != null
                        if (contact != null) lightPosition.value = contact.position
                    }
                } finally { pressed = false }
            }
        }
        .drawWithContent {
            val amount = response.value.coerceIn(0f, 1f)
            val point = if (lightPosition.value != Offset.Unspecified) followedPosition.value
                else Offset(size.width * 0.25f, 0f)
            val radius = size.maxDimension.coerceAtLeast(1f) * 0.85f
            // Haze has already drawn the backdrop. Paint contact light underneath children,
            // using the rim's centre/radius/envelope so no separate inner plate edge appears.
            // Zero at rest: do not compromise the user's fully clear transparency endpoint.
            if (amount > 0f) {
                drawOutline(shape.createOutline(size, layoutDirection, this), Brush.radialGradient(
                    0f to Color.White.copy(alpha = amount * if (dark) 0.10f else 0.18f),
                    0.35f to Color.White.copy(alpha = amount * if (dark) 0.065f else 0.11f),
                    0.70f to accent.copy(alpha = amount * 0.025f),
                    1f to Color.Transparent,
                    center = point, radius = radius
                ))
            }
            drawContent()
            val outline = shape.createOutline(size, layoutDirection, this)
            val stroke = 1.dp.toPx()
            // Directional rim, not a uniform neon border. No autonomous color animation.
            drawOutline(outline, Brush.linearGradient(listOf(
                Color.White.copy(alpha = if (dark) 0.30f else 0.76f),
                Color.White.copy(alpha = 0.06f),
                if (inputMaterial) Color.White.copy(alpha = if (dark) 0.22f else 0.32f)
                else Color.Black.copy(alpha = if (dark) 0.32f else 0.12f)
            ), start = Offset.Zero, end = Offset(size.width, size.height)), style = Stroke(stroke))
            drawOutline(outline, Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.22f + amount * 0.46f),
                    accent.copy(alpha = 0.08f * amount), Color.Transparent),
                center = point, radius = radius
            ), style = Stroke((1.2f + amount * 0.6f).dp.toPx()))
        }
}
