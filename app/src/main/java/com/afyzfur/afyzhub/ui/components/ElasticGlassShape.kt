package com.afyzfur.afyzhub.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs

/** A small contour displacement, separate from translation and never applied to glyphs. */
internal class ElasticGlassShape(
    private val base: Shape,
    private val travel: () -> Offset,
    private val limit: Float,
    private val small: Boolean
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val outline = base.createOutline(size, layoutDirection, density)
        val rounded = (outline as? Outline.Rounded)?.roundRect ?: return outline
        val displacement = travel()
        val bow = glassContourBow(displacement, limit, density.density, small)
        if (abs(bow.x) + abs(bow.y) < 0.01f) return outline
        // Inset the shoulders before bowing the leading edge. The tip reaches the
        // original bounds, so the Haze buffer covers every pixel of the contour.
        val l = rounded.left + maxOf(0f, -bow.x)
        val t = rounded.top + maxOf(0f, -bow.y)
        val r = rounded.right - maxOf(0f, bow.x)
        val b = rounded.bottom - maxOf(0f, bow.y)
        val fitX = ((r - l) / rounded.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val fitY = ((b - t) / rounded.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
        fun corner(original: androidx.compose.ui.geometry.CornerRadius, x: Float, y: Float) =
            androidx.compose.ui.geometry.CornerRadius(
                (original.x * fitX - y * 1.2f).coerceAtLeast(0f),
                (original.y * fitY - x * 1.2f).coerceAtLeast(0f))
        val tl = corner(rounded.topLeftCornerRadius, maxOf(0f, -bow.x), maxOf(0f, -bow.y))
        val tr = corner(rounded.topRightCornerRadius, maxOf(0f, bow.x), maxOf(0f, -bow.y))
        val br = corner(rounded.bottomRightCornerRadius, maxOf(0f, bow.x), maxOf(0f, bow.y))
        val bl = corner(rounded.bottomLeftCornerRadius, maxOf(0f, -bow.x), maxOf(0f, bow.y))
        val k = 0.5522848f
        val path = Path()
        var start = Offset(l + tl.x, t)
        path.moveTo(start.x, start.y)
        fun edge(end: Offset, normal: Offset) {
            val span = end - start
            if (span.getDistance() < 1f) { start = end; return }
            val middle = start + span * 0.5f + normal
            path.cubicTo(start.x + span.x / 6f, start.y + span.y / 6f,
                middle.x - span.x / 6f, middle.y - span.y / 6f, middle.x, middle.y)
            path.cubicTo(middle.x + span.x / 6f, middle.y + span.y / 6f,
                end.x - span.x / 6f, end.y - span.y / 6f, end.x, end.y)
            start = end
        }
        edge(Offset(r - tr.x, t), Offset(0f, minOf(0f, bow.y)))
        path.cubicTo(r - tr.x * (1f - k), t, r, t + tr.y * (1f - k), r, t + tr.y)
        start = Offset(r, t + tr.y)
        edge(Offset(r, b - br.y), Offset(maxOf(0f, bow.x), 0f))
        path.cubicTo(r, b - br.y * (1f - k), r - br.x * (1f - k), b, r - br.x, b)
        start = Offset(r - br.x, b)
        edge(Offset(l + bl.x, b), Offset(0f, maxOf(0f, bow.y)))
        path.cubicTo(l + bl.x * (1f - k), b, l, b - bl.y * (1f - k), l, b - bl.y)
        start = Offset(l, b - bl.y)
        edge(Offset(l, t + tl.y), Offset(minOf(0f, bow.x), 0f))
        path.cubicTo(l, t + tl.y * (1f - k), l + tl.x * (1f - k), t, l + tl.x, t)
        path.close()
        return Outline.Generic(path)
    }
}

internal fun glassContourBow(travel: Offset, limit: Float, density: Float, small: Boolean): Offset {
    // Pixel and strain caps keep long input bars and tiny buttons equally restrained.
    val cap = density * if (small) 0.65f else 1.4f
    return Offset((travel.x / limit.coerceAtLeast(1f)).coerceIn(-1f, 1f) * cap,
        (travel.y / limit.coerceAtLeast(1f)).coerceIn(-1f, 1f) * cap)
}
