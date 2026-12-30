package com.afyzfur.afyzhub.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.afyzfur.afyzhub.domain.model.PromptGroup
import com.afyzfur.afyzhub.domain.model.PromptInjectionMode
import com.afyzhub.chat.R

@Composable
internal fun PromptInjectionSettings(
    group: PromptGroup,
    onModeChange: (PromptInjectionMode) -> Unit,
    onNaturalStyleChange: (Boolean) -> Unit
) {
    val labels = PromptInjectionMode.entries.associateWith { mode ->
        stringResource(when (mode) {
            PromptInjectionMode.SYSTEM -> R.string.prompt_mode_system
            PromptInjectionMode.CURRENT_MESSAGE -> R.string.prompt_mode_message
            PromptInjectionMode.FIRST_REPLY -> R.string.prompt_mode_first_reply
        })
    }
    val description = stringResource(when (group.injectionMode) {
        PromptInjectionMode.SYSTEM -> R.string.prompt_mode_system_help
        PromptInjectionMode.CURRENT_MESSAGE -> R.string.prompt_mode_message_help
        PromptInjectionMode.FIRST_REPLY -> R.string.prompt_mode_first_reply_help
    })
    SettingsGroup {
        SettingsDropdownItem(
            icon = Icons.Default.Tune,
            title = stringResource(R.string.prompt_injection_mode),
            subtitle = description,
            options = PromptInjectionMode.entries,
            selected = group.injectionMode,
            label = labels::getValue,
            onSelect = onModeChange
        )
        SettingsItemDivider()
        SettingsSwitchItem(
            icon = Icons.Default.Forum,
            title = stringResource(R.string.prompt_natural_style),
            subtitle = stringResource(R.string.prompt_natural_style_help),
            checked = group.naturalStyle,
            onCheckedChange = onNaturalStyleChange
        )
    }
}
