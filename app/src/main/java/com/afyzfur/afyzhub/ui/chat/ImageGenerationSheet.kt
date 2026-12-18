package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.image.*
import com.afyzfur.afyzhub.data.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ImageGenerationSheet(settings: AppSettings, onSave: suspend (ImageGenerationOptions) -> Unit, onDismiss: () -> Unit) {
    val binding = settings.parameterBindingKey to settings.model
    val initial = remember(binding) { settings.imageGeneration }
    var value by remember(binding) { mutableStateOf(initial) }
    var error by remember(binding) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    FloatingPanel(onDismiss = onDismiss, bottom = true, wide = true, tag = "image-generation-settings") {
        val close = LocalDismissFloatingPanel.current
        Column(Modifier.fillMaxWidth().heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text("模型生图设置", style = MaterialTheme.typography.titleMedium)
            Text(settings.model, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            ChoiceRow("生图方式", ImageGenerationMode.entries, value.mode, { it.label }, !saving) { selected ->
                value = ImageGenerationOptions(mode = selected,
                    resolution = if (selected == ImageGenerationMode.SEEDREAM) "2K" else "1K",
                    customPath = value.customPath, customBody = value.customBody, resultPath = value.resultPath,
                    resultBase64 = value.resultBase64)
            }
            val mode = value.resolved(settings.provider, settings.model, settings.baseUrl)
            val description = when (mode) {
                ImageGenerationMode.IMAGES -> "OpenAI 文生图与参考图编辑；尺寸及质量按原生接口限制。"
                ImageGenerationMode.COMPAT -> "只发送 model 和 prompt，省略可选参数；尺寸与质量由服务端决定。当前仅支持文生图。"
                ImageGenerationMode.SILICONFLOW -> "硅基流动 Images API；最多一张参考图，具体尺寸和参考图能力取决于所选模型。"
                ImageGenerationMode.TOGETHER -> "Together Images API；使用服务提供的准确模型 ID，当前仅支持文生图。"
                ImageGenerationMode.SEEDREAM -> "火山方舟 Seedream 同步生图与参考图；默认 2K，支持的尺寸取决于模型版本。"
                ImageGenerationMode.OPENROUTER_IMAGES -> "OpenRouter 专用 Images 接口，适用于图片专用模型及参考图。模型别名请使用完整服务 ID。"
                ImageGenerationMode.OPENROUTER -> "OpenRouter Chat 图片输出；只适用于支持 Chat Completions 的模型，图片专用模型请选择 OpenRouter Images。"
                ImageGenerationMode.GEMINI -> "Gemini 原生图片输出；参考图及 2K/4K 需要对应模型支持。"
                ImageGenerationMode.IMAGEN -> "Google Imagen predict 接口；需要 Google 原生模型 ID，当前仅支持文生图。"
                ImageGenerationMode.RESPONSES -> "Responses image_generation 工具；填写支持该工具的对话模型名，例如 gpt-4.1。"
                ImageGenerationMode.CHAT -> "Chat Completions 返回图片；image_config 是兼容扩展，服务端可能忽略。"
                ImageGenerationMode.WEBUI -> "AUTOMATIC1111 / Forge：地址填服务根路径，模型填 checkpoint 名；可不填 Key，Basic Auth 填用户名:密码。"
                ImageGenerationMode.WAN -> "百炼万相异步文生图；只提交一次生成请求，随后查询同一任务。"
                ImageGenerationMode.CUSTOM -> "自定义同步 JSON POST。请按服务文档设置路径、请求模板与结果路径；不支持自定义异步轮询。"
                else -> "当前按普通对话发送；自动识别常见生图模型和服务主机，其他别名请手动指定方式。"
            }
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp))
            if (mode != null) {
                if (mode != ImageGenerationMode.COMPAT) {
                    val aspects = when (mode) {
                        ImageGenerationMode.IMAGES, ImageGenerationMode.RESPONSES -> listOf("1:1", "3:2", "2:3")
                        ImageGenerationMode.IMAGEN -> listOf("1:1", "16:9", "9:16")
                        ImageGenerationMode.SILICONFLOW -> if (settings.model.substringAfterLast('/').startsWith("FLUX.2", true)) listOf("1:1", "16:9", "9:16") else listOf("1:1", "3:2", "2:3", "16:9", "9:16")
                        else -> listOf("1:1", "3:2", "2:3", "16:9", "9:16")
                    }
                    ChoiceRow("图片比例", aspects, value.aspect, { it }, !saving) { value = value.copy(aspect = it) }
                }
                if (mode in listOf(ImageGenerationMode.GEMINI, ImageGenerationMode.CHAT, ImageGenerationMode.OPENROUTER, ImageGenerationMode.OPENROUTER_IMAGES, ImageGenerationMode.SEEDREAM)) {
                    val resolutions = if (mode == ImageGenerationMode.SEEDREAM) listOf("2K", "4K") else listOf("1K", "2K", "4K")
                    ChoiceRow("分辨率", resolutions, if (mode == ImageGenerationMode.SEEDREAM && value.resolution == "1K") "2K" else value.resolution, { it }, !saving) { value = value.copy(resolution = it) }
                }
                if (mode in listOf(ImageGenerationMode.IMAGES, ImageGenerationMode.RESPONSES)) {
                    ChoiceRow("质量", listOf("auto", "low", "medium", "high"), value.quality,
                        { when (it) { "auto" -> "自动"; "low" -> "低"; "medium" -> "中"; else -> "高" } }, !saving) { value = value.copy(quality = it) }
                }
                if ((mode == ImageGenerationMode.IMAGES && !settings.model.contains("dall-e-3", true)) ||
                    mode in listOf(ImageGenerationMode.TOGETHER, ImageGenerationMode.IMAGEN, ImageGenerationMode.WEBUI)) {
                    ChoiceRow("生成数量", listOf(1, 2, 3, 4), value.count, { "$it 张" }, !saving) { value = value.copy(count = it) }
                }
                if (mode == ImageGenerationMode.CUSTOM) {
                    OutlinedTextField(value.customPath, { value = value.copy(customPath = it) }, label = { Text("相对接口路径") }, singleLine = true, enabled = !saving, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value.customBody, { value = value.copy(customBody = it) }, label = { Text("JSON 请求模板") }, enabled = !saving, minLines = 3, maxLines = 7, modifier = Modifier.fillMaxWidth())
                    Text("占位符须作为完整字符串值：{{prompt}}、{{model}}、{{width}}、{{height}}、{{aspect}}；参考图用 {{image}}（data URI）或 {{base64}}。宽高会替换为数值。", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value.resultPath, { value = value.copy(resultPath = it) }, label = { Text("图片结果路径，如 data.*.url") }, singleLine = true, enabled = !saving, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("结果是裸 Base64", Modifier.weight(1f))
                        Switch(checked = value.resultBase64, enabled = !saving, onCheckedChange = { value = value.copy(resultBase64 = it) })
                    }
                }
                if (mode == ImageGenerationMode.OPENROUTER) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("仅请求图片输出", Modifier.weight(1f))
                        Switch(checked = value.imageOnly, enabled = !saving, onCheckedChange = { value = value.copy(imageOnly = it) })
                    }
                }
                Text("结果保存到对话，可放大、另存和分享。停止或超时不会自动重新提交；服务端可能仍计费，请先查任务记录。",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(enabled = !saving, modifier = Modifier.fillMaxWidth(), onClick = {
                saving = true; error = null
                scope.launch {
                    try { onSave(value); close() }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { error = e.message ?: "保存失败，请重试" }
                    finally { saving = false }
                }
            }) { Text(if (saving) "正在保存…" else "保存到当前模型") }
        }
    }
}

@Composable
private fun <T> ChoiceRow(title: String, values: List<T>, selected: T, label: (T) -> String, enabled: Boolean, onSelect: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { item -> FilterChip(selected = selected == item, enabled = enabled,
            onClick = { onSelect(item) }, label = { Text(label(item)) }) }
    }
}