package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.MetadataStyle
import com.afyzfur.afyzhub.ui.components.IconBarChart
import com.afyzfur.afyzhub.ui.components.IconClock
import com.afyzfur.afyzhub.ui.components.IconSpeed
import com.afyzfur.afyzhub.ui.components.IconStopwatch
import com.afyzhub.chat.R
import org.koin.androidx.compose.koinViewModel

@Composable
fun MessageDisplaySettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: UiPreferencesViewModel = koinViewModel()
) {
    val prefs by viewModel.preferences.collectAsState()
    val display = prefs.messageDisplay
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            SettingsPageHeader(title = stringResource(R.string.ui_76598035e91b), onNavigateBack = onNavigateBack)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                SettingsIntroCard(
                    title = stringResource(R.string.settings_intro_display_title),
                    body = "AI 回复上方始终显示模型名。右下角按可用宽度排列统计，接口未提供的缓存数据用 — 表示。",
                    icon = IconBarChart
                )
                SettingsCategoryTitle(stringResource(R.string.ui_5f83e7f6a1ee))
                SettingsGroup {
                    SettingsSwitchItem(IconClock, stringResource(R.string.ui_944257fc0daf),
                        "在模型名下方和你的消息下方显示时间", display.showTimestamp,
                        { viewModel.setMessageDisplay(display.copy(showTimestamp = it)) })
                    SettingsItemDivider()
                    SettingsDropdownItem(
                        icon = IconBarChart, title = "元信息样式",
                        subtitle = "统计分行显示，或共用一块圆角底板",
                        options = MetadataStyle.entries,
                        selected = display.metadataStyle,
                        label = { if (it == MetadataStyle.SEPARATE) "分行" else "合并" },
                        onSelect = { viewModel.setMessageDisplay(display.copy(metadataStyle = it)) }
                    )
                }
                SettingsCategoryTitle(stringResource(R.string.ui_c1671196957f))
                SettingsGroup {
                    SettingsSwitchItem(IconBarChart, stringResource(R.string.ui_a075f5fc3d77),
                        "输入、输出 Token 及缓存量、命中率", display.showTokenUsage,
                        { viewModel.setMessageDisplay(display.copy(showTokenUsage = it)) })
                    SettingsItemDivider()
                    SettingsSwitchItem(IconSpeed, stringResource(R.string.ui_bd4d4ac87d76),
                        stringResource(R.string.ui_8c62cbe70498), display.showSpeed,
                        { viewModel.setMessageDisplay(display.copy(showSpeed = it)) })
                    SettingsItemDivider()
                    SettingsSwitchItem(IconStopwatch, stringResource(R.string.ui_a9704e1997b9),
                        stringResource(R.string.ui_bd8c2ba49b52), display.showLatency,
                        { viewModel.setMessageDisplay(display.copy(showLatency = it)) })
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
