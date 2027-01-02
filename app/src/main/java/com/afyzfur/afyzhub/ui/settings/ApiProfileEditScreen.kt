package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.afyzhub.chat.R
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.delay

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.ui.components.IconKey
import com.afyzfur.afyzhub.ui.components.IconBolt
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens
import org.koin.androidx.compose.koinViewModel

/**
 * 单组 API 配置的编辑页。
 *
 * API 字段只更新自己的值。提示词正文只在单独的预设编辑页修改。
 *
 * 找不到 [profileId] 时直接返回：可能是这一组已在别处被删掉。
 */
@Composable
fun ApiProfileEditScreen(
    profileId: String,
    onNavigateBack: () -> Unit,
    onNavigateToModels: () -> Unit,
    onNavigateToAdvancedPrompt: () -> Unit,
    onNavigateToAdvancedSettings: () -> Unit = {},
    viewModel: ApiProfilesViewModel = koinViewModel(),
    modelsViewModel: ProfileModelsViewModel = koinViewModel(),
    settingsViewModel: SettingsViewModel = koinViewModel(),
    parametersViewModel: ModelParametersViewModel = koinViewModel()
) {
    val store by viewModel.store.collectAsState()
    val profile = store.profiles.firstOrNull { it.id == profileId }
    val parameters by parametersViewModel.parameters.collectAsState()
    val parameterProfiles by parametersViewModel.profiles.collectAsState()
    val readyId = parameterProfiles.profiles.firstOrNull { it.id == profileId }?.id
    LaunchedEffect(readyId) { readyId?.let(parametersViewModel::selectApi) }
    // Gemini 原生搜索开关: 全局项但只在此页(provider=GEMINI 时)出现
    val geminiSearchEnabled by settingsViewModel.geminiSearchEnabled.collectAsState()

    if (profile == null) {
        // 这一组已不存在，没什么可编辑的
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding().navigationBarsPadding().imePadding()
            ) {
                SettingsPageHeader(title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_d7d7ce790b9a), onNavigateBack = onNavigateBack)
                Text(
                    text = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_9f61d7d38215),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(28.dp)
                )
            }
        }
        return
    }

    val connect = com.afyzfur.afyzhub.ui.rememberNetworkAction(profile.baseUrl,profileId)
    val testing by modelsViewModel.testing.collectAsState()
    var testSeconds by remember(profileId, testing) { mutableIntStateOf(0) }
    LaunchedEffect(profileId, testing) {
        while (testing) {
            delay(1000)
            testSeconds++
        }
    }
    val testResult by modelsViewModel.testResult.collectAsState()
    var confirmDelete by remember { mutableStateOf(false) }

    // 换到另一组配置时清掉上一组的测试结果，否则会被误读成当前组的
    LaunchedEffect(profileId) { modelsViewModel.clearTestResult() }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding().navigationBarsPadding().imePadding()
        ) {
            SettingsPageHeader(
                title = profile.displayName,
                onNavigateBack = onNavigateBack
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                SettingsIntroCard(
                    title = androidx.compose.ui.res.stringResource(com.afyzhub.chat.R.string.settings_intro_profile_edit_title),
                    body = androidx.compose.ui.res.stringResource(com.afyzhub.chat.R.string.settings_intro_profile_edit_body),
                    icon = com.afyzfur.afyzhub.ui.components.IconTag
                )
                SettingsCategoryTitle(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_ab79fd0a625e))
                SettingsGroup {
                    SettingsTextFieldItem(
                        // 切换配置组时重建输入框，否则会留着上一组的值
                        identityKey = profileId,
                        title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_1be7ae4fc257),
                        value = profile.name,
                        onValueChange = { name -> viewModel.updateProfileLatest(profileId) { it.copy(name = name) } },
                        placeholder = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_afd01c7bd437)
                    )
                    SettingsItemDivider()
                    SettingsTextFieldItem(
                        // 切换配置组时重建输入框，否则会留着上一组的值
                        identityKey = profileId,
                        title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_97d8a6c05b4c),
                        value = profile.group,
                        onValueChange = { viewModel.updateProfileLatest(profileId) { current -> current.copy(group = it) } },
                        placeholder = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_abeb9eae8cd2),
                        subtitle = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_16472019313f)
                    )
                }

                SettingsCategoryTitle(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_f73eee9e85c6))
                SettingsGroup {
                    ProviderSelector(profile.provider) { entry ->
                        if (entry != profile.provider) {
                            modelsViewModel.clearTestResult()
                            viewModel.updateProfileLatest(profileId) { it.copy(providerId = entry.id) }
                        }
                    }
                    // 仅 Gemini 协议显示: 原生搜索是 Gemini 服务端
                    // grounding 能力, 其他提供商没有对应实现
                    if (profile.provider == AiProvider.GEMINI) {
                        SettingsItemDivider()
                        SettingsSwitchItem(
                            icon = IconBolt,
                            title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_91b8b3886a06),
                            subtitle = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_839be7010244),
                            checked = geminiSearchEnabled,
                            onCheckedChange = settingsViewModel::updateGeminiSearchEnabled
                        )
                    }
                }

                SettingsCategoryTitle(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_4c16e86779d2))
                SettingsGroup {
                    // 地址放在 Key 前面，配置时先确认请求发往哪里。
                    SettingsTextFieldItem(
                        identityKey = profileId,
                        title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_acd8a5043158),
                        value = profile.baseUrl,
                        onValueChange = {
                            modelsViewModel.clearTestResult()
                            viewModel.updateProfileLatest(profileId) { current -> current.copy(baseUrl = it) }
                        },
                        placeholder = profile.provider.defaultBaseUrl,
                        subtitle = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_2264317dc171)
                    )
                    SettingsItemDivider()
                    // 明文显示：便于核对与修改，Key 只存在本机
                    SettingsTextFieldItem(
                        identityKey = profileId,
                        title = "API Key",
                        value = profile.apiKey,
                        onValueChange = {
                            modelsViewModel.clearTestResult()
                            viewModel.updateProfileLatest(profileId) { current -> current.copy(apiKey = it) }
                        },
                        placeholder = apiKeyHint(profile.provider),
                        passwordVisibleToggle = true
                    )
                }

                PromptSettingsSection(profile, store.active?.id == profileId, viewModel, onNavigateToAdvancedPrompt)

                SettingsCategoryTitle(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_3f09fccffabd))
                SettingsGroup {
                    SettingsActionItem(
                        icon = Icons.Default.NetworkCheck,
                        title = if (testing) stringResource(R.string.profile_test_running, testSeconds)
                            else stringResource(R.string.ui_27fc3c44360f),
                        subtitle = if (testing) null else stringResource(R.string.ui_6e995a7133c9),
                        onClick = { connect { modelsViewModel.testConnection(profile) } }
                    )
                    if (testing) {
                        androidx.compose.material3.LinearProgressIndicator(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp)
                        )
                    } else testResult?.let { result ->
                        SettingsItemDivider()
                        TestResultRow(result)
                    }
                }

                // 模型相关的编辑(改名、拉列表、挑选)整体收进二级页：
                // 编辑页曾经六块纵向堆叠, 滚下来信息量过载。这里只留
                // 一个入口行, 副标题直接显示当前模型, 不进二级页也能
                // 看到生效值
                SettingsCategoryTitle(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_98fd0cbd9c31))
                SettingsGroup {
                    SettingsNavItem(
                        icon = Icons.Default.Hub,
                        title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_183414408d44),
                        subtitle = profile.effectiveModel,
                        onClick = onNavigateToModels
                    )
                }

                SettingsCategoryTitle("模型参数")
                SettingsGroup {
                    SettingsSwitchItem(
                        icon = Icons.Default.PlayArrow,
                        title = stringResource(R.string.ui_5b6aae8c30dd),
                        subtitle = "边生成边显示回复，需接口支持",
                        checked = profile.streamEnabled ?: true,
                        onCheckedChange = { enabled ->
                            viewModel.updateProfileLatest(profileId) { it.copy(streamEnabled = enabled) }
                        }
                    )
                    parameters?.let { current ->
                        SettingsItemDivider()
                        SettingsSwitchItem(Icons.Default.Psychology, "启用思考", "开启后自动关闭思考引导",
                            current.thinkingEnabled, parametersViewModel::setThinkingEnabled)
                        if (current.thinkingEnabled) {
                            SettingsItemDivider()
                            SettingsDropdownItem(Icons.Default.Speed, "思考强度", "", com.afyzfur.afyzhub.domain.model.ThinkingEffort.entries,
                                current.thinkingEffort, { it.id.uppercase() }, parametersViewModel::setThinkingEffort)
                        }
                        SettingsItemDivider()
                        SettingsSwitchItem(IconBolt, "思考引导", "仅用于非原生思考模型，开启后关闭原生思考",
                            current.thinkingGuidanceEnabled, parametersViewModel::setThinkingGuidanceEnabled)
                    }
                    SettingsItemDivider()
                    SettingsNavItem(Icons.Default.Tune, "生成与自定义参数", "采样、长度和自定义请求", onClick = onNavigateToAdvancedSettings)
                }
                SettingsCategoryTitle(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_fcfcc873ed3c))
                SettingsGroup {
                    SettingsActionItem(
                        icon = Icons.Default.Delete,
                        title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_2054f14a2346),
                        subtitle = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_2abdfd12448c),
                        destructive = true,
                        onClick = { confirmDelete = true }
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_9764f48bf69c)) },
            text = { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.profile_delete_confirm, profile.displayName)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; viewModel.deleteProfile(profile.id); onNavigateBack() }) {
                    Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_3755f56f2f83), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_4d0b4688c787)) } }
        )
    }
}

/** 协议名称较长，选择框单独占一行，避免挤压说明文字。 */
@Composable
internal fun ProviderSelector(provider: AiProvider, onSelect: (AiProvider) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(IconKey, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.ui_219c099b6e14), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.ui_4c8afa7576a9), Modifier.testTag("provider-description"),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        SettingsDropdownControl(
            options = listOf(AiProvider.OPENAI, AiProvider.OPENAI_RESPONSES, AiProvider.GEMINI, AiProvider.ANTHROPIC),
            selected = provider, label = { it.displayName }, onSelect = onSelect, fullWidth = true
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TestResultRow(result: TestResult) {
    val colors = MaterialTheme.colorScheme
    val success = result is TestResult.Success
    val color = if (success) colors.primary else colors.error
    val elapsed = when (result) {
        is TestResult.Success -> result.elapsedMs
        is TestResult.Failure -> result.elapsedMs
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(if (success) Icons.Default.Check else Icons.Default.Close, null, Modifier.size(20.dp), tint = color)
                Text(stringResource(if (success) R.string.profile_test_success else R.string.profile_test_failed),
                    style = MaterialTheme.typography.titleSmall, color = color)
            }
            if (success || elapsed > 0) {
                Text(stringResource(R.string.profile_test_latency, elapsed),
                    style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            }
        }
        if (result is TestResult.Failure) {
            Text(result.reason, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

/** 各家 Key 格式差别较大，占位符给出对应示例 */
private fun apiKeyHint(provider: AiProvider): String = when (provider) {
    AiProvider.OPENAI, AiProvider.OPENAI_RESPONSES -> "sk-..."
    AiProvider.ANTHROPIC -> "sk-ant-..."
    AiProvider.GEMINI -> "AIza..."
}
