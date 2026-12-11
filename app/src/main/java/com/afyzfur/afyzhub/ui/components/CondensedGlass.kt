package com.afyzfur.afyzhub.ui.components

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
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
internal val GlassContactScale = SemanticsPropertyKey<Float>("GlassContactScale")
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
    val followedPosition = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    // First contact starts exactly under the finger, not at the previous contact or origin.
    var newContact by remember { mutableStateOf(false) }
    LaunchedEffect(lightPosition.value, newContact) {
        val target = lightPosition.value
        if (target != Offset.Unspecified) {
            if (newContact) {
                followedPosition.snapTo(target)
                newContact = false
            } else followedPosition.animateTo(target, spring(dampingRatio = 1f, stiffness = 900f))
        }
    }
    val deformation = animateFloatAsState(if (pressed) 1f else 0f,
        spring(dampingRatio = 0.62f, stiffness = 420f), label = "glass-elastic-contact")
    val contactScale = 1f - deformation.value.coerceIn(-0.25f, 1f) * 0.012f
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
    // Fully clear means no offscreen Haze pass either: on supported GPUs its
    // zero-radius edge can still leave a bright sampling seam at the plate boundary.
    val material = if (adjustableMaterial && strength == 1f) Modifier else Modifier.hazeEffect(state, style = style) {
        blurEnabled = supported
        canDrawArea = sourceLimit?.let { limit -> { area -> area.zIndex < limit } }
    }
    return graphicsLayer {
            // Uniform, bounded compression and one gentle release overshoot; no relayout.
            scaleX = contactScale
            scaleY = contactScale
        }.clip(shape)
        .then(material)
        .semantics { this[GlassPressed] = pressed; this[GlassBlurSupported] = supported; this[GlassContactScale] = contactScale }
        .pointerInput(state) {
            // Observe without consuming: editor selection, sliders, scroll and clicks keep ownership.
            awaitPointerEventScope {
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val contact = event.changes.firstOrNull { it.pressed }
                        if (contact != null) {
                            if (!pressed) newContact = true
                            lightPosition.value = Offset(contact.position.x.coerceIn(0f, size.width.toFloat()),
                                contact.position.y.coerceIn(0f, size.height.toFloat()))
                        }
                        pressed = contact != null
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
            // A fine, low-contrast directional edge instead of two bright concentric rims.
            val rim = Brush.linearGradient(listOf(
                Color.White.copy(alpha = if (dark) 0.14f else 0.28f),
                Color.White.copy(alpha = 0.015f),
                if (inputMaterial) Color.White.copy(alpha = if (dark) 0.10f else 0.12f)
                else Color.Black.copy(alpha = if (dark) 0.10f else 0.045f)
            ), start = Offset.Zero, end = Offset(size.width, size.height))
            drawOutline(outline, rim, style = Stroke(0.65.dp.toPx()))
            if (amount > 0f) {
                // Feather the moving highlight into the centre; never leave a second ring at rest.
                val contactRim = Brush.radialGradient(
                    0f to Color.White.copy(alpha = amount * 0.36f),
                    0.4f to Color.White.copy(alpha = amount * 0.14f),
                    1f to Color.Transparent,
                    center = point, radius = radius)
                drawOutline(outline, contactRim, style = Stroke(0.9.dp.toPx()))
            }
        }
}
