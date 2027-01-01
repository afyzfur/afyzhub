package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.ApiProfile
import com.afyzfur.afyzhub.ui.components.keepEditorVisible
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import org.koin.androidx.compose.koinViewModel

private val categories=listOf("生成长度","采样控制","重复控制","自定义参数")

@Composable
fun AdvancedApiSettingsScreen(profileId:String,onNavigateBack:()->Unit,viewModel:ModelParametersViewModel=koinViewModel()) {
    val profiles by viewModel.profiles.collectAsState()
    val profile=profiles.profiles.firstOrNull{it.id==profileId}
    val category by viewModel.category.collectAsState()
    val params by viewModel.parameters.collectAsState()
    val customJson by viewModel.customJson.collectAsState()
    val errors by viewModel.errors.collectAsState()
    LaunchedEffect(profile?.id){ profile?.let{viewModel.selectApi(it.id)} }
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surfaceContainer){
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()){
            SettingsPageHeader("高级设置",onNavigateBack)
            val parameters=params
            if(profile==null) Text("此 API 配置已不存在",Modifier.padding(24.dp))
            else if(parameters==null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else Content(parameters,profile,category?.takeIf { it in categories.indices } ?: 0,customJson,errors,viewModel)
        }
    }
}

@Composable
private fun Content(p:GenerationParameters,profile:ApiProfile,category:Int,customJson:String,errors:Map<String,String>,vm:ModelParametersViewModel){
    val scroll = rememberScrollState()
    LaunchedEffect(profile.id, category) { scroll.scrollTo(0) }
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SettingsGroup {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(profile.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${profile.provider.displayName} · ${profile.group.trim().ifBlank { "未分组" }}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SettingsItemDivider()
            SettingsDropdownItem(
                Icons.Default.Tune, "参数类别", "仅对当前 API 配置生效",
                categories.indices.toList(), category, { categories[it] }, vm::selectCategory
            )
        }
        if (category == 3) {
            SettingsGroup {
                SettingsSwitchItem(Icons.Default.Tune, "启用自定义参数", "以 JSON 对象添加协议支持的扩展字段", p.customEnabled, vm::setCustomEnabled)
                Box(Modifier.padding(horizontal = 16.dp)) {
                    SettingsMultilineEditor("JSON 对象", customJson, vm::setCustomJson, minLines = 4,
                        maxLines = Int.MAX_VALUE, invalid = errors["custom"] != null,
                        modifier = Modifier.testTag("advanced-custom-json"))
                }
                errors["custom"]?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) }
                Spacer(Modifier.height(16.dp))
            }
        } else {
            GenerationParameter.entries.filter { it.category == category }.forEach { spec ->
                val active = p.values[spec.apiName]
                val isTokens = spec == GenerationParameter.MAX_TOKENS
                val unit = p.tokenUnit
                val stored = active ?: p.savedValues[spec.apiName]
                var text by remember(profile.id, spec.apiName, stored) {
                    mutableStateOf(stored?.let { if (isTokens) unit.display(it) else it.toString() }.orEmpty())
                }
                val number = if (isTokens) unit.parse(text) else text.toDoubleOrNull()
                val enableValue = number ?: if (text.isBlank()) spec.initial else null
                SettingsGroup {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(spec.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Switch(
                                checked = active != null,
                                onCheckedChange = { on ->
                                    if (!on) vm.setParameter(spec.apiName, null)
                                    else enableValue?.let { vm.setParameter(spec.apiName, it) }
                                },
                                enabled = active != null || enableValue != null,
                                modifier = Modifier.testTag("advanced-switch-${spec.apiName}").semantics { contentDescription = spec.title }
                            )
                        }
                        Text(spec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        var focused by remember(profile.id, spec.apiName) { mutableStateOf(false) }
                        val invalid = errors[spec.apiName] != null || (text.isNotBlank() && number == null)
                        val colors = MaterialTheme.colorScheme
                        Text(if (isTokens) "输出上限" else "参数值", style = MaterialTheme.typography.labelLarge,
                            color = when { invalid -> colors.error; focused -> colors.primary; else -> colors.onSurfaceVariant })
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth().editorSurface(focused, invalid).padding(start = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            BasicTextField(text, { text = it }, singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                                cursorBrush = SolidColor(colors.primary),
                                keyboardOptions = KeyboardOptions(keyboardType = if (spec.integer && !isTokens) KeyboardType.Number else KeyboardType.Decimal),
                                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused }.keepEditorVisible()
                                    .testTag("advanced-value-${spec.apiName}"),
                                decorationBox = { inner ->
                                    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(end = 12.dp, top = 6.dp, bottom = 6.dp),
                                        contentAlignment = Alignment.CenterStart) { inner() }
                                })
                            if (isTokens) {
                                var expanded by remember { mutableStateOf(false) }
                                Box {
                                    TextButton(onClick = { expanded = true }) {
                                        Text(unit.name)
                                        Icon(Icons.Default.KeyboardArrowDown, "计数单位", Modifier.size(18.dp))
                                    }
                                    DropdownMenu(expanded, { expanded = false }) {
                                        TokenUnit.entries.forEach { next ->
                                            DropdownMenuItem(text = { Text(next.name) }, onClick = {
                                                number?.let { text = next.display(it) }
                                                vm.setUnit(next)
                                                expanded = false
                                            })
                                        }
                                    }
                                }
                            }
                        }
                        val error = errors[spec.apiName] ?: if (isTokens) errors["unit"] else null
                        if (error != null) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (isTokens) "1 K = 1,000 · 1 M = 1,000,000" else if (active == null) "关闭 · 使用模型默认值" else "已启用",
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(
                                onClick = { number?.let { vm.setParameter(spec.apiName, it) } },
                                enabled = number != null, modifier = Modifier.testTag("advanced-save-${spec.apiName}")
                            ) { Text(if (active == null) "保存并启用" else "保存参数") }
                        }
                    }
                }
            }
        }
    }
}