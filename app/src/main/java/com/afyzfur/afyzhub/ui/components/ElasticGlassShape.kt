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
        // A single round-rectangle keeps tangent continuity around the entire
        // silhouette. Never bow an edge midpoint: short capsule edges can turn
        // that local bulge into a visible cusp. Directional strain is applied by
        // the independent material layer, not by stretching text or icons.
        val l = rounded.left + maxOf(0f, -bow.x)
        val t = rounded.top + maxOf(0f, -bow.y)
        val r = rounded.right - maxOf(0f, bow.x)
        val b = rounded.bottom - maxOf(0f, bow.y)
        val fitX = ((r - l) / rounded.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val fitY = ((b - t) / rounded.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
        fun corner(original: androidx.compose.ui.geometry.CornerRadius) =
            androidx.compose.ui.geometry.CornerRadius(original.x * fitX, original.y * fitY)
        val path = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(l, t, r, b,
                corner(rounded.topLeftCornerRadius), corner(rounded.topRightCornerRadius),
                corner(rounded.bottomRightCornerRadius), corner(rounded.bottomLeftCornerRadius)))
        }
        return Outline.Generic(path)
    }
}

internal fun glassContourBow(travel: Offset, limit: Float, density: Float, small: Boolean): Offset {
    // Pixel and strain caps keep long input bars and tiny buttons equally restrained.
    val cap = density * if (small) 0.65f else 1.4f
    return Offset((travel.x / limit.coerceAtLeast(1f)).coerceIn(-1f, 1f) * cap,
        (travel.y / limit.coerceAtLeast(1f)).coerceIn(-1f, 1f) * cap)
}
