package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.ui.components.keepEditorVisible
import kotlinx.coroutines.launch
import org.koin.java.KoinJavaComponent

@Composable
fun ModelParametersScreen(onNavigateBack: () -> Unit) {
    val repository = remember { KoinJavaComponent.get<SettingsRepository>(SettingsRepository::class.java) }
    val settings by remember(repository) { repository.settingsFlow }.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    fun save(action: suspend () -> Unit) {
        if (saving) return
        saving = true
        scope.launch {
            try { action(); error = null }
            catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                error = e.message ?: "保存失败，请重试"
            } finally { saving = false }
        }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            SettingsPageHeader(title = "模型与参数配置", onNavigateBack = onNavigateBack)
            val current = settings
            if (current == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                ModelParametersContent(
                    parameters = current.generationParameters, provider = current.provider,
                    enabled = !saving, error = error,
                    onSetParameter = { key, value -> save { repository.setGenerationParameter(key, value) } },
                    onSetCustom = { enabled, raw -> save { repository.setCustomGenerationParameters(enabled, raw) } },
                    onReset = { save { repository.resetGenerationParameters() } }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModelParametersContent(
    parameters: GenerationParameters, provider: AiProvider, enabled: Boolean = true, error: String? = null,
    onSetParameter: (String, Double?) -> Unit,
    onSetCustom: (Boolean, String) -> Unit,
    onReset: () -> Unit
) {
    var category by rememberSaveable { mutableIntStateOf(0) }
    var confirmReset by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Text("模型参数设置", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
        Text(
            "参数默认关闭，关闭时使用模型默认值。以下设置对所有配置组生效，服务端仍可能限制支持范围。当前协议：${provider.displayName}",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp)
        )
        ScrollableTabRow(selectedTabIndex = category, edgePadding = 0.dp) {
            listOf("生成参数", "创造性参数", "重复控制", "自定义参数").forEachIndexed { index, title ->
                Tab(selected = category == index, onClick = { category = index }, text = { Text(title) })
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp)) }
        Spacer(Modifier.height(16.dp))
        if (category == 3) {
            CustomParametersEditor(parameters, provider, enabled, onSetCustom)
        } else {
            GenerationParameter.entries.filter { it.category == category }.forEach { spec ->
                ParameterEditor(spec, parameters.values[spec.apiName], provider, enabled, onSetParameter)
                Spacer(Modifier.height(12.dp))
            }
        }
        TextButton(onClick = { confirmReset = true }, enabled = enabled, modifier = Modifier.align(Alignment.End)) { Text("重置所有参数") }
        Spacer(Modifier.height(24.dp))
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false }, title = { Text("重置模型参数？") },
        text = { Text("关闭全部可选参数，并清空自定义参数。连接配置和思考设置保持原值。") },
        confirmButton = { TextButton(onClick = { onReset(); confirmReset = false }) { Text("重置") } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("取消") } }
    )
}

@Composable
private fun ParameterEditor(
    spec: GenerationParameter, value: Double?, provider: AiProvider, enabled: Boolean,
    onSetParameter: (String, Double?) -> Unit
) {
    var expanded by rememberSaveable(spec.apiName) { mutableStateOf(false) }
    var text by rememberSaveable(spec.apiName, value) { mutableStateOf((value ?: spec.initial).let { if (spec.integer) it.toLong().toString() else it.toString() }) }
    val number = text.toDoubleOrNull()
    val max = if (provider == AiProvider.ANTHROPIC && spec == GenerationParameter.TEMPERATURE) 1.0 else spec.maximum
    val valid = number != null && number.isFinite() && number >= spec.minimum && number <= max && (!spec.integer || number % 1.0 == 0.0)
    val supported = spec.supported(provider)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(spec.title, style = MaterialTheme.typography.titleMedium)
                    Text(spec.apiName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = value != null,
                    onCheckedChange = { onSetParameter(spec.apiName, if (it) (if (valid) number else spec.initial.coerceAtMost(max)) else null) },
                    enabled = enabled && supported, modifier = Modifier.testTag("parameter-switch-${spec.apiName}")
                )
            }
            Text(spec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!supported) Text("当前协议不发送此参数，已保存的值会保留。", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起" else "设置数值${value?.let { " · $it" }.orEmpty()}") }
            if (expanded) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, singleLine = true,
                    label = { Text("${spec.minimum} ～ $max") }, isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = if (spec.integer) KeyboardType.Number else KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("parameter-value-${spec.apiName}").keepEditorVisible()
                )
                if (!valid) Text("请输入范围内的${if (spec.integer) "整数" else "数值"}", color = MaterialTheme.colorScheme.error)
                Button(
                    onClick = { if (number != null) onSetParameter(spec.apiName, number) },
                    enabled = enabled && supported && valid, modifier = Modifier.align(Alignment.End)
                ) { Text("保存并启用") }
            }
        }
    }
}

@Composable
private fun CustomParametersEditor(parameters: GenerationParameters, provider: AiProvider, enabled: Boolean, onSetCustom: (Boolean, String) -> Unit) {
    var text by rememberSaveable(parameters.customJson) { mutableStateOf(parameters.customJson) }
    val problem = remember(text) { validateCustomParameters(text) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("自定义参数", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(checked = parameters.customEnabled, onCheckedChange = { onSetCustom(it, parameters.customJson) }, enabled = enabled)
            }
            Text(if (provider == AiProvider.GEMINI) "JSON 对象会合并到 generationConfig。" else "JSON 对象会合并到请求体顶层。")
            Text("例如 {\"seed\": 42}。模型、消息、思考及专用参数由各自设置管理。", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = text, onValueChange = { text = it }, label = { Text("JSON 对象") },
                minLines = 4, isError = problem != null,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).keepEditorVisible().testTag("custom-parameters-json")
            )
            problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = { onSetCustom(true, text) }, enabled = enabled && problem == null, modifier = Modifier.align(Alignment.End)) { Text("保存并启用") }
        }
    }
}
