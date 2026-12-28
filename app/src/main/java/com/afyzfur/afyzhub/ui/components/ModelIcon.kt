// SPDX-FileCopyrightText: 2026 afyzfur
// SPDX-License-Identifier: AGPL-3.0-only

package com.afyzfur.afyzhub.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 已识别的系列使用本地品牌图标，未知型号只显示简洁的粗体首字。 */
@Composable
fun ModelIcon(
    modelName: String,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    bare: Boolean = false
) {
    val kind = remember(modelName) { matchModelIcon(modelName) }
    val colors = MaterialTheme.colorScheme
    if (kind != null) {
        val assets = LocalContext.current.assets
        val pixels = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }
        val foreground = colors.onSurface.toArgb()
        val bitmap = remember(assets, kind, pixels, foreground) {
            kind.logoBitmap(assets, pixels, foreground)?.asImageBitmap()
        }
        if (bitmap != null) {
            Image(bitmap = bitmap, contentDescription = null, modifier = modifier.size(size))
            return
        }
    }

    val mark = remember(modelName) { modelInitial(modelName) }
    val ink = if (bare) colors.onSurface else colors.onSurfaceVariant
    val paint = remember(ink) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink.toArgb()
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            isSubpixelText = true
        }
    }
    Canvas(modifier.size(size)) {
        val d = this.size.minDimension
        paint.textSize = d * 0.72f
        val measured = paint.measureText(mark).coerceAtLeast(1f)
        paint.textScaleX = (d * 0.62f / measured).coerceIn(0.78f, 1f)
        val baseline = center.y - (paint.ascent() + paint.descent()) / 2f
        drawContext.canvas.nativeCanvas.drawText(mark, center.x, baseline, paint)
    }
}

