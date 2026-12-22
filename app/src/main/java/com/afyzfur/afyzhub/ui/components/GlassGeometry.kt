package com.afyzfur.afyzhub.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure visual geometry for a restrained glass response.
 *
 * It deliberately contains no Compose state, Shape, clip or Haze object. The
 * material can therefore keep its sampling node stable while this snapshot is
 * recomputed for the moving rim only.
 */
internal data class GlassGeometry(
    val stretch: Offset,
    val direction: Offset,
    val strain: Float
)

internal fun glassGeometry(travel: Offset, size: Size, density: Float, small: Boolean): GlassGeometry {
    if (size.width <= 0f || size.height <= 0f || travel == Offset.Zero) {
        return GlassGeometry(Offset.Zero, Offset.Zero, 0f)
    }
    val cap = density * if (small) 2.2f else 5f
    val x = travel.x.coerceIn(-cap, cap) * 0.48f
    val y = travel.y.coerceIn(-cap, cap) * 0.48f
    val stretch = Offset(
        ((x - abs(y) * 0.22f) / size.width).coerceIn(-0.016f, 0.022f),
        ((y - abs(x) * 0.22f) / size.height).coerceIn(-0.016f, 0.022f)
    )
    val length = sqrt(travel.x * travel.x + travel.y * travel.y).coerceAtLeast(0.001f)
    val strain = (length / cap.coerceAtLeast(1f)).coerceIn(0f, 1f)
    return GlassGeometry(stretch, Offset(travel.x / length, travel.y / length), strain)
}
