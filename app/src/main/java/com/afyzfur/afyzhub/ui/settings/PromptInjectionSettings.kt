package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.domain.model.PromptGroup
import com.afyzfur.afyzhub.domain.model.PromptInjectionMode
import com.afyzhub.chat.R

@Composable
internal fun PromptInjectionSettings(
    group: PromptGroup,
    enabled: Boolean,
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
    SettingsCategoryTitle(stringResource(R.string.prompt_injection_section))
    SettingsGroup {
        SettingsDropdownItem(
            icon = Icons.Default.Tune,
            title = stringResource(R.string.prompt_injection_mode),
            subtitle = "",
            options = PromptInjectionMode.entries,
            selected = group.injectionMode,
            label = labels::getValue,
            onSelect = onModeChange
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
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
    if (!enabled) {
        Text(
            text = stringResource(R.string.prompt_disabled_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp)
        )
    }
}
