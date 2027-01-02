package com.afyzfur.afyzhub.ui.chat

import com.afyzfur.afyzhub.ui.theme.*

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.ui.layout.Layout
import com.afyzfur.afyzhub.data.settings.MessageDisplayOptions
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

/** Keep the version switch intact at the right edge, even when it needs its own line. */
@Composable
private fun ReplyControls(content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxWidth().padding(top = LocalLook.current.n("actionsGap").dp).testTag("reply-actions")) { children, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val buttons = children.first().measure(loose)
        val versions = children.getOrNull(1)?.measure(loose)
        val width = constraints.maxWidth
        val wrap = versions != null && buttons.width + versions.width > width
        val versionHeight = versions?.height ?: 0
        val height = if (wrap) buttons.height + versionHeight else maxOf(buttons.height, versionHeight)
        layout(width, height) {
            buttons.placeRelative(0, if (wrap) 0 else (height - buttons.height) / 2)
            if (versions != null) versions.placeRelative(width - versions.width,
                if (wrap) buttons.height else (height - versionHeight) / 2)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReplyActions(message: Message, options: MessageDisplayOptions, busy: Boolean, speech: ReplySpeech,
                          regenerate: (Long) -> Unit, select: (Long) -> Unit, translate: suspend (Long) -> String,
                          more: (Message) -> Unit) {
    val clipboard = LocalClipboardManager.current
    val body = remember(message.content) { message.plainAnswer() }
    val scope = rememberCoroutineScope()
    var result by rememberSaveable(message.id) { mutableStateOf<String?>(null) }
    var visible by rememberSaveable(message.id) { mutableStateOf(false) }
    var translating by remember(message.id) { mutableStateOf(false) }
    var error by remember(message.id) { mutableStateOf<String?>(null) }
    val playing = speech.speaking == message.id
    val colors = MaterialTheme.colorScheme
    val look = LocalLook.current
    val actionColor = look.ink(if(message.isFromUser) "userAction" else "action",colors.onSurfaceVariant)
    var overflow by remember(message.id) { mutableStateOf(false) }
    val hidden = listOf("copy","retry","speech","translate").any { !look.on(it) }
    @Composable fun action(icon: ImageVector, label: String, enabled: Boolean = true, active: Boolean = false, click: () -> Unit) {
        IconButton(onClick = click, enabled = enabled, modifier = Modifier.size(40.dp)) {
            Icon(icon, label, Modifier.size(20.dp), tint = when {
                !enabled -> colors.onSurfaceVariant.copy(alpha = 0.38f)
                active -> colors.primary
                else -> actionColor
            })
        }
    }
    if (message.isFromUser) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp).testTag("reply-actions"), horizontalArrangement = Arrangement.End) {
            action(Icons.Outlined.MoreHoriz, "更多操作", !busy) { more(message) }
        }
        return
    }
    ReplyControls {
        FlowRow(Modifier.testTag("reply-buttons"),horizontalArrangement=Arrangement.spacedBy(look.n("actionGap").dp)) {
            if(look.on("copy") || overflow) action(Icons.Outlined.ContentCopy, "复制正文", body.isNotBlank()) { clipboard.setText(AnnotatedString(body)) }
            if(look.on("retry") || overflow) action(Icons.Outlined.Refresh, "重新生成", !busy && message.parentId != null) { speech.stop(); regenerate(message.id) }
            if(look.on("speech") || overflow) action(if (playing) Icons.Outlined.Stop else Icons.Outlined.VolumeUp, if (playing) "停止朗读" else "朗读", body.isNotBlank(), playing) {
                speech.toggle(message.id, body)
            }
            if(look.on("translate") || overflow) action(Icons.Outlined.Translate, "翻译", !translating && body.isNotBlank(), visible) {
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
            action(Icons.Outlined.MoreHoriz, "更多操作", !busy) {
                if(hidden && !overflow) overflow=true else { overflow=false; more(message) }
            }
            if (overflow) TextButton(onClick={ overflow=false }) { Text("收起") }
        }
        val versions = message.versions
        val index = versions.indexOf(message.id)
        if (versions.size > 1 && index >= 0) {
            Row(Modifier.testTag("reply-versions"), verticalAlignment = Alignment.CenterVertically) {
                action(Icons.Outlined.ChevronLeft, "上一版", !busy && index > 0) { speech.stop(); select(versions[index - 1]) }
                Text("${index + 1}/${versions.size}", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                action(Icons.Outlined.ChevronRight, "下一版", !busy && index < versions.lastIndex) { speech.stop(); select(versions[index + 1]) }
            }
        }
    }
    if (!message.isFailed && options.anyUsageShown) ReplyStats(message, options)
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
