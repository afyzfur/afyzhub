package com.afyzfur.afyzhub.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.afyzhub.chat.R
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.domain.model.PromptGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import java.util.UUID

@Composable
fun PromptAdvancedScreen(profileId: String, onNavigateBack: () -> Unit, viewModel: ApiProfilesViewModel = koinViewModel()) {
    val store by viewModel.store.collectAsState()
    val profile = store.profiles.firstOrNull { it.id == profileId }
    val context = LocalContext.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var importing by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var pendingCard by remember { mutableStateOf<PromptGroup?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            importing = true
            try {
                pendingCard = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { CharacterCardImporter.read(it) } ?: error(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_b79005e90850))
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { importError = e.message ?: com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_a01a8d53938f) }
            finally { importing = false }
        }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            SettingsPageHeader(title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_974b6e3af51a), onNavigateBack = onNavigateBack)
            if (profile == null) {
                Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_b6a188aba8f1), modifier = Modifier.padding(24.dp))
            } else {
                val group = profile.activePrompt
                fun edit(transform: (PromptGroup) -> PromptGroup) {
                    val groupId = group.id
                    viewModel.changePrompts(profileId) { it.editPrompt(groupId, transform) }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    SettingsIntroCard(
                        title = androidx.compose.ui.res.stringResource(com.afyzhub.chat.R.string.settings_intro_prompt_advanced_title),
                        body = androidx.compose.ui.res.stringResource(com.afyzhub.chat.R.string.settings_intro_prompt_advanced_body),
                        icon = Icons.Default.AutoAwesome
                    )
                    SettingsCategoryTitle(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_7f362bad0c29))
                    SettingsGroup {
                        PromptGroupSelector(
                            profile = profile, activeApi = store.active?.id == profileId,
                            title = stringResource(R.string.ui_2401b106e4ec), icon = Icons.Default.EditNote,
                            viewModel = viewModel
                        )
                        SettingsItemDivider()
                        PromptTextFieldItem(profileId = profileId, groupId = group.id, field = "name", viewModel = viewModel, singleLine = true, title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_65731c12ae52), value = group.name)
                        SettingsItemDivider()
                        SettingsActionItem(icon = Icons.Default.Add, title = stringResource(R.string.prompt_preset_create), onClick = {
                            focus.clearFocus(force = true)
                            viewModel.changePrompts(profileId) { p ->
                                val next = PromptGroup(UUID.randomUUID().toString(), context.getString(R.string.prompt_group_number, p.availablePrompts.size + 1))
                                p.copy(promptGroups = p.availablePrompts + next, activePromptId = next.id)
                            }
                        })
                        SettingsItemDivider()
                        SettingsActionItem(icon = Icons.Default.FileOpen, title = if (importing) com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_20d49aca4989) else com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_eff24c79566c), subtitle = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_d5247a5f3dca), onClick = { if (!importing) launcher.launch(arrayOf("*/*")) })
                    }
                    key(profileId, group.id) {
                        PromptOptimizationSettings(profile, viewModel)
                        PromptInjectionSettings(
                            group = group,
                            enabled = profile.promptsEnabled,
                            onModeChange = { mode -> edit { it.copy(injectionMode = mode) } },
                            onNaturalStyleChange = { enabled -> edit { it.copy(naturalStyle = enabled) } }
                        )
                    }
                    SettingsCategoryTitle(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_338affe37fbd))
                    SettingsGroup { PromptTextFieldItem(profileId = profileId, groupId = group.id, field = "role", viewModel = viewModel, title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_338affe37fbd), value = group.role, placeholder = stringResource(R.string.prompt_role_example), singleLine = false) }
                    SettingsCategoryTitle(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_05adbf557d50))
                    SettingsGroup { PromptTextFieldItem(profileId = profileId, groupId = group.id, field = "opening", viewModel = viewModel, title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_05adbf557d50), value = group.opening, subtitle = stringResource(R.string.prompt_opening_help), singleLine = false) }
                    SettingsCategoryTitle(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_7f80204448ae))
                    SettingsGroup { PromptTextFieldItem(profileId = profileId, groupId = group.id, field = "chat", viewModel = viewModel, title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_7f80204448ae), value = group.chat, placeholder = stringResource(R.string.prompt_chat_example), singleLine = false) }
                    SettingsCategoryTitle(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_4989b5cf9483))
                    SettingsGroup { SettingsActionItem(icon = Icons.Default.Delete, title = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_28f3d050234f), destructive = true, onClick = { deleting = true }) }
                    Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_4a11c79b6032), modifier = Modifier.padding(24.dp), style = MaterialTheme.typography.bodySmall)
                }
                if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_30352098391a)) }, text = { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.prompt_delete_confirm, group.name)) }, confirmButton = { TextButton(onClick = {
                    deleting = false
                    val id = group.id
                    viewModel.changePrompts(profileId) { p ->
                        val remaining = p.availablePrompts.filterNot { it.id == id }.ifEmpty { listOf(PromptGroup(UUID.randomUUID().toString(), com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_881373050260))) }
                        p.copy(promptGroups = remaining, activePromptId = remaining.first().id)
                    }
                }) { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_3755f56f2f83)) } }, dismissButton = { TextButton(onClick = { deleting = false }) { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_4d0b4688c787)) } })
            }
        }
    }
    pendingCard?.let { card ->
        AlertDialog(onDismissRequest = { pendingCard = null }, title = { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.card_import_title, card.name)) }, text = { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_3f68db538f8d)) }, confirmButton = { TextButton(onClick = { viewModel.changePrompts(profileId) { p -> p.copy(promptGroups = p.availablePrompts + card, activePromptId = card.id) }; pendingCard = null }) { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_60e2bcad85ac)) } }, dismissButton = { TextButton(onClick = { pendingCard = null }) { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_4d0b4688c787)) } })
    }
    importError?.let { message -> AlertDialog(onDismissRequest = { importError = null }, title = { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_a01a8d53938f)) }, text = { Text(message) }, confirmButton = { TextButton(onClick = { importError = null }) { Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_f526c89937e1)) } }) }
}


/** 两个编辑入口使用相同的选组逻辑，不用可变的提示词正文作为选中标识。 */
@Composable
internal fun PromptGroupSelector(
    profile: com.afyzfur.afyzhub.domain.model.ApiProfile,
    activeApi: Boolean,
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    viewModel: ApiProfilesViewModel
) {
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
        viewModel.flushPromptText()
    }
    val groups = profile.availablePrompts
    val group = profile.activePrompt
    val names = groups.mapIndexed { index, item ->
        item.name.trim().ifEmpty { stringResource(R.string.prompt_group_number, index + 1) }
    }
    val counts = names.groupingBy { it }.eachCount()
    val labels = groups.mapIndexed { index, item ->
        val name = names[index]
        item.id to if (counts.getValue(name) > 1) "$name · ${index + 1}" else name
    }.toMap()
    val hint = when {
        !profile.promptsEnabled -> R.string.prompt_group_disabled
        !activeApi -> R.string.prompt_group_inactive
        profile.effectiveSystemPrompt.isBlank() -> R.string.prompt_group_empty
        else -> when (group.injectionMode) {
            com.afyzfur.afyzhub.domain.model.PromptInjectionMode.SYSTEM -> R.string.prompt_mode_system
            com.afyzfur.afyzhub.domain.model.PromptInjectionMode.CURRENT_MESSAGE -> R.string.prompt_mode_message
            com.afyzfur.afyzhub.domain.model.PromptInjectionMode.FIRST_REPLY -> R.string.prompt_group_first
        }
    }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val ids = groups.map { it.id }
    SettingsDropdownItem(
        icon = icon, title = title, subtitle = stringResource(hint),
        options = ids, selected = group.id, label = labels::getValue,
        onSelect = { selected ->
            focus.clearFocus(force = true)
            viewModel.selectPromptGroup(profile.id, selected)
        }
    )
}
