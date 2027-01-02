package com.afyzfur.afyzhub.ui.chat

import com.afyzfur.afyzhub.ui.theme.*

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
internal fun MessageTime(createdAt: Long, modifier: Modifier, user:Boolean=false) {
    val look = LocalLook.current
    val format = look["date"]
    if (format=="隐藏") return
    val today = java.time.LocalDate.now()
    val time = remember(createdAt,format,today) {
        val day = java.time.Instant.ofEpochMilli(createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val pattern = when(format) {
            "完整无秒" -> "yyyy-MM-dd HH:mm"
            "月日时分" -> "MM-dd HH:mm"
            "时分" -> "HH:mm"
            "时分秒" -> "HH:mm:ss"
            "智能" -> when(day) { today -> "'今天' HH:mm"; today.minusDays(1) -> "'昨天' HH:mm"; else -> "yyyy-MM-dd HH:mm" }
            else -> "yyyy-MM-dd HH:mm:ss"
        }
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(createdAt))
    }
    val colors=MaterialTheme.colorScheme
    val ink=look.ink(if(user) "userTime" else "aiTime",
        if(LocalPanelAppearance.current.hasBackgroundImage) colors.onSurface else colors.onSurfaceVariant)
    Text(time, modifier, fontSize = look.n("timeSize").sp, lineHeight = (look.n("timeSize")+4).sp,
        style = MaterialTheme.typography.labelSmall.copy(shadow=wallpaperShadow(ink,1f)),color=ink)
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
    val look = LocalLook.current
    val metrics = remember(message, options,look) {
        fun count(value:Int) = if(look.on("compact")) compactCount(value) else value.toString()
        buildList {
            if (options.showTokenUsage) {
                if(look.on("prompt")) message.promptTokens?.takeIf { it >= 0 }?.let { add("↑${count(it)}") }
                if(look.on("output")) message.completionTokens?.takeIf { it >= 0 }?.let { add("↓${count(it)}") }
            }
            if (options.showSpeed) message.tokensPerSecond?.let { add("${decimal(it)} tok/s") }
            if (options.showLatency) message.latencyMs?.takeIf { it >= 0 }?.let { add(formatReplyLatency(it)) }
            if (options.showTokenUsage) {
                val cache = cacheReadings(message.cachedTokens,message.promptTokens)
                if(look.on("cache")) add(message.cachedTokens?.takeIf { it>=0 }?.let { "缓存 ${count(it)}" } ?: cache.first())
                if(look.on("hit")) add(cache.last())
            }
        }
    }
    if (metrics.isEmpty()) return
    val ink = look.ink("stats",MaterialTheme.colorScheme.onSurfaceVariant)
    val statStyle=MaterialTheme.typography.labelSmall.copy(shadow=wallpaperShadow(ink,1f))
    val statInk=if(LocalPanelAppearance.current.hasBackgroundImage) ink else ink.copy(alpha=ink.alpha*.84f)
    // Match the left ink edge of the 20 dp icon inside its 40 dp tap target.
    Layout(modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp).testTag("reply-stats"), content = {
        metrics.forEachIndexed { i, item ->
            if (i > 0) Canvas(Modifier.size(10.dp, 2.dp)) { drawCircle(ink.copy(alpha = 0.48f)) }
            Text(item, color = statInk, style = statStyle,
                fontSize = look.n("statsSize").sp, lineHeight = (look.n("statsSize")+4).sp, softWrap = false)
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
