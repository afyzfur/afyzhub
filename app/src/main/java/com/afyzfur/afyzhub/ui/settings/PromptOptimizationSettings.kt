package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.domain.model.ApiProfile
import com.afyzfur.afyzhub.domain.model.PromptGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Must be keyed by profile + prompt ID so leaving/switching cancels the request and clears previews. */
@Composable
fun PromptOptimizationSettings(profile: ApiProfile, viewModel: ApiProfilesViewModel) {
    val scope = rememberCoroutineScope()
    var show by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var direction by remember { mutableStateOf("") }
    var original by remember { mutableStateOf<PromptGroup?>(null) }
    var preview by remember { mutableStateOf<PromptGroup?>(null) }
    var undo by remember { mutableStateOf<Pair<PromptGroup, PromptGroup>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    fun close() {
        job?.cancel()
        running = false
        show = false
        preview = null
        error = null
    }
    SettingsCategoryTitle("AI 自动优化")
    SettingsGroup {
        SettingsActionItem(Icons.Default.AutoFixHigh, "自动优化提示词",
            "调用此 API 配置的模型润色，先预览再应用，不改聊天记录") {
            show = true
            error = null
        }
        if (undo != null) {
            SettingsItemDivider()
            SettingsActionItem(Icons.Default.AutoFixHigh, "撤销上次优化", "仅恢复当前预设的文字，保留注入方式等设置") {
                val pair = undo ?: return@SettingsActionItem
                scope.launch {
                    try {
                        if (viewModel.applyOptimization(profile.id, pair.second, pair.first)) undo = null
                        else error = "提示词已被修改，无法直接撤销，请保留当前内容或手动编辑"
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = "保存失败，原提示词未改动，请重试" }
                }
            }
        }
    }
    if (show) AlertDialog(
        onDismissRequest = { close() },
        title = { Text(if (preview == null) "自动优化提示词" else "预览优化结果") },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (preview == null) {
                    Text("使用 ${profile.displayName} · ${profile.effectiveModel}。将发送当前预设的角色、开场白和聊天规则，可能消耗 API 额度；不发送聊天历史，未经确认不会覆盖原文。")
                    OutlinedTextField(value = direction, onValueChange = { direction = it },
                        label = { Text("优化方向（可选）") },
                        placeholder = { Text("例如：更像自然聊天，保留角色个性，少用套话") },
                        enabled = !running, modifier = Modifier.fillMaxWidth())
                    if (running) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("正在润色，可随时取消…")
                    }
                } else {
                    Text("确认前可以继续编辑。只替换当前预设的三项文字，不改名称、注入方式或自然表达开关。")
                    val candidate = checkNotNull(preview)
                    OutlinedTextField(candidate.role, { preview = candidate.copy(role = it) },
                        label = { Text("角色设定") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(candidate.opening, { preview = candidate.copy(opening = it) },
                        label = { Text("开场白") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(candidate.chat, { preview = candidate.copy(chat = it) },
                        label = { Text("聊天规则") }, modifier = Modifier.fillMaxWidth())
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !running, onClick = {
                error = null
                if (preview == null) {
                    val source = viewModel.promptSnapshot(profile.id, profile.activePrompt)
                    original = source
                    running = true
                    job = scope.launch {
                        try { preview = viewModel.optimizePrompt(profile, source, direction) }
                        catch (_: TimeoutCancellationException) { error = "优化超时，原提示词未改动，请重试" }
                        catch (e: CancellationException) { throw e }
                        catch (e: IllegalArgumentException) { error = e.message ?: "输入或模型返回内容无效" }
                        catch (_: Exception) { error = "优化失败，原提示词未改动。请检查模型、网络和额度后重试。" }
                        finally { running = false }
                    }
                } else {
                    val source = original ?: return@TextButton
                    val result = preview ?: return@TextButton
                    running = true
                    job = scope.launch {
                        try {
                            if (viewModel.applyOptimization(profile.id, source, result)) {
                                undo = source to result
                                job = null
                                close()
                            } else error = "当前预设已修改或删除。为避免覆盖新内容，请取消后重新优化。"
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { error = "保存失败，原提示词未改动，请重试" }
                        finally { running = false }
                    }
                }
            }) { Text(if (preview == null) "开始优化" else "应用到当前预设") }
        },
        dismissButton = { TextButton(onClick = { close() }) { Text(if (running) "取消优化" else "取消") } }
    )
    if (!show && error != null) AlertDialog(onDismissRequest = { error = null },
        title = { Text("提示词未更改") }, text = { Text(error.orEmpty()) },
        confirmButton = { TextButton(onClick = { error = null }) { Text("知道了") } })
}
