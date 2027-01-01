package com.afyzfur.afyzhub.ui.chat

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.ui.layout.Layout
import com.afyzfur.afyzhub.data.settings.MessageDisplayOptions
import com.afyzfur.afyzhub.data.settings.MetadataStyle
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.image.ChatImages
import com.afyzfur.afyzhub.domain.model.*
import com.afyzfur.afyzhub.ui.components.MarkdownText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

internal fun Message.plainAnswer() = if (isFromUser) ChatImages.text(content) else
    ChatImages.text(joinAnswerBlocks(parseContentBlocks(content)))

internal class ReplySpeech(private val context: Context) {
    var speaking by mutableStateOf<Long?>(null)
        private set
    private var engine: TextToSpeech? = null
    private val main = Handler(Looper.getMainLooper())
    private var session = 0L

    fun stop() {
        session++
        speaking = null
        engine?.stop()
        engine?.shutdown()
        engine = null
    }

    fun toggle(id: Long, body: String) {
        val wasPlaying = speaking == id
        stop()
        if (wasPlaying) return
        val text = body.replace(Regex("!?\\[([^]]*)]\\([^)]+\\)"), "$1")
            .replace(Regex("(?m)^#+\\s*|[*`~_]|^>\\s*"), "").trim()
        if (text.isEmpty()) return
        speaking = id
        val token = session
        fun finish(error: Boolean) {
            main.post {
                if (token == session) {
                    stop()
                    if (error) Toast.makeText(context, "无法朗读，请检查系统语音引擎和语言包", Toast.LENGTH_LONG).show()
                }
            }
        }
        try {
            engine = TextToSpeech(context) { status -> main.post {
                if (session != token) return@post
                val tts = engine
                val language = if (text.any { it in '一'..'龥' }) Locale.SIMPLIFIED_CHINESE else Locale.ENGLISH
                if (tts == null || status != TextToSpeech.SUCCESS || tts.setLanguage(language) < 0) {
                    finish(true)
                    return@post
                }
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String) = Unit
                    override fun onDone(utteranceId: String) { if (utteranceId == "end") finish(false) }
                    override fun onError(utteranceId: String) = finish(true)
                })
                var start = 0
                while (start < text.length) {
                    var end = minOf(text.length, start + TextToSpeech.getMaxSpeechInputLength() - 1)
                    if (text[end - 1].isHighSurrogate()) end--
                    val result = tts.speak(text.substring(start, end), TextToSpeech.QUEUE_ADD, null,
                        if (end == text.length) "end" else start.toString())
                    if (result == TextToSpeech.ERROR) { finish(true); break }
                    start = end
                }
            } }
        } catch (_: RuntimeException) { finish(true) }
    }
}

private fun compactCount(n: Int) = if (n < 1000) n.toString() else String.format(Locale.ROOT, "%.1fk", n / 1000.0)

internal fun cacheReadings(cached: Int?, input: Int?): List<String> {
    if (cached == null || cached < 0) return listOf("缓存 —", "命中 —")
    val rate = if (input != null && input > 0 && cached <= input) "${(cached * 100L + input / 2) / input}%" else "—"
    return listOf("缓存 ${compactCount(cached)}", "命中 $rate")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReplyStats(message: Message, options: MessageDisplayOptions, opacity: Float, wallpaper: Boolean) {
    val metrics = remember(message, options) {
        buildList {
            if (options.showTokenUsage) {
                message.promptTokens?.takeIf { it >= 0 }?.let { add("↑${compactCount(it)}") }
                message.completionTokens?.takeIf { it >= 0 }?.let { add("↓${compactCount(it)}") }
            }
            if (options.showSpeed) message.tokensPerSecond?.let { add(String.format(Locale.ROOT, "%.1f tok/s", it)) }
            if (options.showLatency) message.latencyMs?.takeIf { it >= 0 }?.let { add(formatReplyLatency(it)) }
        }
    }
    if (metrics.isEmpty() && !options.showTokenUsage) return
    val combined = options.metadataStyle == MetadataStyle.COMBINED
    val colors = MaterialTheme.colorScheme
    val plate = if (wallpaper || combined) Modifier.background(
        colors.surfaceContainerHigh.copy(alpha = opacity.coerceIn(0f, 1f) * (if (wallpaper) 1f else 0.55f)),
        AppShapeTokens.InputField
    ).padding(horizontal = 8.dp, vertical = if (combined) 4.dp else 2.dp) else Modifier
    // Each reading is a whole child: only break between readings, even at larger font scales.
    @Composable fun line(items: List<String>) {
        FlowRow(modifier = if (combined) Modifier else plate,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            items.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant) }
        }
    }
    Column(Modifier.testTag("reply-stats").then(if (combined) plate else Modifier),
        horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (metrics.isNotEmpty()) line(metrics)
        if (options.showTokenUsage) line(remember(message.cachedTokens, message.promptTokens) {
            cacheReadings(message.cachedTokens, message.promptTokens)
        })
    }
}

/** Measure each group against the full row first. A narrow remainder must not squeeze a group. */
@Composable
private fun ReplyFooter(content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxWidth().padding(top = 4.dp).testTag("reply-actions")) { children, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val buttons = children[0].measure(loose)
        val versions = children[1].measure(loose)
        val stats = children[2].measure(loose)
        val width = constraints.maxWidth
        val gap = 8.dp.roundToPx()
        val wrapVersion = buttons.width + versions.width > width
        val controlsWidth = buttons.width + versions.width
        val controlsHeight = if (wrapVersion) buttons.height + versions.height else maxOf(buttons.height, versions.height)
        val wrapStats = stats.width > 0 && (wrapVersion || controlsWidth + gap + stats.width > width)
        val height = if (wrapStats) controlsHeight + stats.height else maxOf(controlsHeight, stats.height)
        layout(width, height) {
            val rowHeight = if (wrapStats) controlsHeight else height
            buttons.placeRelative(0, if (wrapVersion) 0 else (rowHeight - buttons.height) / 2)
            versions.placeRelative(if (wrapStats || stats.width == 0) width - versions.width else buttons.width,
                if (wrapVersion) buttons.height else (rowHeight - versions.height) / 2)
            stats.placeRelative(width - stats.width, if (wrapStats) controlsHeight else (height - stats.height) / 2)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReplyActions(message: Message, options: MessageDisplayOptions, busy: Boolean, speech: ReplySpeech,
                          regenerate: (Long) -> Unit, select: (Long) -> Unit, translate: suspend (Long) -> String,
                          more: (Message) -> Unit, infoOpacity: Float = 1f, wallpaper: Boolean = false) {
    val clipboard = LocalClipboardManager.current
    val body = remember(message.content) { message.plainAnswer() }
    val scope = rememberCoroutineScope()
    var result by rememberSaveable(message.id) { mutableStateOf<String?>(null) }
    var visible by rememberSaveable(message.id) { mutableStateOf(false) }
    var translating by remember(message.id) { mutableStateOf(false) }
    var error by remember(message.id) { mutableStateOf<String?>(null) }
    val playing = speech.speaking == message.id
    val colors = MaterialTheme.colorScheme
    @Composable fun action(icon: ImageVector, label: String, enabled: Boolean = true, active: Boolean = false, click: () -> Unit) {
        IconButton(onClick = click, enabled = enabled, modifier = Modifier.size(40.dp)) {
            Icon(icon, label, Modifier.size(20.dp), tint = when {
                !enabled -> colors.onSurfaceVariant.copy(alpha = 0.38f)
                active -> colors.primary
                else -> colors.onSurfaceVariant
            })
        }
    }
    if (message.isFromUser) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp).testTag("reply-actions"), horizontalArrangement = Arrangement.End) {
            action(Icons.Outlined.MoreHoriz, "更多操作", !busy) { more(message) }
        }
        return
    }
    ReplyFooter {
        FlowRow(Modifier.testTag("reply-buttons")) {
            action(Icons.Outlined.ContentCopy, "复制正文", body.isNotBlank()) { clipboard.setText(AnnotatedString(body)) }
            action(Icons.Outlined.Refresh, "重新生成", !busy && message.parentId != null) { speech.stop(); regenerate(message.id) }
            action(if (playing) Icons.Outlined.Stop else Icons.Outlined.VolumeUp, if (playing) "停止朗读" else "朗读", body.isNotBlank(), playing) {
                speech.toggle(message.id, body)
            }
            action(Icons.Outlined.Translate, "翻译", !translating && body.isNotBlank(), visible) {
                if (result != null) visible = !visible else {
                    error = null
                    translating = true
                    scope.launch {
                        try { result = translate(message.id); visible = true }
                        catch (e: CancellationException) { throw e }
                        catch (e: Exception) { error = e.message ?: "翻译失败，请重试" }
                        finally { translating = false }
                    }
                }
            }
            action(Icons.Outlined.MoreHoriz, "更多操作", !busy) { more(message) }
        }
        val versions = message.versions
        val index = versions.indexOf(message.id)
        Row(Modifier.testTag("reply-versions"), verticalAlignment = Alignment.CenterVertically) {
            if (versions.size > 1 && index >= 0) {
                action(Icons.Outlined.ChevronLeft, "上一版", !busy && index > 0) { speech.stop(); select(versions[index - 1]) }
                Text("${index + 1}/${versions.size}", style = MaterialTheme.typography.labelMedium)
                action(Icons.Outlined.ChevronRight, "下一版", !busy && index < versions.lastIndex) { speech.stop(); select(versions[index + 1]) }
            }
        }
        Box {
            if (!message.isFailed && options.anyUsageShown) ReplyStats(message, options, infoOpacity, wallpaper)
        }
    }
    if (translating) LinearProgressIndicator(Modifier.fillMaxWidth())
    error?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }
    if (visible && result != null) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("翻译结果", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = { visible = false }) { Text("收起") }
        }
        SelectionContainer { MarkdownText(result.orEmpty(), colors.onSurface) }
    }
}
