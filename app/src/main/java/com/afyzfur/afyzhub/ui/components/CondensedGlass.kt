package com.afyzfur.afyzhub.ui.components

import android.os.Build
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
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
import androidx.compose.ui.unit.Dp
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
/** Child controls pause the floating plate while keeping their own gestures. */
internal val LocalGlassChildContact = staticCompositionLocalOf<(Boolean) -> Unit> { {} }
internal val GlassPressed = SemanticsPropertyKey<Boolean>("GlassPressed")
internal val GlassDragOffset = SemanticsPropertyKey<Offset>("GlassDragOffset")
internal val GlassLightPosition = SemanticsPropertyKey<Offset>("GlassLightPosition")
internal val GlassContactScale = SemanticsPropertyKey<Float>("GlassContactScale")
internal val GlassBlurSupported = SemanticsPropertyKey<Boolean>("GlassBlurSupported")

@Composable
fun Modifier.glassSource(z: Float): Modifier {
    val state = LocalGlassState.current
    val enabled = LocalGlassEnabled.current
    val source = remember(state, enabled, z) {
        if (enabled && state != null) Modifier.hazeSource(state, zIndex = z) else Modifier
    }
    return then(source)
}

/** Backdrop blur is rendered BEFORE the children; text, caret and icons are never blurred. */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun Modifier.condensedGlass(shape: Shape, transparency: Float = 0.35f,
    enhanced: Boolean = false, sourceLimit: Float? = null, adjustable: Boolean = false,
    tintColor: Color? = null, dragLimit: Dp = 20.dp, interactionEnabled: Boolean = true,
    dragSuppressed: Boolean = false, activateOnDrag: Boolean = false, controlSurface: Boolean = false, quietControl: Boolean = false, selectedControl: Boolean = false, paintControl: Boolean = true, horizontalDrag: Boolean = true, dragResistance: Float = 0.22f, onContactChange: (Boolean) -> Unit = {}, onDrag: () -> Unit = {}): Modifier {
    val state = LocalGlassState.current
    if (!LocalGlassEnabled.current || state == null) return this
    val plate = tintColor ?: MaterialTheme.colorScheme.surfaceContainerHigh
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.45f
    val accent = MaterialTheme.colorScheme.primary
    val neutralControl = MaterialTheme.colorScheme.onSurface
    val pressedState = remember { mutableStateOf(false) }
    val pressed by pressedState
    val lightPosition = remember { mutableStateOf(Offset.Unspecified) }
    var dragStarted by remember { mutableStateOf(false) }
    var dragTarget by remember { mutableStateOf(Offset.Zero) }
    val limit = with(LocalDensity.current) { dragLimit.toPx().coerceAtLeast(1f) }
    val contactCallback by rememberUpdatedState(onContactChange)
    val dragCallback by rememberUpdatedState(onDrag)
    val dragThreshold = with(LocalDensity.current) { 6.dp.toPx() }
    // A non-drag tap is observed for child coordination, not read by composition.
    // Do not rebuild Haze/source layers just because down/up toggles raw contact.
    val moving by remember(pressedState, dragSuppressed, activateOnDrag) {
        derivedStateOf { pressedState.value && !dragSuppressed && (!activateOnDrag || dragStarted) }
    }
    val displacement = animateOffsetAsState(if (dragSuppressed) Offset.Zero else dragTarget,
        spring(dampingRatio = if (moving) 1f else 0.68f,
            stiffness = if (moving) 1400f else 360f), label = "glass-drag-return")
    val deformation = animateFloatAsState(if (moving) 1f else 0f,
        spring(dampingRatio = 0.62f, stiffness = 420f), label = "glass-elastic-contact")
    val contactScale = 1f - deformation.value.coerceIn(-0.25f, 1f) * 0.012f
    val response = animateFloatAsState(if (moving) 1f else 0f,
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
        fallbackTint = HazeTint(plate.copy(alpha = if (tintColor != null) 1f
            else if (adjustableMaterial) 1f - strength else 0.96f - 0.38f * strength))
    ) }
    // Fully clear means no offscreen Haze pass either: on supported GPUs its
    // zero-radius edge can still leave a bright sampling seam at the plate boundary.
    // Pointer/focus/IME recompositions must not replace the backdrop filter lambda.
    // Haze observes its filter identity; replacing it reselects sources during a tap.
    val material = remember(state, style, supported, sourceLimit, controlSurface, adjustableMaterial, strength) {
        if (controlSurface || (adjustableMaterial && strength == 1f)) Modifier
        else Modifier.hazeEffect(state, style = style) {
            blurEnabled = supported
            canDrawArea = sourceLimit?.let { limit -> { area -> area.zIndex < limit } }
        }
    }
    // Observe in the stationary layout space, BEFORE the moving visual layer.
    // Otherwise translating the surface changes the next event's local position and
    // creates feedback/jitter. Never consume: text selection and child scroll keep working.
    return pointerInput(state, limit, interactionEnabled, dragResistance, horizontalDrag, activateOnDrag) {
        var active: PointerId? = null
        var origin = Offset.Zero
        awaitPointerEventScope {
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (active == null) {
                        val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                        if (down != null) { active = down.id; origin = down.position; dragStarted = false }
                    }
                    val contact = event.changes.firstOrNull { it.id == active && it.pressed }
                    val activeContact = contact != null && interactionEnabled
                    if (pressed != activeContact) contactCallback(activeContact)
                    pressedState.value = activeContact
                    if (contact != null && interactionEnabled) {
                        val delta = contact.position - origin
                        if (delta.getDistance() > dragThreshold) { dragStarted = true; dragCallback() }
                        fun rubber(value: Float) = limit * value / (abs(value) + limit / dragResistance.coerceIn(0.05f, 1f))
                        dragTarget = if (!activateOnDrag || dragStarted)
                            Offset(if (horizontalDrag) rubber(delta.x) else 0f, rubber(delta.y)) else Offset.Zero
                        // No per-move cancellable animation. Every delivered move is visible
                        // on the very next frame, including long uninterrupted swipes.
                        lightPosition.value = contact.position
                    } else {
                        dragTarget = Offset.Zero
                        if (event.changes.none { it.pressed }) active = null
                    }
                }
            } finally { pressedState.value = false; dragTarget = Offset.Zero; contactCallback(false) }
        }
    }.semantics {
        this[GlassPressed] = pressed
        this[GlassBlurSupported] = supported
        this[GlassContactScale] = contactScale
        this[GlassDragOffset] = displacement.value
        this[GlassLightPosition] = lightPosition.value
    }.graphicsLayer {
        translationX = displacement.value.x
        translationY = displacement.value.y
        scaleX = contactScale
        scaleY = contactScale
    }.clip(shape).then(material)
        .drawWithContent {
            val amount = response.value.coerceIn(0f, 1f) * if (controlSurface) 0.55f else 1f
            val point = if (lightPosition.value != Offset.Unspecified)
                (lightPosition.value - displacement.value).let {
                    Offset(it.x.coerceIn(0f, size.width), it.y.coerceIn(0f, size.height))
                }
                else Offset(size.width * 0.25f, 0f)
            val radius = (if (controlSurface) size.minDimension * 0.75f else size.maxDimension * 0.85f).coerceAtLeast(1f)
            // Haze has already drawn the backdrop. Paint contact light underneath children,
            // using the rim's centre/radius/envelope so no separate inner plate edge appears.
            // Zero at rest: do not compromise the user's fully clear transparency endpoint.
            if (controlSurface && paintControl) {
                // Children are a tonal skin ON the parent glass, never a second wallpaper
                // blur. Re-sampling raw wallpaper per button created the dirty bubble look.
                val opacity = if (quietControl) {
                    if (selectedControl) (if (dark) 0.16f else 0.11f) else 0f
                } else 1f
                val tone = if (quietControl) neutralControl else plate
                drawOutline(shape.createOutline(size, layoutDirection, this), tone.copy(alpha = opacity))
                if (!quietControl) drawOutline(shape.createOutline(size, layoutDirection, this),
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) 0.055f else 0.12f), Color.Transparent)))
            }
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
            if (!controlSurface) drawOutline(outline, rim, style = Stroke(0.65.dp.toPx()))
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

/** One visible small-control material shared by toolbar, popup options and switches. */
@Composable
internal fun Modifier.glassControl(shape: Shape, tint: Color, enabled: Boolean = true,
    onContactChange: (Boolean) -> Unit = {}, onDrag: () -> Unit = {}, dragLimit: Dp = 10.dp, horizontalDrag: Boolean = true,
    quiet: Boolean = false, selected: Boolean = false, paintSurface: Boolean = true, activateOnDrag: Boolean = false): Modifier {
    val parentContact = LocalGlassChildContact.current
    return condensedGlass(shape, transparency = 0.52f, sourceLimit = 1f, adjustable = true,
        tintColor = tint, dragLimit = dragLimit, interactionEnabled = enabled, activateOnDrag = activateOnDrag,
        controlSurface = true, quietControl = quiet, selectedControl = selected, paintControl = paintSurface, horizontalDrag = horizontalDrag, dragResistance = 0.52f,
        onContactChange = { parentContact(it); onContactChange(it) }, onDrag = onDrag)
}
