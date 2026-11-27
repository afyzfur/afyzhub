package com.afyzfur.afyzhub.ui.settings

import androidx.compose.ui.platform.testTag
import com.afyzfur.afyzhub.ui.components.keepEditorVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.DefaultQuickPrompts
import org.koin.androidx.compose.koinViewModel

/**
 * 首屏问候词编辑页面。
 *
 * 候选用于非交互式首屏问候；内容由用户自行维护。
 */
@Composable
fun QuickPromptsSettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: UiPreferencesViewModel = koinViewModel()
) {
    val prefs by viewModel.preferences.collectAsState()
    GreetingsSettingsContent(prefs, onNavigateBack, viewModel::setQuickPrompts, viewModel::setShufflePrompts)
}

@Composable
internal fun GreetingsSettingsContent(
    prefs: com.afyzfur.afyzhub.data.settings.UiPreferences,
    onNavigateBack: () -> Unit,
    onSetGreetings: (List<String>) -> Unit,
    onSetRotation: (Boolean) -> Unit
) {
    var newPrompt by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding().navigationBarsPadding().imePadding()
        ) {
            SettingsPageHeader(title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_5d4357a73cd4), onNavigateBack = onNavigateBack)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
            ) {
                SettingsIntroCard(
                    title = androidx.compose.ui.res.stringResource(com.afyzhub.chat.R.string.settings_intro_prompts_title),
                    body = androidx.compose.ui.res.stringResource(com.afyzhub.chat.R.string.settings_intro_prompts_body),
                    icon = Icons.Default.Refresh,
                    accent = SettingsIntroAccent.SECONDARY
                )
                SettingsCategoryTitle(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_75589922ea22))
                SettingsGroup {
                    SettingsSwitchItem(
                        icon = Icons.Default.Refresh,
                        title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_c58ae677073b),
                        subtitle = androidx.compose.ui.res.stringResource(
                            if (prefs.shufflePrompts) com.afyzhub.chat.R.string.greeting_rotate_hint
                            else com.afyzhub.chat.R.string.greeting_fixed_hint
                        ),
                        checked = prefs.shufflePrompts,
                        onCheckedChange = onSetRotation
                    )
                }

                SettingsCategoryTitle(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.quick_prompts_count, prefs.quickPrompts.size))

                if (prefs.quickPrompts.isEmpty()) {
                    Text(
                        text = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_32c97fa51c66),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp)
                    )
                } else {
                    SettingsGroup {
                        prefs.quickPrompts.forEachIndexed { index, prompt ->
                            PromptRow(
                                text = prompt,
                                onRemove = {
                                    onSetGreetings(
                                        prefs.quickPrompts.filterIndexed { i, _ -> i != index }
                                    )
                                }
                            )
                        }
                    }
                }

                SettingsCategoryTitle(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_94191ce210d3))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    OutlinedTextField(
                        value = newPrompt,
                        onValueChange = { newPrompt = it },
                        placeholder = { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_461387172760)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("greeting-editor").keepEditorVisible()
                    )

                    Spacer(Modifier.width(8.dp))

                    IconButton(
                        onClick = {
                            val text = newPrompt.trim()
                            if (text.isNotEmpty()) {
                                onSetGreetings(prefs.quickPrompts + text)
                                newPrompt = ""
                            }
                        },
                        enabled = newPrompt.isNotBlank()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_94191ce210d3))
                    }
                }

                Spacer(Modifier.height(16.dp))

                TextButton(
                    onClick = { onSetGreetings(DefaultQuickPrompts) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_a191935bc678))
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** 问候词条目，右侧为删除按钮 */
@Composable
private fun PromptRow(
    text: String,
    onRemove: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )

        IconButton(onClick = onRemove) {
            Icon(
                Icons.Default.Close,
                contentDescription = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_3755f56f2f83),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
