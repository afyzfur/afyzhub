package com.afyzfur.afyzhub.ui.settings

import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.afyzhub.chat.R
import com.afyzfur.afyzhub.domain.model.ApiProfile
import com.afyzfur.afyzhub.domain.model.PromptGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** The enclosing editor is keyed by API and preset ID; previews never follow the chat selection. */
@Composable
fun PromptOptimizationSettings(profile: ApiProfile, preset: PromptGroup, viewModel: ApiProfilesViewModel) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var job by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableStateOf(emptyMap<String, String>()) }
    var seconds by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(running) {
        if (running) {
            val started = android.os.SystemClock.elapsedRealtime()
            while (true) {
                kotlinx.coroutines.delay(1000)
                seconds = ((android.os.SystemClock.elapsedRealtime() - started) / 1000).toInt()
            }
        }
    }
    var direction by remember { mutableStateOf("") }
    var original by remember { mutableStateOf<PromptGroup?>(null) }
    var preview by remember { mutableStateOf<PromptGroup?>(null) }
    var undo by remember { mutableStateOf<Pair<PromptGroup, PromptGroup>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    fun close() {
        job?.cancel()
        job = null
        running = false
        original = null
        preview = null
        error = null
    }
    Column(horizontalAlignment = Alignment.End) {
        FilledTonalButton(onClick = {
            original = viewModel.promptSnapshot(profile.id, preset)
            focus.clearFocus(force = true)
            error = null
        }, enabled = !running, shape = MaterialTheme.shapes.small, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
            Icon(Icons.Default.AutoAwesome, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.prompt_preset_ai))
        }
        undo?.let { pair ->
            TextButton(enabled = !running, onClick = {
                focus.clearFocus(force = true)
                running = true
                scope.launch {
                    try {
                        if (viewModel.applyOptimization(profile.id, pair.second, pair.first)) undo = null
                        else error = "预设已修改，无法直接撤销。"
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = "撤销失败，请重试。" }
                    finally { running = false }
                }
            }) { Text(stringResource(R.string.prompt_preset_undo)) }
        }
    }
    val source = original
    if (source == null) {
        error?.let { message ->
            AlertDialog(onDismissRequest = { error = null }, title = { Text("提示词未更改") },
                text = { Text(message) }, confirmButton = { TextButton(onClick = { error = null }) { Text("知道了") } })
        }
        return
    }
    val fromIdea = source.role.isBlank() && source.chat.isBlank() && source.opening.isBlank()
    val candidate = preview
    val saving = running && candidate != null
    Dialog(onDismissRequest = { if (!saving) close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.imePadding().padding(16.dp).widthIn(max = 520.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Icon(Icons.Default.AutoAwesome, null, Modifier.padding(11.dp).size(22.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(when {
                            running && !saving -> "AI 智能扩写"
                            candidate != null -> "预览与调整"
                            fromIdea -> "一句话生成预设"
                            else -> "AI 扩写与优化"
                        }, style = MaterialTheme.typography.titleLarge)
                        Text("${profile.displayName} · ${profile.effectiveModel}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                val dialogFocus = LocalFocusManager.current
                val generating = running && !saving
                val contentScroll = rememberScrollState()
                var follow by remember(generating) { mutableStateOf(true) }
                val dragging by contentScroll.interactionSource.collectIsDraggedAsState()
                LaunchedEffect(generating, candidate != null) { contentScroll.scrollTo(0) }
                if (generating) {
                    LaunchedEffect(dragging, contentScroll.isScrollInProgress) {
                        if (dragging) follow = false
                        else if (!contentScroll.isScrollInProgress && !contentScroll.canScrollForward) follow = true
                    }
                    LaunchedEffect(contentScroll.maxValue, follow) {
                        if (follow && !dragging && contentScroll.maxValue != Int.MAX_VALUE) {
                            contentScroll.animateScrollTo(contentScroll.maxValue, tween(140))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (progress.isEmpty()) "等待模型响应…" else "正在扩写…",
                            Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text("${seconds} 秒", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                Column(Modifier.weight(1f, fill = false)
                    .heightIn(min = if (generating) 120.dp else 0.dp)
                    .verticalScroll(contentScroll),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (generating) {
                        progress.forEach { (key, text) ->
                            val title = when (key) {
                                "role" -> "角色设定"
                                "chat" -> "聊天规则"
                                else -> "开场白"
                            }
                            ProgressSection(title, text, key == progress.keys.last())
                        }
                    } else if (candidate == null) {
                        OutlinedTextField(value = direction, onValueChange = { direction = it },
                            label = { Text(if (fromIdea) "你的想法" else "补充要求（可选）") },
                            placeholder = { Text(if (fromIdea) "例如：耐心的英语口语陪练" else "例如：多举例，少用术语") },
                            minLines = if (fromIdea) 2 else 1, maxLines = 4, shape = MaterialTheme.shapes.small,
                            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth())
                        Text("仅发送预设文本与要求，不含聊天记录，使用 API 额度。",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        if (fromIdea || source.role.isNotBlank() || source.chat.isNotBlank()) {
                            PreviewField("角色设定", candidate.role, !saving) { preview = candidate.copy(role = it) }
                            PreviewField("聊天规则", candidate.chat, !saving) { preview = candidate.copy(chat = it) }
                        }
                        if (source.opening.isNotBlank()) {
                            PreviewField("开场白", candidate.opening, !saving) { preview = candidate.copy(opening = it) }
                        }
                    }
                    if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                    error?.let { message ->
                        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    if (generating) {
                        val count = progress.values.sumOf { it.codePointCount(0, it.length) }
                        Text("已生成 $count 字", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FilledTonalButton(onClick = ::close, shape = MaterialTheme.shapes.small) { Text("停止生成") }
                        return@Row
                    }
                    TextButton(onClick = ::close, enabled = !saving) { Text("取消") }
                    Spacer(Modifier.width(8.dp))
                    Button(shape = MaterialTheme.shapes.small, enabled = !running && (!fromIdea || direction.isNotBlank()), onClick = {
                        dialogFocus.clearFocus(force = true)
                        progress = emptyMap()
                        seconds = 0
                        running = true
                        error = null
                        job = scope.launch {
                            try {
                                if (candidate == null) {
                                    preview = viewModel.optimizePrompt(profile, source, direction) { progress = it }
                                } else if (viewModel.applyOptimization(profile.id, source, candidate)) {
                                    undo = source to candidate
                                    direction = ""
                                    job = null
                                    close()
                                } else error = "原文已修改或删除，请取消后重新生成。"
                            } catch (_: TimeoutCancellationException) { error = "生成超时，原文未改动，请重试。" }
                            catch (e: CancellationException) { throw e }
                            catch (e: IllegalArgumentException) { error = e.message ?: "请检查输入或模型返回的内容。" }
                            catch (_: Exception) { error = if (candidate == null) "生成失败，请检查模型、网络和额度。" else "保存失败，请重试。" }
                            finally { if (isActive) running = false }
                        }
                    }) { Text(when {
                        saving -> "保存中…"
                        candidate != null -> "应用到此预设"
                        error != null -> "重新生成"
                        else -> "生成预览"
                    }) }
                }
            }
        }
    }
}

@Composable
private fun ProgressSection(title: String, text: String, active: Boolean) {
    val colors = MaterialTheme.colorScheme
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = colors.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface,
            onTextLayout = { layout = it },
            modifier = Modifier.fillMaxWidth().drawWithContent {
                drawContent()
                // 光标只参与绘制，不混入正文、字数或无障碍朗读。
                val current = layout
                if (active && current != null && current.layoutInput.text.text == text) {
                    val caret = current.getCursorRect(text.length)
                    val width = 2.dp.toPx()
                    drawRect(colors.primary, Offset(caret.left.coerceAtMost(size.width - width), caret.top),
                        Size(width, caret.height))
                }
            })
    }
}

@Composable
private fun PreviewField(label: String, value: String, enabled: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, shape = MaterialTheme.shapes.small,
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
        minLines = 2, maxLines = 8, modifier = Modifier.fillMaxWidth(), enabled = enabled)
}
