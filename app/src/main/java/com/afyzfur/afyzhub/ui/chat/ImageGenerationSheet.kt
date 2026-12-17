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
            ChoiceRow("生图方式", ImageGenerationMode.entries, value.mode, { it.label }, !saving) {
                value = ImageGenerationOptions(mode = it)
            }
            val mode = value.resolved(settings.provider, settings.model)
            val description = when (mode) {
                ImageGenerationMode.IMAGES -> "文生图使用图片生成接口；附加参考图时使用编辑接口。"
                ImageGenerationMode.GEMINI -> "需要支持图片输出的 Gemini 模型；2K/4K 取决于模型和服务。"
                ImageGenerationMode.RESPONSES -> "选择支持 image_generation 工具的对话模型，例如 gpt-4.1；不要将图片模型名填为工具调用模型。"
                ImageGenerationMode.CHAT -> "供通过聊天接口返回图片的中转站使用，比例和分辨率为兼容扩展，服务端可能忽略。"
                else -> "当前按普通对话发送。自动识别 GPT Image、DALL·E 和 Gemini 图片模型；其他别名请手动指定。"
            }
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp))
            if (mode != null) {
                ChoiceRow("图片比例", if (mode in listOf(ImageGenerationMode.IMAGES, ImageGenerationMode.RESPONSES)) listOf("1:1", "3:2", "2:3") else listOf("1:1", "3:2", "2:3", "16:9", "9:16"), value.aspect, { it }, !saving) { value = value.copy(aspect = it) }
                if (mode in listOf(ImageGenerationMode.GEMINI, ImageGenerationMode.CHAT)) {
                    ChoiceRow("分辨率", listOf("1K", "2K", "4K"), value.resolution, { it }, !saving) { value = value.copy(resolution = it) }
                }
                if (mode in listOf(ImageGenerationMode.IMAGES, ImageGenerationMode.RESPONSES)) {
                    ChoiceRow("质量", listOf("auto", "low", "medium", "high"), value.quality,
                        { when (it) { "auto" -> "自动"; "low" -> "低"; "medium" -> "中"; else -> "高" } }, !saving) { value = value.copy(quality = it) }
                }
                if (mode == ImageGenerationMode.IMAGES && !settings.model.contains("dall-e-3", true)) {
                    ChoiceRow("生成数量", listOf(1, 2, 3, 4), value.count, { "$it 张" }, !saving) { value = value.copy(count = it) }
                }
                Text("结果自动保存到对话；点击图片可放大、另存和分享。停止或超时不会自动重试，服务端可能仍会计费。",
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