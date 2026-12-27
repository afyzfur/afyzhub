// SPDX-FileCopyrightText: 2026 afyzfur
// SPDX-License-Identifier: AGPL-3.0-only

package com.afyzfur.afyzhub.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.toPath

// 针对 20–24 dp 简化轮廓。共享只读路径，滚动列表和按压回弹时不重复解析。
private fun outline(data: String): Path = PathParser().parsePathString(data).toPath().apply {
    fillType = PathFillType.EvenOdd
}

private val hub = Offset(12f, 12f)
private val knotArm = outline("M12 8 L15.46 10 V16.4 C15.46 22.3 7.9 23.5 5.9 18.4")
private val spark = outline("M12 0.6 C13 7.8 16.2 11 23.4 12 C16.2 13 13 16.2 12 23.4 C11 16.2 7.8 13 0.6 12 C7.8 11 11 7.8 12 0.6 Z")
private val gem = outline("M1 10 L9.5 1 H14.5 L23 10 L12 23 Z M6 10 L12 17 L18 10 L12 13 Z")
private val whale = outline("M1 10 Q5 5 10 8 L15.4 12.5 Q18 14 19 10.1 Q15.7 9 16.4 4.1 Q19.4 4.9 20.2 7.2 Q21 5.8 23.5 5.7 Q23.2 9.3 21 10.6 C20 18 13 22.1 6 18 Q2.5 16 1 10 Z M5.1 11.6 a1.12 1.12 0 1 0 2.24 0 a1.12 1.12 0 1 0 -2.24 0")
private val fin = outline("M8 13 Q13 14 16.5 20 Q11 20 8 13")
private val comet = outline("M1 23 L10 10 L23 1 L14 14 Z")
private val qwenWing = outline("M3.3 8.3 L8.3 1.8 H16.2 L20.1 8.6 L15.7 8.6 L13.6 5.2 H10.4 L6.5 11.7 Z")
private val kimi = outline("M3 3 H7.3 V11.5 L13.8 5 H19.4 L12.2 12 L21.5 21 H15.4 L7.3 13 V21 H3 Z")
private val slash = outline("M2 5 H22 L18.6 9 H2 Z M14.3 10 L9.7 15 H15 L19.5 10 Z M5.5 16 H22 V20 H2 Z")
private val wave = outline("M2 14 C4 14 4 7 6 7 S8 19 10 19 S12 4 14 4 S16 16 18 16 S20 10 22 10")
private val bob = outline("M3 19 C1 16 1 4 9 2 Q22 -1 22 14 L21 19 L17 19 C15 22 9 22 7 19 Z")
private val face = outline("M5 12 Q9 12 12 7 Q15 11 19 12 V14 C18 22 6 22 5 14 Z")
private val cloud = outline("M2.5 13 C4.5 4 15 1 20 9 C23 16 14 19 11 13 C8 7 0 11 3 17 C7 24 20 20 22 12")
private val infinity = outline("M12 12 C9.5 8 8.2 5 6 5 C2.3 5 -1 19 5.1 19 C10 19 12.7 5 17.5 5 C21.8 5 24 19 19 19 C16 19 14.6 15.5 12 12 Z")
private val stairs = outline("M1 20 V15 H6 V10 H11 V5 H22 V10 H16 V15 H11 V20 Z")
private val book = outline("M2 4 Q7 4 11 7 V21 Q7 18 2 18 Z M13 7 Q17 4 22 4 V18 Q17 18 13 21 Z")
private val anthropic = outline("M1 21 L8 3 H12 L19 21 H14.8 L13.4 17 H6.5 L5 21 Z M7.7 13.6 H12.1 L10 7.5 Z M14 3 H17.8 L24 19.3 L21.1 21 Z")
private val eye = outline("M1 12 Q10 1 23 10 Q17 24 5 15 Q10 6 17 12 Q14 17 10 13")
private val brackets = outline("M10 4 H4 Q1 4 1 7 V17 Q1 20 4 20 H10 L8 16.5 H5 V7.5 H8 Z M14 4 H20 Q23 4 23 7 V17 Q23 20 20 20 H14 L16 16.5 H19 V7.5 H16 Z M9 10.5 H15 V13.5 H9 Z")
private val branch = outline("M2 12 H6 C10 12 11 6 16 6 H20 M6 12 C10 12 11 18 16 18 H20 M17 3 L21 6 L17 9 M17 15 L21 18 L17 21")
private val llama = outline("M6 11 C4 9 3 1 6 2 Q9 3 9 7 Q12 6 15 7 Q16 3 18 2 C21 1 20 9 18 11 C23 25 1 25 6 11 Z")
private val groq = outline("M15 14 C9 17 4 14 4 9 C4 0.5 18 0.5 18 9 V14 Q18 21 10 21")

private fun DrawScope.trace(path: Path, tint: Color, width: Float) = drawPath(
    path, tint, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
)

internal fun DrawScope.drawModelLogo(kind: ModelIconKind, ink: Color, dark: Boolean) {
    val blue = if (dark) Color(0xFF75ACFF) else Color(0xFF296BED)
    val violet = if (dark) Color(0xFFAB99FF) else Color(0xFF6745E8)
    val orange = if (dark) Color(0xFFFF996F) else Color(0xFFD96135)
    val teal = if (dark) Color(0xFF46D9CD) else Color(0xFF029891)
    scale(size.minDimension / 24f, pivot = Offset.Zero) {
        when (kind) {
            ModelIconKind.OPENAI -> repeat(6) { i ->
                rotate(i * 60f, hub) { trace(knotArm, ink, 2.05f) }
            }
            ModelIconKind.CLAUDE -> repeat(14) { i ->
                rotate(i * (360f / 14) + 7f, hub) {
                    drawLine(orange, hub, Offset(11.5f, 1.8f + i % 3 * 0.6f), 2.45f, StrokeCap.Round)
                }
            }
            ModelIconKind.GEMINI -> drawPath(spark, Brush.linearGradient(
                listOf(Color(0xFFF56564), violet, blue, Color(0xFF18BBA6)), Offset(6f, 3f), Offset(17f, 21f)
            ))
            ModelIconKind.GEMMA -> drawPath(gem, Brush.verticalGradient(listOf(Color(0xFF23C8EA), blue), 1f, 22f))
            ModelIconKind.DEEPSEEK -> {
                drawPath(whale, blue)
                drawPath(fin, if (dark) Color(0xFF4386EC) else Color(0xFF114AC3))
            }
            ModelIconKind.GROK -> {
                drawPath(comet, ink)
                repeat(2) { i -> drawArc(ink,  -23f + i * 180f, 136f, false, Offset(4f, 4f), Size(16f, 16f), style = Stroke(2.4f)) }
            }
            ModelIconKind.QWEN -> repeat(3) { i ->
                rotate(i * 120f, hub) { drawPath(qwenWing, lerp(violet, blue, i * 0.19f)) }
            }
            ModelIconKind.KIMI -> {
                drawPath(kimi, ink)
                drawCircle(blue, 2.3f, Offset(19.8f, 4f))
            }
            ModelIconKind.GLM -> drawPath(slash, Brush.linearGradient(listOf(blue, violet), Offset.Zero, Offset(24f, 24f)))
            ModelIconKind.MINIMAX -> trace(wave, Color(0xFFF24F65), 2.55f)
            ModelIconKind.DOUBAO -> {
                drawPath(bob, if (dark) Color(0xFF8F89E9) else Color(0xFF38355E))
                drawPath(face, Color(0xFFFFD8B9))
                for (x in listOf(9f, 15f)) drawCircle(Color(0xFF382749), 1.1f, Offset(x, 13.7f))
            }
            ModelIconKind.HUNYUAN -> trace(cloud, blue, 2.9f)
            ModelIconKind.MISTRAL -> {
                val bands = listOf(0xFFFFB820, 0xFFFF9423, 0xFFFF721D, 0xFFFF5022, 0xFFE63319)
                bands.forEachIndexed { row, color ->
                    val y = 2f + row * 4f
                    val width = if (row == 1) 8f else 4f
                    drawRect(Color(color), Offset(2f, y), Size(width, 4f))
                    drawRect(Color(color), Offset(22f - width, y), Size(width, 4f))
                    if (row == 2) drawRect(Color(color), Offset(10f, y), Size(4f, 4f))
                }
            }
            ModelIconKind.META -> trace(infinity, blue, 3.2f)
            ModelIconKind.STEPFUN -> drawPath(stairs, blue)
            ModelIconKind.INTERNLM -> drawPath(book, Brush.horizontalGradient(listOf(blue, teal), 2f, 22f))
            ModelIconKind.COHERE -> {
                drawLine(teal, Offset(6f, 10f), Offset(14f, 6f), 8f, StrokeCap.Round)
                drawCircle(orange, 4f, Offset(7f, 18f))
                drawCircle(violet, 4.7f, Offset(17.5f, 15f))
            }
            ModelIconKind.ANTHROPIC -> drawPath(anthropic, ink)
            ModelIconKind.NVIDIA -> trace(eye, if (dark) Color(0xFFA6DB41) else Color(0xFF649900), 2.2f)
            ModelIconKind.BYTEDANCE -> repeat(4) { i ->
                val y = if (i % 2 == 0) 7f else 2f
                drawRect(lerp(blue, teal, i / 3f), Offset(2.5f + i * 5f, y), Size(3.8f, 15f))
            }
            ModelIconKind.ALIYUN -> drawPath(brackets, orange)
            ModelIconKind.GOOGLE -> {
                val colors = listOf(0xFF4285F4, 0xFF34A853, 0xFFFBBC05, 0xFFEA4335)
                val angles = intArrayOf(0, 54, 153, 207, 321)
                colors.forEachIndexed { i, color ->
                    drawArc(Color(color), angles[i].toFloat(), (angles[i + 1] - angles[i]).toFloat(), false,
                        Offset(3.5f, 3.5f), Size(17f, 17f), style = Stroke(4f))
                }
                drawRect(Color(0xFF4285F4), Offset(12f, 10f), Size(10.5f, 4f))
            }
            ModelIconKind.OPENROUTER -> trace(branch, ink, 2.65f)
            ModelIconKind.AIHUBMIX -> repeat(3) { i ->
                rotate(i * 120f, hub) {
                    drawLine(lerp(violet, teal, i * 0.5f), Offset(5f, 9f), Offset(12f, 3f), 4f, StrokeCap.Round)
                }
            }
            ModelIconKind.AI302 -> repeat(3) { i ->
                val x = 2f + 6f * i
                drawLine(orange, Offset(x, 18f), Offset(x + 7f, 6f), 3.6f, StrokeCap.Round)
            }
            ModelIconKind.GROQ -> trace(groq, ink, 2.8f)
            ModelIconKind.CEREBRAS -> repeat(4) { i ->
                val inset = 2.5f + 2.55f * i
                val side = 24f - 2 * inset
                drawArc(orange, 50f, 260f, false, Offset(inset, inset), Size(side, side), style = Stroke(1.7f, cap = StrokeCap.Round))
            }
            ModelIconKind.OLLAMA -> {
                trace(llama, ink, 1.9f)
                for (x in listOf(9f, 15f)) drawCircle(ink, 1.1f, Offset(x, 12f))
                drawCircle(ink, 1.35f, Offset(12f, 16f))
            }
        }
    }
}
