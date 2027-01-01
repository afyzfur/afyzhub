package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afyzfur.afyzhub.data.settings.MessageDisplayOptions
import com.afyzfur.afyzhub.domain.model.Message
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun MessageTime(createdAt: Long, modifier: Modifier) {
    val time = remember(createdAt) {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(createdAt))
    }
    Text(time, modifier, fontSize = 12.sp, lineHeight = 16.sp,
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun decimal(n: Double) = String.format(Locale.ROOT, "%.1f", n).removeSuffix(".0")
private fun compactCount(n: Int) = if (n < 1000) n.toString() else "${decimal(n / 1000.0)}k"

internal fun cacheReadings(cached: Int?, input: Int?): List<String> {
    if (cached == null || cached < 0) return listOf("缓存 —", "命中 —")
    val rate = if (input != null && input > 0 && cached <= input) "${(cached * 100L + input / 2) / input}%" else "—"
    return listOf("缓存 ${compactCount(cached)}", "命中 $rate")
}

private fun formatReplyLatency(millis: Long): String = when {
    millis < 1000 -> "${millis}ms"
    millis < 60_000 -> "${decimal(millis / 1000.0)}s"
    else -> "${millis / 60_000}m${(millis % 60_000) / 1000}s"
}

@Composable
internal fun ReplyStats(message: Message, options: MessageDisplayOptions, modifier: Modifier = Modifier) {
    val metrics = remember(message, options) {
        buildList {
            if (options.showTokenUsage) {
                message.promptTokens?.takeIf { it >= 0 }?.let { add("↑${compactCount(it)}") }
                message.completionTokens?.takeIf { it >= 0 }?.let { add("↓${compactCount(it)}") }
            }
            if (options.showSpeed) message.tokensPerSecond?.let { add("${decimal(it)} tok/s") }
            if (options.showLatency) message.latencyMs?.takeIf { it >= 0 }?.let { add(formatReplyLatency(it)) }
            if (options.showTokenUsage) addAll(cacheReadings(message.cachedTokens, message.promptTokens))
        }
    }
    if (metrics.isEmpty()) return
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    // Match the left ink edge of the 20 dp icon inside its 40 dp tap target.
    Layout(modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp).testTag("reply-stats"), content = {
        metrics.forEachIndexed { i, item ->
            if (i > 0) Canvas(Modifier.size(10.dp, 2.dp)) { drawCircle(ink.copy(alpha = 0.48f)) }
            Text(item, color = ink.copy(alpha = 0.84f), style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp, lineHeight = 15.sp, softWrap = false)
        }
    }) { children, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val parts = children.map { it.measure(loose) }
        val rowHeight = parts.maxOf { it.height }
        val x = IntArray(parts.size) { -1 }
        val y = IntArray(parts.size)
        var top = 0
        var end = 0
        for (i in parts.indices step 2) {
            if (i > 0) {
                val dot = parts[i - 1]
                // Only place a separator if both neighbouring readings fit on this line.
                if (end + dot.width + parts[i].width <= constraints.maxWidth) {
                    x[i - 1] = end
                    y[i - 1] = top
                    end += dot.width
                } else {
                    end = 0
                    top += rowHeight
                }
            }
            x[i] = end
            y[i] = top
            end += parts[i].width
        }
        layout(constraints.maxWidth, top + rowHeight) {
            parts.forEachIndexed { i, part ->
                if (x[i] >= 0) part.placeRelative(x[i], y[i] + (rowHeight - part.height) / 2)
            }
        }
    }
}
