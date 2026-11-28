package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Refresh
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
import org.koin.androidx.compose.koinViewModel

private val parameterCategoryTitles = listOf("生成参数", "创造性参数", "重复控制", "自定义参数")

@Composable
fun ModelParametersScreen(
    onNavigateBack: () -> Unit,
    onOpenCategory: (Int) -> Unit = {},
    category: Int? = null,
    viewModel: ModelParametersViewModel = koinViewModel()
) {
    val parameters by viewModel.parameters.collectAsState()
    val groups by viewModel.groups.collectAsState()
    val selectedId by viewModel.selectedGroup.collectAsState()
    val binding by viewModel.bindingKey.collectAsState()
    val profile by viewModel.profileLabel.collectAsState()
    val provider by viewModel.provider.collectAsState()
    val errors by viewModel.errors.collectAsState()
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            SettingsPageHeader(category?.let { parameterCategoryTitles[it] } ?: "模型与参数配置", onNavigateBack)
            val current = parameters
            if (current == null && groups.groups.isEmpty() && selectedId.isEmpty()) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ParameterGroupControls(groups, selectedId, binding, profile, viewModel)
                }
            } else key(selectedId) { ModelParametersContent(
                parameters = current ?: GenerationParameters(), provider = provider, category = category, errors = errors,
                onOpenCategory = onOpenCategory, onSetParameter = viewModel::setParameter,
                onSetCustom = viewModel::setCustom, onSetUnit = viewModel::setUnit, onReset = viewModel::reset,
                groupName = groups.groups.firstOrNull { it.id == selectedId }?.name.orEmpty(),
                groupControls = if (category == null) { { ParameterGroupControls(groups, selectedId, binding, profile, viewModel) } } else null
            ) }
        }
    }
}

@Composable
internal fun ModelParametersContent(
    parameters: GenerationParameters, provider: AiProvider,
    category: Int? = null, errors: Map<String, String> = emptyMap(),
    onOpenCategory: (Int) -> Unit = {},
    onSetParameter: (String, Double?) -> Unit,
    onSetCustom: (Boolean, String) -> Unit,
    onSetUnit: (TokenUnit) -> Unit = {},
    onReset: () -> Unit,
    groupName: String = "",
    groupControls: (@Composable () -> Unit)? = null
) {
    var confirmReset by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (category == null) {
            SettingsIntroCard(
                title = "让回复更合心意",
                body = "按需调整生成长度、采样与重复控制。每个分组独立保存，仅影响绑定它的 API 配置。",
                icon = Icons.Default.Tune, accent = SettingsIntroAccent.SECONDARY
            )
            groupControls?.invoke()
            SettingsCategoryTitle("参数设置")
            SettingsGroup {
                parameterCategoryTitles.forEachIndexed { index, title ->
                    if (index > 0) SettingsItemDivider()
                    SettingsNavItem(
                        icon = Icons.Default.Tune, title = title,
                        subtitle = parameters.summary(index), onClick = { onOpenCategory(index) }
                    )
                }
            }
            SettingsCategoryTitle("管理")
            SettingsGroup {
                SettingsActionItem(Icons.Default.Refresh, "重置本组参数", "仅清空当前分组的参数") { confirmReset = true }
            }
        } else {
            Text(
                "${groupName.ifBlank { "参数分组" }} · 当前协议：${provider.displayName}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp)
            )
            if (category == 3) CustomParametersEditor(parameters, provider, errors["custom"], onSetCustom)
            else GenerationParameter.entries.filter { it.category == category }.forEach { spec ->
                key(spec.apiName) {
                    SettingsCategoryTitle(spec.title)
                    SettingsGroup {
                        ParameterEditor(
                            spec, parameters.values[spec.apiName], parameters.savedValues[spec.apiName],
                            parameters.tokenUnit, provider, errors[spec.apiName], onSetParameter, onSetUnit
                        )
                    }
                }
            }
        }
        errors["reset"]?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(20.dp)) }
        Spacer(Modifier.height(28.dp))
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false }, title = { Text("重置模型参数？") },
        text = { Text("关闭全部可选参数，并清空已设数值和自定义参数。") },
        confirmButton = { TextButton(onClick = { onReset(); confirmReset = false }) { Text("重置") } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("取消") } }
    )
}

@Composable
private fun ParameterEditor(
    spec: GenerationParameter, value: Double?, rememberedValue: Double?, storedUnit: TokenUnit,
    provider: AiProvider, error: String?,
    onSetParameter: (String, Double?) -> Unit, onSetUnit: (TokenUnit) -> Unit
) {
    val tokens = spec == GenerationParameter.MAX_TOKENS
    var unit by rememberSaveable { mutableStateOf(storedUnit) }
    val initial = value ?: rememberedValue ?: spec.initial
    var text by rememberSaveable(spec.apiName, initial) {
        mutableStateOf(if (tokens) unit.display(initial) else java.math.BigDecimal.valueOf(initial).stripTrailingZeros().toPlainString())
    }
    LaunchedEffect(storedUnit) {
        if (unit != storedUnit && tokens) {
            unit.parse(text)?.let { text = storedUnit.display(it) }
            unit = storedUnit
        }
    }
    val number = if (tokens) unit.parse(text) else text.toDoubleOrNull()
    val valid = number != null && number.isFinite() && number >= spec.minimum && number <= spec.maximumFor(provider) && (!spec.integer || number % 1.0 == 0.0)
    val supported = spec.supported(provider)
    Column(Modifier.padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (value == null) "未设置" else "已启用", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Switch(
                checked = value != null,
                onCheckedChange = { onSetParameter(spec.apiName, if (it) (if (valid) number else initial.coerceAtMost(spec.maximumFor(provider))) else null) },
                enabled = supported || value != null, modifier = Modifier.testTag("parameter-switch-${spec.apiName}")
            )
        }
        Text(spec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!supported) Text("当前协议不支持此项，不会发送。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        if (provider == AiProvider.ANTHROPIC && spec == GenerationParameter.TOP_P) Text("同时设置温度时优先使用 Top-P；开启原生思考时按模型要求省略采样参数。", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(12.dp))
        if (tokens) {
            // Uses the same dropdown as other settings. Converting units keeps the exact token count.
            SettingsDropdownItem(
                icon = Icons.Default.Tune, title = "计数单位", subtitle = "1 K = 1,000 · 1 M = 1,000,000",
                options = TokenUnit.entries, selected = unit, label = { it.name },
                onSelect = { next ->
                    unit.parse(text)?.let { text = next.display(it) }
                    unit = next
                    onSetUnit(next)
                }
            )
        }
        OutlinedTextField(
            value = text, onValueChange = { text = it }, singleLine = true,
            label = { Text(if (tokens) "生成上限（${unit.name}）" else "数值") },
            supportingText = { Text(if (tokens) "保存为完整 Token 数；服务端仍有模型上限" else "${spec.minimum} ～ ${spec.maximumFor(provider)}") },
            isError = !valid, enabled = supported,
            keyboardOptions = KeyboardOptions(keyboardType = if (spec.integer && !tokens) KeyboardType.Number else KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth().testTag("parameter-value-${spec.apiName}").keepEditorVisible()
        )
        if (!valid) Text("请输入范围内的有效${if (spec.integer && !tokens) "整数" else "数值"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        FilledTonalButton(
            onClick = { if (number != null) onSetParameter(spec.apiName, number) },
            enabled = supported && valid, modifier = Modifier.align(Alignment.End).testTag("parameter-save-${spec.apiName}")
        ) { Text("保存并启用") }
    }
}

@Composable
private fun CustomParametersEditor(parameters: GenerationParameters, provider: AiProvider, error: String?, onSetCustom: (Boolean, String) -> Unit) {
    var text by rememberSaveable(parameters.customJson) { mutableStateOf(parameters.customJson) }
    val problem = remember(text) { validateCustomParameters(text) }
    SettingsCategoryTitle("JSON 参数")
    SettingsGroup {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("启用自定义参数", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Switch(checked = parameters.customEnabled, onCheckedChange = { onSetCustom(it, parameters.customJson) })
            }
            Text(if (provider == AiProvider.GEMINI) "合并到 Gemini 的 generationConfig。" else "合并到 ${provider.displayName} 的请求体顶层。", style = MaterialTheme.typography.bodySmall)
            Text("保留 JSON 数字、布尔值、数组与对象类型。请按当前服务的文档填写扩展字段。", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = text, onValueChange = { text = it }, label = { Text("JSON 对象") },
                minLines = 4, isError = problem != null,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).keepEditorVisible().testTag("custom-parameters-json")
            )
            (problem ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            FilledTonalButton(onClick = { onSetCustom(true, text) }, enabled = problem == null, modifier = Modifier.align(Alignment.End)) { Text("保存并启用") }
        }
    }
}

@Composable
internal fun ParameterGroupControls(
    store: ParameterGroupStore, selectedId: String, binding: String, profile: String,
    viewModel: ModelParametersViewModel
) {
    var action by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    val selected = store.groups.firstOrNull { it.id == selectedId }
    val bound = store.groupFor(binding)
    SettingsCategoryTitle("参数分组")
    SettingsGroup {
        if (selected != null) SettingsDropdownItem(
            icon = Icons.Default.Tune, title = "编辑分组", subtitle = "仅编辑此组，不会自动切换当前 API 的绑定",
            options = store.groups, selected = selected, label = { it.name }, onSelect = { viewModel.selectGroup(it.id) }
        )
        SettingsActionItem(Icons.Default.Tune, "新建分组", "从模型默认参数开始") { name = ""; action = "新建分组" }
        if (selected != null) {
            SettingsActionItem(Icons.Default.Tune, "复制分组", "复制 ${selected.name} 的全部设置") { name = "${selected.name} 副本"; action = "复制分组" }
            SettingsActionItem(Icons.Default.Tune, "重命名分组", selected.name) { name = selected.name; action = "重命名分组" }
            SettingsActionItem(Icons.Default.Refresh, "删除分组", "绑定此组的 API 将恢复模型默认参数", destructive = true) { action = "删除分组" }
        }
    }
    SettingsCategoryTitle("当前 API · $profile")
    SettingsGroup {
        val none = ParameterGroup("", "未设置（模型默认）")
        SettingsDropdownItem(
            icon = Icons.Default.Tune, title = "使用的参数分组", subtitle = "仅对当前 API 配置生效",
            options = listOf(none) + store.groups, selected = bound ?: none, label = { it.name },
            onSelect = { viewModel.bindCurrentApi(it.id.takeIf { id -> id.isNotEmpty() }) }
        )
    }
    val errors by viewModel.errors.collectAsState()
    errors["groups"]?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(20.dp)) }
    action?.let { title ->
        AlertDialog(
            onDismissRequest = { action = null }, title = { Text(title) },
            text = {
                if (title == "删除分组") Text("删除 ${selected?.name.orEmpty()}？使用此组的 API 将恢复模型默认参数。")
                else OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("分组名称") }, singleLine = true, modifier = Modifier.testTag("parameter-group-name").keepEditorVisible())
            },
            confirmButton = { TextButton(
                enabled = title == "删除分组" || name.isNotBlank(),
                onClick = {
                    when (title) {
                        "新建分组" -> viewModel.addGroup(name)
                        "复制分组" -> viewModel.addGroup(name, true)
                        "重命名分组" -> viewModel.renameGroup(name)
                        "删除分组" -> viewModel.deleteGroup()
                    }
                    action = null
                }
            ) { Text("确定") } },
            dismissButton = { TextButton(onClick = { action = null }) { Text("取消") } }
        )
    }
}
