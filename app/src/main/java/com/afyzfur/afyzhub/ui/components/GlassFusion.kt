package com.afyzfur.afyzhub.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** Only peer plates in the same local group may fuse. A popup is a different window/layer. */
internal val LocalGlassFusion = staticCompositionLocalOf<GlassFusionState?> { null }
internal val GlassFusionAmount = SemanticsPropertyKey<Float>("GlassFusionAmount")

internal class GlassFusionMember {
    var coordinates by mutableStateOf<LayoutCoordinates?>(null)
    var layoutBounds by mutableStateOf(Rect.Zero)
    // Returns the outline path in the member's OWN local coordinate space,
    // Quantised projection of the member's motion translation, updated only when
    // the drag travels a coarse step (limit/3). Snapshot recomputation therefore
    // happens a handful of times per gesture instead of on every pointer frame,
    // which kept rebuilding the Haze clip and caused whole-surface flashing.
    var dragStep by mutableStateOf(Offset.Zero)
    var geometry: () -> Path? = { null }
}

internal class GlassFusionState(private val density: Float) {
    val members = mutableStateListOf<GlassFusionMember>()
    var coordinates by mutableStateOf<LayoutCoordinates?>(null)
    val snapshot: State<GlassFusionSnapshot> = derivedStateOf {
        val host = coordinates
        if (host == null || !host.isAttached) GlassFusionSnapshot(Path(), 0f)
        else {
            val paths = members.mapNotNull { member ->
                val child = member.coordinates
                val path = member.geometry()
                // LayoutCoordinates is reused when an offset changes. Read explicit bounds
                // as snapshot state so layout-only separation invalidates the cached union.
                val placed = member.layoutBounds
                if (child == null || !child.isAttached || path == null || placed.width <= 0f) null else {
                    val origin = host.localPositionOf(child, Offset.Zero)
                    Path().apply { addPath(path, origin) }
                }
            }
            var fraction = 0f
            for (i in paths.indices) for (j in i + 1 until paths.size) {
                fraction = maxOf(fraction, glassFusionFraction(paths[i].getBounds(), paths[j].getBounds(), 5f * density))
            }
            val neckRadius = (2.0f + 10.0f * fraction) * density
            // Always provide the peer silhouettes, including the disconnected state.
            // Contact changes geometry only, never which backdrop node paints it.
            GlassFusionSnapshot(smoothGlassUnion(paths, if (fraction > 0f) neckRadius else 0f), fraction)
        }
    }
}

internal data class GlassFusionSnapshot(val path: Path, val fraction: Float)

internal fun glassFusionFraction(a: Rect, b: Rect, reach: Float): Float {
    val dx = maxOf(a.left - b.right, b.left - a.right)
    val dy = maxOf(a.top - b.bottom, b.top - a.bottom)
    // Avoid merging merely diagonal bounding corners that do not share an edge.
    if (dx > 0f && dy > 0f) return 0f
    val gap = maxOf(dx, dy)
    // Full shared material just before contact, so a reachable narrow gap
    // is not left half-faded behind two separately painted silhouettes.
    val fullGap = minOf(2f * reach / 5f, reach * 0.5f)
    val t = ((reach - gap) / (reach - fullGap).coerceAtLeast(1f)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Vector morphological closing gives a round neck, not a painted connector or blurred text. */
internal fun smoothGlassUnion(paths: List<Path>, radius: Float): Path {
    val union = android.graphics.Path()
    paths.forEach { union.op(it.asAndroidPath(), android.graphics.Path.Op.UNION) }
    if (radius <= 0f || union.isEmpty) return union.asComposePath()
    val expanded = android.graphics.Path()
    android.graphics.Paint().apply {
        style = android.graphics.Paint.Style.FILL_AND_STROKE
        strokeWidth = radius * 2f
        strokeJoin = android.graphics.Paint.Join.ROUND
        strokeCap = android.graphics.Paint.Cap.ROUND
    }.getFillPath(union, expanded)
    // Resolve overlapping expanded strokes before erosion. Otherwise the
    // internal boundaries of the two dilated peers can cut the neck apart.
    val merged = android.graphics.Path().apply {
        op(expanded, expanded, android.graphics.Path.Op.UNION)
    }
    val boundary = android.graphics.Path()
    android.graphics.Paint().apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = radius * 2f
        strokeJoin = android.graphics.Paint.Join.ROUND
    }.getFillPath(merged, boundary)
    val closed = android.graphics.Path().apply { op(merged, boundary, android.graphics.Path.Op.DIFFERENCE) }
    // The original silhouettes must never shrink as they begin to join.
    closed.op(union, android.graphics.Path.Op.UNION)
    return closed.asComposePath()
}

/** One persistent backdrop paints disconnected and connected peers; content stays separate. */
@OptIn(ExperimentalHazeApi::class)
@Composable
internal fun GlassFusionGroup(transparency: Float, sourceLimit: Float,
    modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val state = LocalGlassState.current
    if (!LocalGlassEnabled.current || state == null) {
        Box(modifier, content = content)
        return
    }
    val units = LocalDensity.current
    val group = remember(units.density) { GlassFusionState(units.density) }
    val snapshot by group.snapshot
    // Publish a new immutable Shape for each geometry snapshot. Compose caches
    // outlines by Shape equality; a stable Shape reading mutable paths can leave
    // the clipping layer on an older frame while the border draws the new path.
    // The union path is published as an immutable Shape only when the CONTACT
    // STATE flips (disconnected <-> touching) — never on every quantised dragStep.
    // outsideShadow runs in drawWithCache; handing it a fresh Shape instance per
    // step rebuilt the whole cache mid-gesture and caused the visible repaint
    // jump on real devices. The rim still follows the live path every frame.
    val touching = snapshot.fraction > 0f
    val frozenUnion = remember(touching) { snapshot }
    val unionShape = remember(frozenUnion) { object : Shape {
        private val outlinePath = Path().apply { addPath(frozenUnion.path) }
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
            Outline.Generic(outlinePath)
    } }
    val plate = MaterialTheme.colorScheme.surfaceContainerHigh
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.45f
    val strength = transparency.coerceIn(0f, 1f)
    val style = remember(plate, strength) { HazeStyle(backgroundColor = plate,
        tint = HazeTint(plate.copy(alpha = (1f - strength) * 0.88f)),
        blurRadius = (10f * (1f - strength)).dp, noiseFactor = 0f,
        fallbackTint = HazeTint(plate.copy(alpha = 1f - strength))) }
    val sourceFilter = remember(sourceLimit) {
        { area: dev.chrisbanes.haze.HazeArea -> area.zIndex < sourceLimit }
    }
    Box(modifier.onGloballyPositioned { group.coordinates = it }
        .semantics { this[GlassFusionAmount] = snapshot.fraction }) {
        // One persistent material owns both disconnected bubbles and their neck.
        // Never cross-fade translucent materials: their combined opacity is not
        // linear, and swapping Haze/AGSL pipelines causes visible brightness jumps.
        //
        // unionShape only updates when contact state flips (touching <-> separated),
        // so outsideShadow's drawWithCache is not rebuilt on every dragStep.
        // The canvas clipPath wrapping drawContent() does not change Haze's sampled
        // input area — hazeEffect attaches before the drawWithContent lambda runs —
        // so the quantised dragStep keeps both Haze and the shadow repaint-stable.
        run {
            var backplate = Modifier.matchParentSize()
                .outsideShadow(unionShape, floatingPanel = false, dark = dark)
                .drawWithContent {
                    val path = group.snapshot.value.path
                    clipPath(path) { this@drawWithContent.drawContent() }
                    drawOutline(Outline.Generic(path), Brush.linearGradient(listOf(
                        Color.White.copy(alpha = if (dark) 0.20f else 0.30f),
                        Color.White.copy(alpha = 0.015f),
                        Color.White.copy(alpha = if (dark) 0.085f else 0.12f))),
                        style = Stroke(0.55.dp.toPx()))
                }
            if (strength < 1f) backplate = backplate.hazeEffect(state, style = style) {
                blurEnabled = Build.VERSION.SDK_INT >= 32
                canDrawArea = sourceFilter
            }
            Box(backplate)
        }
        CompositionLocalProvider(LocalGlassFusion provides group, content = { content() })
    }
}
