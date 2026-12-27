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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import android.graphics.BitmapFactory
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** 已识别的系列使用本地品牌图标，未知型号才显示轨道首字。 */
@Composable
fun ModelIcon(
    modelName: String,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    bare: Boolean = false
) {
    val kind = remember(modelName) { matchModelIcon(modelName) }
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.4f
    if (kind != null) {
        val resources = LocalContext.current.resources
        val logo = kind.logoResource(dark)
        // 640px 源图在列表中只显示 20–24dp，解码时缩小，避免每个位置持有完整位图。
        val bitmap = remember(resources, logo) {
            val options = BitmapFactory.Options().apply { inSampleSize = 4 }
            BitmapFactory.decodeResource(resources, logo, options)?.asImageBitmap()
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
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
    }
    val key = mark.hashCode()
    val hue = ((key * 137 % 360) + 360) % 360
    val accent = Color.hsl(hue.toFloat(), 0.65f, if (dark) 0.72f else 0.39f)
    val angle = (key % 8) * 45f
    val radians = Math.toRadians(angle.toDouble())
    Canvas(modifier.size(size)) {
        val d = this.size.minDimension
        if (!bare) drawCircle(colors.surfaceVariant, radius = d / 2f)
        val radius = d * 0.445f
        drawArc(
            color = accent, startAngle = angle + 31f, sweepAngle = 298f, useCenter = false,
            topLeft = center - androidx.compose.ui.geometry.Offset(radius, radius),
            size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
            style = Stroke(width = d * 0.065f, cap = StrokeCap.Round)
        )
        val direction = androidx.compose.ui.geometry.Offset(cos(radians).toFloat(), sin(radians).toFloat())
        drawCircle(accent, d * 0.076f, center + direction * (d * 0.42f))
        paint.textSize = d * 0.55f
        paint.textSize *= (d * 0.68f / paint.measureText(mark)).coerceAtMost(1f)
        val baseline = center.y - (paint.ascent() + paint.descent()) / 2f
        drawContext.canvas.nativeCanvas.drawText(mark, center.x, baseline, paint)
    }
}
