package com.afyzfur.afyzhub.ui.components

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.currentCoroutineContext
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
internal val GlassContourBow = SemanticsPropertyKey<Offset>("GlassContourBow")
internal val GlassBlurSupported = SemanticsPropertyKey<Boolean>("GlassBlurSupported")

@Composable
fun Modifier.glassSource(z: Float): Modifier {
    val state = LocalGlassState.current
    return if (LocalGlassEnabled.current && state != null) hazeSource(state, zIndex = z) else this
}

/** Keep the hardware effect in a sibling, not around the editor or dialog contents.
 * matchParentSize never measures the content, changes the hit target or owns focus. */
@Composable
internal fun GlassPlate(
    shape: Shape, transparency: Float, modifier: Modifier = Modifier,
    enhanced: Boolean = false, sourceLimit: Float? = null, dragLimit: Dp = 8.dp,
    interactionEnabled: Boolean = true, dragSuppressed: Boolean = false,
    onContactChange: (Boolean) -> Unit = {}, onDrag: () -> Unit = {},
    compactTop: Boolean = false, action: Modifier = Modifier, content: @Composable BoxScope.() -> Unit
) {
    val group = if (LocalGlassEnabled.current) LocalGlassFusion.current else null
    val member = remember(group) { group?.let { GlassFusionMember() } }
    DisposableEffect(group, member) {
        if (group != null && member != null) group.members.add(member)
        onDispose { if (group != null && member != null) group.members.remove(member) }
    }
    val layers = glassLayers(shape, transparency, enhanced, sourceLimit, adjustable = true,
        fusionMember = member, dragLimit = dragLimit, interactionEnabled = interactionEnabled, dragSuppressed = dragSuppressed,
        activateOnDrag = true, split = true, compactTop = compactTop, onContactChange = onContactChange, onDrag = onDrag)
    val plateContent: @Composable BoxScope.() -> Unit = {
        if (layers.skin != Modifier) Box(Modifier.matchParentSize().then(layers.skin))
        content()
    }
    if (member != null) {
        // The stationary wrapper is outside every moving layer, keeping group geometry
        // independent of hit coordinates and avoiding translation feedback loops.
        Box(modifier.then(layers.accessibility).then(action).onGloballyPositioned {
            member.coordinates = it
            member.layoutBounds = androidx.compose.ui.geometry.Rect(it.positionInRoot(),
                Size(it.size.width.toFloat(), it.size.height.toFloat()))
        }, propagateMinConstraints = true) {
            Box(layers.frame, content = plateContent)
        }
    } else Box(modifier.then(layers.frame).then(action), content = plateContent)
}

private class GlassLayers(val frame: Modifier, val skin: Modifier, val accessibility: Modifier = Modifier)

/** Inline version for simple surfaces; never put a lens around foreground content. */
@Composable
fun Modifier.condensedGlass(shape: Shape, transparency: Float = 0.35f,
    enhanced: Boolean = false, sourceLimit: Float? = null, adjustable: Boolean = false,
    tintColor: Color? = null, dragLimit: Dp = 20.dp, interactionEnabled: Boolean = true,
    dragSuppressed: Boolean = false, activateOnDrag: Boolean = false, controlSurface: Boolean = false,
    quietControl: Boolean = false, selectedControl: Boolean = false, paintControl: Boolean = true,
    horizontalDrag: Boolean = true, dragResistance: Float = 0.22f,
    onContactChange: (Boolean) -> Unit = {}, onDrag: () -> Unit = {}): Modifier {
    val layers = glassLayers(shape, transparency, enhanced, sourceLimit, adjustable, tintColor,
        dragLimit, interactionEnabled, dragSuppressed, activateOnDrag, controlSurface, quietControl,
        selectedControl, paintControl, horizontalDrag, dragResistance, onContactChange, onDrag)
    return then(layers.frame).then(layers.skin)
}

@OptIn(ExperimentalHazeApi::class)
@Composable
private fun glassLayers(shape: Shape, transparency: Float, enhanced: Boolean, sourceLimit: Float?,
    adjustable: Boolean, tintColor: Color? = null, dragLimit: Dp, interactionEnabled: Boolean,
    dragSuppressed: Boolean, activateOnDrag: Boolean, controlSurface: Boolean = false,
    quietControl: Boolean = false, selectedControl: Boolean = false, paintControl: Boolean = true,
    horizontalDrag: Boolean = true, dragResistance: Float = 0.22f,
    onContactChange: (Boolean) -> Unit, onDrag: () -> Unit, split: Boolean = false, compactTop: Boolean = false,
    fusionMember: GlassFusionMember? = null): GlassLayers {
    val state = LocalGlassState.current
    if (!LocalGlassEnabled.current || state == null) return GlassLayers(Modifier, Modifier)
    val plate = tintColor ?: MaterialTheme.colorScheme.surfaceContainerHigh
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.45f
    val accent = MaterialTheme.colorScheme.primary
    val neutralControl = MaterialTheme.colorScheme.onSurface
    var pressed by remember { mutableStateOf(false) }
    val lightPosition = remember { mutableStateOf(Offset.Unspecified) }
    var dragStarted by remember { mutableStateOf(false) }
    var dragTarget by remember { mutableStateOf(Offset.Zero) }
    val limit = with(LocalDensity.current) { dragLimit.toPx().coerceAtLeast(1f) }
    val contactCallback by rememberUpdatedState(onContactChange)
    val dragCallback by rememberUpdatedState(onDrag)
    val dragThreshold = with(LocalDensity.current) { 6.dp.toPx() }
    // A tap only updates press semantics, never recompose the lens or move a fading
    // highlight to a new contact until it actually crosses the drag threshold.
    val moving = (!activateOnDrag || dragStarted) && pressed && !dragSuppressed
    val motion = remember(limit, compactTop, controlSurface, sourceLimit) {
        GlassMotion(stiffness = when {
            controlSurface -> 600f
            compactTop -> 520f
            sourceLimit != null -> 480f
            else -> 360f
        }, damping = if (controlSurface || compactTop) 0.82f else 0.78f, limit = limit)
    }
    val displacement = remember(motion) { derivedStateOf { motion.position } }
    val suppressed by rememberUpdatedState(dragSuppressed)
    LaunchedEffect(motion) {
        while (currentCoroutineContext().isActive) {
            snapshotFlow { motion.returning }.first { it }
            var previous = withFrameNanos { it }
            while (motion.returning) {
                val now = withFrameNanos { it }
                motion.advance((now - previous) / 1_000_000_000f)
                previous = now
            }
        }
    }
    LaunchedEffect(dragSuppressed, interactionEnabled) {
        if (dragSuppressed || !interactionEnabled) motion.reset()
    }
    val selection = animateFloatAsState(if (selectedControl) 1f else 0f,
        androidx.compose.animation.core.tween(150), label = "glass-selection")
    val deformation = animateFloatAsState(if (moving) 1f else 0f,
        spring(dampingRatio = 0.62f, stiffness = 420f), label = "glass-elastic-contact")
    val contactScale = remember(deformation) { derivedStateOf { 1f - deformation.value.coerceIn(-0.25f, 1f) * 0.012f } }
    val contourTravel = motion.position
    val contourShape = remember(shape, contourTravel, limit, controlSurface) {
        ElasticGlassShape(shape, { contourTravel }, limit, controlSurface)
    }
    val units = LocalDensity.current
    val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
    val fusionGroup = if (fusionMember != null) LocalGlassFusion.current else null
    // geometry() returns the layout outline translated by the member's quantised
    // dragStep. dragStep only advances in coarse steps (limit/3 of travel), so the
    // fusion snapshot recomputes a few times per gesture — enough for overlap
    // detection and neck rendering, but never on every pointer-move frame, which
    // rebuilt the Haze clip each frame and flashed the whole surface.
    val geometry = remember(shape, direction, units, fusionMember) {
        fun currentGeometry(): Path? {
            val dimensions = fusionMember?.coordinates?.size
            return if (dimensions == null || dimensions.width <= 0 || dimensions.height <= 0) null else {
                val extent = Size(dimensions.width.toFloat(), dimensions.height.toFloat())
                val outline = shape.createOutline(extent, direction, units)
                val offset = fusionMember?.dragStep ?: Offset.Zero
                Path().apply {
                    when (outline) {
                        is Outline.Rounded -> addRoundRect(outline.roundRect)
                        is Outline.Rectangle -> addRect(outline.rect)
                        is Outline.Generic -> addPath(outline.path)
                    }
                    if (offset != Offset.Zero) {
                        val matrix = android.graphics.Matrix()
                        matrix.setTranslate(offset.x, offset.y)
                        asAndroidPath().transform(matrix)
                    }
                }
            }
        }
        ::currentGeometry
    }
    SideEffect { if (fusionMember != null) fusionMember.geometry = geometry }
    // Update dragStep in coarse increments so the fusion snapshot only recomputes
    // a few times per gesture rather than on every pointer-move frame.
    // step size = limit/3 so the fusion group detects contact within ~3 steps.
    if (fusionMember != null) {
        val stepPx = (limit / 3f).coerceAtLeast(4f)
        LaunchedEffect(fusionMember, stepPx) {
            snapshotFlow { motion.position }.collect { pos ->
                val qx = kotlin.math.round(pos.x / stepPx) * stepPx
                val qy = kotlin.math.round(pos.y / stepPx) * stepPx
                val newStep = Offset(qx, qy)
                if (fusionMember.dragStep != newStep) fusionMember.dragStep = newStep
            }
        }
    }
    val response = animateFloatAsState(if (moving) 1f else 0f,
        spring(dampingRatio = 0.85f, stiffness = 480f), label = "glass-contact")
    val supported = Build.VERSION.SDK_INT >= 32
    val strength = transparency.coerceIn(0f, 1f)
    // Adjustable input and popovers share a genuinely clear endpoint at rest.
    val inputMaterial = sourceLimit != null
    val adjustableMaterial = inputMaterial || adjustable
    val clear = adjustableMaterial && strength == 1f
    val lens = split && !clear && Build.VERSION.SDK_INT >= 33 && LocalView.current.isHardwareAccelerated
    // Keep a diffuse centre behind dialog labels but reveal more of the actual
    // backdrop at intermediate strengths. Do not change the input bar or endpoints.
    val panel = split && sourceLimit == null
    val transmission = if (panel) strength + 0.44f * strength * (1f - strength) else strength
    val blurDp = when {
        compactTop -> 10f
        panel -> 15f
        lens -> 19f
        else -> 24f
    }
    val style = remember(plate, dark, transmission, enhanced, adjustableMaterial, blurDp, tintColor) { HazeStyle(
        backgroundColor = plate,
        tint = HazeTint(plate.copy(alpha = if (adjustableMaterial) (1f - transmission) * (if (enhanced) 0.72f else 0.88f)
            else (if (dark) 0.88f else 0.82f) - 0.55f * transmission)),
        blurRadius = if (adjustableMaterial) (blurDp * (1f - transmission)).dp else 24.dp,
        noiseFactor = 0f,
        fallbackTint = HazeTint(plate.copy(alpha = if (tintColor != null) 1f
            else if (adjustableMaterial) 1f - transmission else 0.96f - 0.38f * transmission))
    ) }
    // Fully clear means no offscreen Haze pass either: on supported GPUs its
    // zero-radius edge can still leave a bright sampling seam at the plate boundary.
    // Keep the source-selection predicate stable across focus/contact recompositions.
    // Retain Haze's own modifier lifecycle rather than caching a rendering modifier.
    val sourceFilter = remember(sourceLimit) {
        sourceLimit?.let { limit -> { area: dev.chrisbanes.haze.HazeArea -> area.zIndex < limit } }
    }
    val material = if (controlSurface || clear) Modifier
    else Modifier.hazeEffect(state, style = style) {
        blurEnabled = supported
        canDrawArea = sourceFilter
    }
    // Observe in the stationary layout space, BEFORE the moving visual layer.
    // Otherwise translating the surface changes the next event's local position and
    // creates feedback/jitter. Never consume: text selection and child scroll keep working.
    val accessibility = Modifier.semantics {
        this[GlassPressed] = pressed
        this[GlassBlurSupported] = supported
        this[GlassContactScale] = contactScale.value
        this[GlassDragOffset] = displacement.value
        this[GlassLightPosition] = lightPosition.value
        this[GlassContourBow] = glassContourBow(motion.position, limit, units.density, controlSurface)
    }
    val frame = Modifier.pointerInput(state, motion, limit, interactionEnabled, dragResistance, horizontalDrag, activateOnDrag) {
        var active: PointerId? = null
        var origin = Offset.Zero
        awaitPointerEventScope {
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (active == null) {
                        val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                        if (down != null) {
                            active = down.id; origin = down.position; dragStarted = false
                            if (!activateOnDrag) motion.begin()
                        }
                    }
                    val contact = event.changes.firstOrNull { it.id == active && it.pressed }
                    val activeContact = contact != null && interactionEnabled
                    if (pressed != activeContact) contactCallback(activeContact)
                    pressed = activeContact
                    if (contact != null && interactionEnabled) {
                        val delta = contact.position - origin
                        if (!dragStarted && delta.getDistance() > dragThreshold) {
                            dragStarted = true
                            if (activateOnDrag) motion.begin()
                            dragCallback()
                        }
                        fun rubber(value: Float) = limit * value / (abs(value) + limit / dragResistance.coerceIn(0.05f, 1f))
                        dragTarget = if (!activateOnDrag || dragStarted)
                            Offset(if (horizontalDrag) rubber(delta.x) else 0f, rubber(delta.y)) else Offset.Zero
                        if (!suppressed && (!activateOnDrag || dragStarted)) motion.drag(dragTarget, contact.uptimeMillis)
                        // No per-move cancellable animation. Every delivered move is visible
                        // on the very next frame, including long uninterrupted swipes.
                        if (!activateOnDrag || dragStarted) lightPosition.value = contact.position
                    } else {
                        motion.release(event.changes.maxOfOrNull { it.uptimeMillis } ?: 0L)
                        dragStarted = false
                        dragTarget = Offset.Zero
                        if (event.changes.none { it.pressed }) active = null
                    }
                }
            } finally {
                if (pressed) contactCallback(false)
                pressed = false
                motion.release(Long.MAX_VALUE)
                dragTarget = Offset.Zero
                dragStarted = false
            }
        }
    }.then(if (fusionMember == null) accessibility else Modifier).graphicsLayer {
        translationX = displacement.value.x
        translationY = displacement.value.y
        // A legacy inline surface has no separate skin. Never stretch its glyphs by axis.
        if (!split && !controlSurface) {
            scaleX = contactScale.value
            scaleY = contactScale.value
        }
    }
    val optics = if (lens && Build.VERSION.SDK_INT >= 33) {
        Modifier.edgeLens(shape, dark, strength)
    } else Modifier
    val shell = if (split) Modifier.graphicsLayer {
        val stretch = glassStretch(displacement.value, size, density, false)
        // Cap compression on long panels so the leading edge still extends.
        val squeeze = (1f - contactScale.value) * minOf(1f, 72.dp.toPx() / size.maxDimension.coerceAtLeast(1f))
        scaleX = 1f - squeeze + stretch.x
        scaleY = 1f - squeeze + stretch.y
        translationX = displacement.value.x * 0.14f
        translationY = displacement.value.y * 0.14f
    }.outsideShadow(contourShape, floatingPanel = !inputMaterial, dark = dark) else Modifier
    val base = when {
        controlSurface -> Modifier
        split -> shell.clip(contourShape)
        else -> Modifier.clip(contourShape).then(material)
    }
    val skin = base.drawWithContent {
        if (size.minDimension <= 0f) {
            drawContent()
            return@drawWithContent
        }
        if (split) drawContent() // Apply the lens to Haze only, not the rim or finger light.
        val travel = displacement.value
        val point = if (lightPosition.value != Offset.Unspecified)
            (lightPosition.value - travel).let {
                Offset(it.x.coerceIn(0f, size.width), it.y.coerceIn(0f, size.height))
            } else Offset(size.width * 0.25f, 0f)
        val level = response.value.coerceIn(0f, 1f)
        // Velocity comes from delivered pointer samples, not a chasing animation.
        val drift = if (moving) motion.velocity * 0.012f else Offset.Zero
        val speed = (drift.getDistance() / (limit * 0.55f)).coerceIn(0f, 1f)
        val amount = level * (if (controlSurface) 0.42f else 0.85f) * (1f + 0.14f * speed)
        val radius = (if (controlSurface) size.minDimension * 0.9f else
            minOf(size.maxDimension * 0.80f, size.minDimension * 1.75f)).coerceAtLeast(1f)
        // Match the slider's visible rail, not its full 60dp touch target.
        val outline = if (controlSurface && !horizontalDrag && !paintControl) {
            val half = minOf(5.dp.toPx(), size.height / 2f)
            val edge = (22.dp.toPx() - half).coerceIn(0f, center.x)
            Outline.Rounded(androidx.compose.ui.geometry.RoundRect(
                androidx.compose.ui.geometry.Rect(edge, center.y - half, size.width - edge, center.y + half),
                androidx.compose.ui.geometry.CornerRadius(half)))
        } else contourShape.createOutline(size, layoutDirection, this)
        val stretch = if (controlSurface) glassStretch(travel, size, density, true) else Offset.Zero
        val compression = if (controlSurface) contactScale.value else 1f
        val pivot = center
        withTransform({
            if (controlSurface) {
                translate(travel.x * 0.09f, travel.y * 0.09f)
                scale(compression + stretch.x, compression + stretch.y, pivot)
            }
        }) {
            // Tonal children never re-sample wallpaper, and inactive rows stay bare.
            if (controlSurface && paintControl) {
                if (!quietControl) {
                    // Toolbar controls keep their opaque centre in both modes.
                    drawOutline(outline, plate)
                    drawOutline(outline, Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (dark) 0.16f else 0.30f),
                        0.46f to Color.Transparent,
                        1f to Color.Black.copy(alpha = if (dark) 0.13f else 0.075f)))
                } else if (selection.value > 0f) {
                    // A single selected surface; all neighbouring rows stay bare.
                    val tint = lerp(neutralControl, accent, 0.72f)
                    drawOutline(outline, Brush.verticalGradient(
                        0f to tint.copy(alpha = selection.value * if (dark) 0.25f else 0.17f),
                        1f to tint.copy(alpha = selection.value * if (dark) 0.145f else 0.085f)))
                }
            }
            if (amount > 0f) {
                val lead = travel + drift * 0.65f
                val intensity = (lead.getDistance() / limit).coerceIn(0f, 1f)
                val direction = lead / lead.getDistance().coerceAtLeast(1f)
                val hot = point + direction * (radius * speed * 0.09f)
                drawOutline(outline, Brush.radialGradient(
                    0f to Color.White.copy(alpha = amount * if (dark) 0.105f else 0.17f),
                    0.42f to Color.White.copy(alpha = amount * if (dark) 0.065f else 0.105f),
                    0.70f to accent.copy(alpha = amount * 0.025f),
                    1f to Color.Transparent, center = hot, radius = radius))
                if (intensity > 0.01f) {
                    val run = (abs(direction.x) * size.width + abs(direction.y) * size.height) * 0.5f
                    val axis = direction * run.coerceAtLeast(1f)
                    val power = amount * intensity
                    drawOutline(outline, Brush.linearGradient(
                        0f to Color.Black.copy(alpha = power * 0.055f),
                        0.42f to Color.Transparent, 0.62f to Color.Transparent,
                        1f to Color.White.copy(alpha = power * 0.10f),
                        start = center - axis, end = center + axis))
                }
                drawOutline(outline, Brush.radialGradient(
                    0f to Color.White.copy(alpha = amount * 0.25f),
                    0.4f to Color.White.copy(alpha = amount * 0.13f),
                    1f to Color.Transparent, center = hot, radius = radius), style = Stroke(0.9.dp.toPx()))
            }
        }
        if (!split) drawContent()
        if (!controlSurface) {
            val shaped = (panel || compactTop) && !clear
            val rim = Brush.linearGradient(listOf(
                Color.White.copy(alpha = if (shaped) (if (dark) 0.20f else 0.30f) else if (dark) 0.14f else 0.24f),
                Color.White.copy(alpha = 0.015f),
                if (shaped) Color.White.copy(alpha = if (dark) 0.085f else 0.12f)
                else if (inputMaterial) Color.White.copy(alpha = if (dark) 0.10f else 0.12f)
                else Color.Black.copy(alpha = if (dark) 0.10f else 0.045f)
            ), start = Offset.Zero, end = Offset(size.width, size.height))
            drawOutline(outline, rim, style = Stroke(0.55.dp.toPx()))
        }
    }
    val renderedSkin = if (split) skin.then(optics).then(material) else skin
    // The group owns material from the first frame, not just during contact.
    // Keep all gesture/geometry/foreground layers, but do not allocate a second
    // Haze or edge-lens pipeline whose alpha would compete with the group.
    val groupedSkin = if (fusionGroup != null) Modifier else renderedSkin
    return GlassLayers(frame, groupedSkin, accessibility)
}

/** Limit strain in pixels as well as percent, so a long title never stretches like a ribbon. */
private fun glassStretch(travel: Offset, size: Size, density: Float, small: Boolean): Offset {
    // Keep the deformation directional: a left/up drag must not produce the
    // same positive stretch as a right/down drag. The cap stays deliberately
    // restrained so the contour remains stable on real devices.
    val cap = density * if (small) 2.0f else 4.0f
    val x = travel.x.coerceIn(-cap, cap) * 0.42f
    val y = travel.y.coerceIn(-cap, cap) * 0.42f
    val width = size.width.coerceAtLeast(1f)
    val height = size.height.coerceAtLeast(1f)
    return Offset(((x - y * 0.18f) / width).coerceIn(-0.012f, 0.012f),
        ((y - x * 0.18f) / height).coerceIn(-0.012f, 0.012f))
}

/** Soft occlusion outside the actual moving outline only. Never paint behind a clear plate. */
internal fun Modifier.outsideShadow(shape: Shape, floatingPanel: Boolean, dark: Boolean) = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val cutout = Path().apply {
        when (outline) {
            is Outline.Rounded -> addRoundRect(outline.roundRect)
            is Outline.Rectangle -> addRect(outline.rect)
            is Outline.Generic -> addPath(outline.path)
        }
    }
    val spread = if (floatingPanel) 7.dp.toPx() else 3.dp.toPx()
    val opacity = (if (dark) 0.16f else 0.095f) * if (floatingPanel) 1.25f else 1f
    onDrawWithContent {
        clipPath(cutout, ClipOp.Difference) {
            for (i in 1..5) {
                val distance = spread * i / 5f
                withTransform({ translate(0f, distance * 0.33f) }) {
                    drawOutline(outline, Color.Black.copy(alpha = opacity * (6 - i) / 15f),
                        style = Stroke(2f * distance))
                }
            }
        }
        drawContent()
    }
}

/** One visible small-control material shared by toolbar, popup options and switches. */
@Composable
internal fun Modifier.glassControl(shape: Shape, tint: Color, enabled: Boolean = true,
    onContactChange: (Boolean) -> Unit = {}, onDrag: () -> Unit = {}, dragLimit: Dp = 6.dp, horizontalDrag: Boolean = true,
    quiet: Boolean = false, selected: Boolean = false, paintSurface: Boolean = true, activateOnDrag: Boolean = true): Modifier {
    val parentContact = LocalGlassChildContact.current
    return condensedGlass(shape, transparency = 0.52f, sourceLimit = 1f, adjustable = true,
        tintColor = tint, dragLimit = dragLimit, interactionEnabled = enabled, activateOnDrag = activateOnDrag,
        controlSurface = true, quietControl = quiet, selectedControl = selected, paintControl = paintSurface, horizontalDrag = horizontalDrag, dragResistance = 0.52f,
        onContactChange = { parentContact(it); onContactChange(it) }, onDrag = onDrag)
}

// Only the Haze sibling is fed into this GPU pass. No screenshots, bitmap readbacks,
// per-frame shader compilation, or second blur. Sample inwards along the rounded
// rectangle normal; using the actual four corner radii preserves the flat input base.
private const val EDGE_LENS = """
uniform shader backdrop;
uniform float2 extent;
uniform float4 corners;
uniform float band;
uniform float gain;
uniform float night;

half4 main(float2 pixel) {
    float2 halfSize = extent * 0.5;
    float2 pos = pixel - halfSize;
    float radius = pos.y < 0.0 ? (pos.x < 0.0 ? corners.x : corners.y)
                                 : (pos.x < 0.0 ? corners.w : corners.z);
    float2 q = abs(pos) - halfSize + radius;
    if (max(q.x, q.y) < min(radius - band, (radius - band) * 0.707)) return backdrop.eval(pixel);
    float2 arc = max(q, float2(0.0));
    float len = length(arc);
    float depth = radius - len - min(max(q.x, q.y), 0.0);
    if (depth >= band) return backdrop.eval(pixel);
    float2 axis = q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0);
    float2 normal = sign(pos) * (len > 0.001 ? arc / max(len, 0.001) : axis);
    float bevel = 1.0 - smoothstep(0.0, band, depth);
    float bend = (0.52 + 0.30 * abs(normal.x * normal.y)) * bevel * gain;
    float2 uv = clamp(pixel - normal * band * bend, float2(0.5), extent - 0.5);
    half4 sampleColor = backdrop.eval(uv);
    float lum = dot(float3(sampleColor.rgb), float3(0.213, 0.715, 0.072));
    float facing = dot(normal, float2(-0.45, -0.893));
    float reflection = mix(0.115, 0.015, smoothstep(0.12, 0.91, lum));
    float glint = reflection * (0.25 + 0.75 * max(facing, 0.0)) * (1.0 - 0.2 * night);
    float shade = (0.02 + 0.055 * lum) * max(-facing, 0.0);
    float3 rgb = float3(sampleColor.rgb);
    rgb += bevel * gain * ((float3(sampleColor.a) - rgb) * glint - rgb * shade);
    return half4(half3(rgb), sampleColor.a);
}
"""

/** The compiled program belongs to this surface; never share mutable uniforms across windows. */
@RequiresApi(33)
private class GlassLens {
    private val shader = runCatching { android.graphics.RuntimeShader(EDGE_LENS) }.getOrNull()
    private var lastSize = Size.Zero
    private var lastGain = -1f
    private var current: RenderEffect? = null

    fun effect(size: Size, outline: Outline, density: Float, dark: Boolean, gain: Float): RenderEffect? {
        val program = shader ?: return null
        if (size.minDimension < 2f) return null
        if (size == lastSize && gain == lastGain) return current
        lastGain = gain
        lastSize = size
        current = runCatching {
            val rect = (outline as? Outline.Rounded)?.roundRect
            program.setFloatUniform("extent", size.width, size.height)
            program.setFloatUniform("corners", rect?.topLeftCornerRadius?.x ?: 0f,
                rect?.topRightCornerRadius?.x ?: 0f, rect?.bottomRightCornerRadius?.x ?: 0f,
                rect?.bottomLeftCornerRadius?.x ?: 0f)
            program.setFloatUniform("band", minOf(10f * density, size.minDimension * 0.19f))
            program.setFloatUniform("gain", gain)
            program.setFloatUniform("night", if (dark) 1f else 0f)
            android.graphics.RenderEffect.createRuntimeShaderEffect(program, "backdrop").asComposeRenderEffect()
        }.getOrNull()
        return current
    }
}

@RequiresApi(33)
@Composable
internal fun Modifier.edgeLens(shape: Shape, dark: Boolean, transparency: Float): Modifier {
    val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
    val units = LocalDensity.current
    val gain = ((1f - transparency) * 5f).coerceIn(0f, 1f)
    val lens = remember(shape, direction, units, dark) { GlassLens() }
    val plateShape = shape
    return graphicsLayer {
        renderEffect = lens.effect(size, plateShape.createOutline(size, direction, units), units.density, dark, gain)
    }
}
