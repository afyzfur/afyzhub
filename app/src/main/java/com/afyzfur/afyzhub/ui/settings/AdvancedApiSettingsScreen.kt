package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.ApiProfile
import com.afyzfur.afyzhub.ui.components.keepEditorVisible
import org.koin.androidx.compose.koinViewModel

private val categoryNames = listOf("生成参数", "创造性参数", "重复控制", "自定义参数", "协议与思考")

@Composable
fun AdvancedApiSettingsScreen(profileId: String, onNavigateBack: () -> Unit, viewModel: ModelParametersViewModel = koinViewModel()) {
    val profiles by viewModel.profiles.collectAsState()
    val profile = profiles.profiles.firstOrNull { it.id == profileId }
    val category by viewModel.category.collectAsState()
    val parameters by viewModel.parameters.collectAsState()
    val errors by viewModel.errors.collectAsState()
    val thinkingEnabled by viewModel.thinkingEnabled.collectAsState()
    val thinkingEffort by viewModel.thinkingEffort.collectAsState()
    LaunchedEffect(profile?.id, profile?.group, profile?.provider) { profile?.let { viewModel.selectApi(it.id) } }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            SettingsPageHeader("高级设置", onNavigateBack)
            if (profile == null) Text("此 API 配置已不存在", Modifier.padding(24.dp))
            else if (parameters == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else AdvancedApiSettingsContent(parameters!!, profile, category, errors, thinkingEnabled, thinkingEffort, viewModel)
        }
    }
}

@Composable
private fun AdvancedApiSettingsContent(parameters: GenerationParameters, profile: ApiProfile, category: Int?, errors: Map<String,String>, thinkingEnabled: Boolean, thinkingEffort: com.afyzfur.afyzhub.domain.model.ThinkingEffort, viewModel: ModelParametersViewModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        SettingsIntroCard(title = "高级设置", body = "参数按 API 配置中的分组共享；留空分组的 API 各自独立。", icon = Icons.Default.Tune, accent = SettingsIntroAccent.SECONDARY)
        SettingsCategoryTitle("参数范围")
        SettingsGroup {
            Text("${profile.displayName} · ${profile.provider.displayName}", Modifier.padding(horizontal=20.dp, vertical=12.dp), style=MaterialTheme.typography.titleSmall)
            Text("API 分组", Modifier.padding(horizontal=20.dp), style=MaterialTheme.typography.labelMedium)
            Text(profile.group.trim().ifBlank { "未分组 · 仅此 API" }, Modifier.padding(horizontal=20.dp, vertical=8.dp), color=MaterialTheme.colorScheme.primary)
            SettingsItemDivider()
            SettingsDropdownItem(Icons.Default.Tune, "参数类别", "${categoryNames[category ?: 0]} · ${parameters.summary(category ?: 0)}", categoryNames.indices.toList(), category ?: 0, { categoryNames[it] }, viewModel::selectCategory)
        }
        when (category ?: 0) {
            3 -> {
                SettingsCategoryTitle("自定义参数")
                SettingsGroup { Column(Modifier.padding(20.dp)) {
                    SettingsSwitchItem(Icons.Default.Tune, "启用自定义参数", "按当前协议合并 JSON 扩展字段", parameters.customEnabled, viewModel::setCustomEnabled)
                    OutlinedTextField(parameters.customJson, viewModel::setCustomJson, label={Text("JSON 对象")}, minLines=4, modifier=Modifier.fillMaxWidth().keepEditorVisible())
                    errors["custom"]?.let { Text(it, color=MaterialTheme.colorScheme.error) }
                } }
            }
            4 -> {
                SettingsCategoryTitle("思考")
                SettingsGroup {
                    SettingsSwitchItem(Icons.Default.Tune, "启用思考", "跟随模型协议发送思考配置", thinkingEnabled, viewModel::setThinkingEnabled)
                    SettingsItemDivider()
                    SettingsDropdownItem(Icons.Default.Tune, "思考强度", "当前：${thinkingEffort.label}", com.afyzfur.afyzhub.domain.model.ThinkingEffort.entries, thinkingEffort, { it.label }, viewModel::setThinkingEffort)
                }
            }
            else -> {
                val specCategory = when(category ?: 0) { 0 -> 0; 1 -> 1; else -> 2 }
                GenerationParameter.entries.filter { it.category == specCategory }.forEach { spec ->
                    SettingsCategoryTitle(spec.title)
                    SettingsGroup { Column(Modifier.padding(20.dp)) {
                        Text(spec.description, style=MaterialTheme.typography.bodySmall)
                        Switch(parameters.values[spec.apiName] != null, { viewModel.setParameter(spec.apiName, if(it) parameters.savedValues[spec.apiName] ?: spec.initial else null) })
                        if(spec == GenerationParameter.MAX_TOKENS) SettingsDropdownItem(Icons.Default.Tune,"计数单位","1 K = 1,000 · 1 M = 1,000,000",TokenUnit.entries,parameters.tokenUnit,{it.name},viewModel::setUnit)
                        OutlinedTextField(parameters.values[spec.apiName]?.toString().orEmpty(),{ raw -> raw.toDoubleOrNull()?.let { viewModel.setParameter(spec.apiName,it) } },label={Text(spec.apiName)},singleLine=true,modifier=Modifier.fillMaxWidth())
                        errors[spec.apiName]?.let { Text(it,color=MaterialTheme.colorScheme.error) }
                    } }
                }
            }
        }
    }
}
