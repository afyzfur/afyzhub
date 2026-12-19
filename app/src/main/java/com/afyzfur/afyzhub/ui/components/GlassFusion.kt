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
    // dragStep is a quantised projection of the motion translation. It is a
    // mutableStateOf so derivedStateOf can track it and recompute the union path
    // when the dragged member moves far enough to change the overlap state.
    // Step size = limit/3, so at most a few snapshot invalidations per gesture.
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

/**
 * One persistent backdrop paints disconnected and connected peers; content stays separate.
 *
 * Flash-free architecture
 * -----------------------
 * The Haze offscreen pass re-samples whenever its input canvas bounds or clip change.
 * To keep it stable we give hazeEffect a fixed rectangular Modifier that never changes
 * shape during a gesture — it lives on [hazeLayer] below.
 *
 * The union-path clip (which DOES change with dragStep) lives on a SEPARATE [clipLayer]
 * that sits above hazeLayer and draws with BlendMode.DstIn inside an Offscreen
 * graphicsLayer, erasing the Haze output outside the path.  Because [hazeLayer]'s own
 * Modifier chain does not change, Haze does not trigger a re-sample on every step.
 *
 * The [outsideShadow] uses [unionShape] which is frozen until the contact-state flips
 * (touching ↔ separated), so drawWithCache is not rebuilt on every dragStep either.
 */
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

    // unionShape is frozen until contact state flips so outsideShadow's drawWithCache
    // is not rebuilt on every dragStep.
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

        // ── Layer 0: shadow ──────────────────────────────────────────────────
        // Shape is frozen; drawWithCache is not rebuilt on dragStep changes.
        Box(Modifier.matchParentSize()
            .outsideShadow(unionShape, floatingPanel = false, dark = dark))

        // ── Clipped wrapper + static Haze child ─────────────────────────────
        // The clip lives on THIS wrapper Box. The hazeEffect child inside keeps a
        // fully static rectangular Modifier chain, so Haze never re-inits or
        // re-samples mid-gesture: only this wrapper's outline is re-created when
        // the union path changes, which is a cheap draw-side update.
        Box(Modifier.matchParentSize().clip(unionShape)) {
            val hazeChild = if (strength < 1f)
                Modifier.matchParentSize().hazeEffect(state, style = style) {
                    blurEnabled = Build.VERSION.SDK_INT >= 32
                    canDrawArea = sourceFilter
                }
            else Modifier.matchParentSize()
            Box(hazeChild)
        }

        // ── Rim ─────────────────────────────────────────────────────────────
        // Reads the live union path inside the draw lambda only; no layer,
        // graphicsLayer or Haze state participates, so it cannot flash.
        Box(Modifier.matchParentSize().drawWithContent {
            val path = group.snapshot.value.path
            drawOutline(Outline.Generic(path), Brush.linearGradient(listOf(
                Color.White.copy(alpha = if (dark) 0.20f else 0.30f),
                Color.White.copy(alpha = 0.015f),
                Color.White.copy(alpha = if (dark) 0.085f else 0.12f))),
                style = Stroke(0.55.dp.toPx()))
        })

        CompositionLocalProvider(LocalGlassFusion provides group, content = { content() })
    }
}
