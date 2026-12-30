package com.afyzfur.afyzhub.ui.settings

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.afyzhub.chat.R
import com.afyzfur.afyzhub.domain.model.ApiProfile
import com.afyzfur.afyzhub.domain.model.PromptGroup
import com.afyzfur.afyzhub.ui.components.IconBolt
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel

@Composable
private fun presetLabels(presets: List<PromptGroup>): Map<String, String> {
    val names = presets.mapIndexed { index, preset ->
        preset.name.trim().ifEmpty { stringResource(R.string.prompt_group_number, index + 1) }
    }
    val counts = names.groupingBy { it }.eachCount()
    return presets.mapIndexed { index, preset ->
        val name = names[index]
        preset.id to if (counts.getValue(name) > 1) "$name · ${index + 1}" else name
    }.toMap()
}

/** API 页只负责选择和启用。这里不再挂载第二个可写的角色输入框。 */
@Composable
internal fun PromptSettingsSection(
    profile: ApiProfile,
    activeApi: Boolean,
    viewModel: ApiProfilesViewModel,
    onManage: () -> Unit
) {
    val presets = profile.availablePrompts
    val labels = presetLabels(presets)
    val selectedId = profile.activePrompt.id
    var switching by remember(profile.id, selectedId) { mutableStateOf(false) }
    SettingsCategoryTitle(stringResource(R.string.ui_19398128e0f8))
    SettingsGroup {
        SettingsSwitchItem(
            IconBolt, stringResource(R.string.prompt_preset_enabled),
            if (!activeApi) stringResource(R.string.prompt_group_inactive) else "",
            profile.effectivePromptsEnabled,
            { enabled -> viewModel.changePrompts(profile.id) { p ->
                p.editPrompt(selectedId) { it.copy(enabled = enabled) }
            } },
            enabled = !switching
        )
        SettingsItemDivider()
        SettingsDropdownItem(
            Icons.Default.Forum, stringResource(R.string.ui_2401b106e4ec),
            if (profile.effectivePromptsEnabled && profile.effectiveSystemPrompt.isBlank())
                stringResource(R.string.prompt_group_empty) else "",
            presets.map { it.id }, selectedId, labels::getValue,
            onSelect = { id ->
                if (!switching && id != selectedId) {
                    switching = true
                    viewModel.selectPromptGroup(profile.id, id)
                }
            }
        )
        SettingsItemDivider()
        SettingsNavItem(Icons.Default.EditNote, stringResource(R.string.prompt_preset_manage), "", onManage)
    }
}

@Composable
fun PromptAdvancedScreen(profileId: String, onNavigateBack: () -> Unit, viewModel: ApiProfilesViewModel = koinViewModel()) {
    val store by viewModel.store.collectAsState()
    val profile = store.profiles.firstOrNull { it.id == profileId }
    // 编辑目标来自点开的列表项，绝不跟随聊天选中项。找不到目标也不能回退到首项。
    var editingId by rememberSaveable(profileId) { mutableStateOf<String?>(null) }
    val listScroll = rememberScrollState()
    fun back() {
        if (editingId == null) onNavigateBack() else {
            viewModel.flushPromptText()
            editingId = null
        }
    }
    BackHandler(enabled = editingId != null) { back() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.flushPromptText() }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            SettingsPageHeader(stringResource(if (editingId == null) R.string.ui_7f362bad0c29 else R.string.prompt_preset_edit), ::back)
            if (profile == null) {
                Text(stringResource(R.string.ui_b6a188aba8f1), modifier = Modifier.padding(24.dp))
                return@Column
            }
            val presets = profile.availablePrompts
            val target = editingId
            if (target == null) {
                val labels = presetLabels(presets)
                val selected = profile.activePrompt.id
                Column(Modifier.weight(1f).verticalScroll(listScroll)) {
                    SettingsGroup {
                        presets.forEachIndexed { index, preset ->
                            key(preset.id) {
                                if (index > 0) SettingsItemDivider()
                                val status = listOfNotNull(
                                    if (selected == preset.id) stringResource(R.string.prompt_preset_selected) else null,
                                    if (preset.enabled ?: profile.promptsEnabled) null else stringResource(R.string.prompt_preset_off)
                                )
                                SettingsNavItem(
                                    if (selected == preset.id) Icons.Default.Check else Icons.Default.EditNote,
                                    labels.getValue(preset.id), status.joinToString(" · ")
                                ) { editingId = preset.id }
                            }
                        }
                    }
                    PresetActions(presets.size) { preset ->
                        viewModel.changePrompts(profileId) { p -> p.copy(promptGroups = p.availablePrompts + preset) }
                        editingId = preset.id
                    }
                    Spacer(Modifier.height(16.dp))
                }
            } else {
                val preset = presets.firstOrNull { it.id == target }
                if (preset == null) {
                    Text(stringResource(R.string.ui_b6a188aba8f1), modifier = Modifier.padding(24.dp))
                } else key(profileId, target) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        PresetEditor(profile, preset, viewModel, ::back)
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetEditor(profile: ApiProfile, preset: PromptGroup, viewModel: ApiProfilesViewModel, onClose: () -> Unit) {
    val profileId = profile.id
    val id = preset.id
    var deleting by remember { mutableStateOf(false) }
    fun edit(transform: (PromptGroup) -> PromptGroup) {
        viewModel.changePrompts(profileId) { it.editPrompt(id, transform) }
    }
    SettingsGroup {
        PromptTextFieldItem(profileId, id, "name", stringResource(R.string.ui_65731c12ae52), preset.name, viewModel, singleLine = true)
        SettingsItemDivider()
        PromptTextFieldItem(profileId, id, "role", stringResource(R.string.ui_338affe37fbd), preset.role, viewModel,
            placeholder = stringResource(R.string.prompt_role_example))
        SettingsItemDivider()
        PromptTextFieldItem(profileId, id, "chat", stringResource(R.string.ui_7f80204448ae), preset.chat, viewModel,
            placeholder = stringResource(R.string.prompt_chat_example))
        SettingsItemDivider()
        PromptTextFieldItem(profileId, id, "opening", stringResource(R.string.ui_05adbf557d50), preset.opening, viewModel,
            subtitle = stringResource(R.string.prompt_opening_help))
    }
    PromptInjectionSettings(preset,
        onModeChange = { mode -> edit { it.copy(injectionMode = mode) } },
        onNaturalStyleChange = { enabled -> edit { it.copy(naturalStyle = enabled) } }
    )
    PromptOptimizationSettings(profile, preset, viewModel)
    SettingsGroup {
        if (profile.activePrompt.id != id) {
            SettingsActionItem(Icons.Default.Check, stringResource(R.string.prompt_preset_use)) {
                viewModel.selectPromptGroup(profileId, id)
                onClose()
            }
            SettingsItemDivider()
        }
        SettingsActionItem(Icons.Default.Delete, stringResource(R.string.ui_28f3d050234f), destructive = true) { deleting = true }
    }
    if (deleting) {
        val defaultName = stringResource(R.string.ui_881373050260)
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.ui_30352098391a)) },
            text = { Text(stringResource(R.string.prompt_delete_confirm, viewModel.promptSnapshot(profileId, preset).name)) },
            confirmButton = { TextButton(onClick = {
                viewModel.changePrompts(profileId) { p ->
                    val remaining = p.availablePrompts.filterNot { it.id == id }.ifEmpty {
                        listOf(PromptGroup(UUID.randomUUID().toString(), defaultName))
                    }
                    val selected = if (p.activePrompt.id == id) remaining.first().id else p.activePrompt.id
                    p.copy(promptGroups = remaining, activePromptId = selected)
                }
                onClose()
            }) { Text(stringResource(R.string.ui_3755f56f2f83)) } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.ui_4d0b4688c787)) } }
        )
    }
}

@Composable
private fun PresetActions(count: Int, onAdd: (PromptGroup) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var importing by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var pendingCard by remember { mutableStateOf<PromptGroup?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            importing = true
            try {
                pendingCard = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { CharacterCardImporter.read(it) }
                        ?: error(context.getString(R.string.ui_b79005e90850))
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { importError = e.message ?: context.getString(R.string.ui_a01a8d53938f) }
            finally { importing = false }
        }
    }
    SettingsGroup {
        SettingsActionItem(Icons.Default.Add, stringResource(R.string.prompt_preset_create)) {
            onAdd(PromptGroup(UUID.randomUUID().toString(), context.getString(R.string.prompt_group_number, count + 1)))
        }
        SettingsItemDivider()
        SettingsActionItem(Icons.Default.FileOpen, stringResource(if (importing) R.string.ui_20d49aca4989 else R.string.ui_eff24c79566c)) {
            if (!importing) launcher.launch(arrayOf("*/*"))
        }
    }
    pendingCard?.let { card ->
        AlertDialog(onDismissRequest = { pendingCard = null },
            title = { Text(stringResource(R.string.card_import_title, card.name)) },
            text = { Text(stringResource(R.string.prompt_preset_import)) },
            confirmButton = { TextButton(onClick = { pendingCard = null; onAdd(card) }) { Text(stringResource(R.string.ui_60e2bcad85ac)) } },
            dismissButton = { TextButton(onClick = { pendingCard = null }) { Text(stringResource(R.string.ui_4d0b4688c787)) } })
    }
    importError?.let { message ->
        AlertDialog(onDismissRequest = { importError = null }, title = { Text(stringResource(R.string.ui_a01a8d53938f)) },
            text = { Text(message) }, confirmButton = { TextButton(onClick = { importError = null }) { Text(stringResource(R.string.ui_f526c89937e1)) } })
    }
}
