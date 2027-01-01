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
                    body = "AI 回复上方显示模型名，操作栏下方显示统计信息。接口未提供的缓存数据用 — 表示。",
                    icon = IconBarChart
                )
                SettingsCategoryTitle(stringResource(R.string.ui_5f83e7f6a1ee))
                SettingsGroup {
                    SettingsSwitchItem(IconClock, stringResource(R.string.ui_944257fc0daf),
                        "在你的头像左侧和 AI 模型名下方显示日期与时间", display.showTimestamp,
                        { viewModel.setMessageDisplay(display.copy(showTimestamp = it)) })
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
