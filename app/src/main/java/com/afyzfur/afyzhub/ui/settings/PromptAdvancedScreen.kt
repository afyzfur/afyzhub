package com.afyzfur.afyzhub.ui.settings

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
                    PresetActions(presets.size) { preset ->
                        viewModel.changePrompts(profileId) { p -> p.copy(promptGroups = p.availablePrompts + preset) }
                        editingId = preset.id
                    }
                    presets.forEach { preset ->
                        key(preset.id) {
                            PresetCard(preset, labels.getValue(preset.id), selected == preset.id,
                                preset.enabled ?: profile.promptsEnabled) { editingId = preset.id }
                        }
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
private fun PresetCard(preset: PromptGroup, label: String, selected: Boolean, enabled: Boolean, onEdit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val summary = preset.role.ifBlank { preset.chat }.ifBlank { preset.opening }.trim()
    val status = listOfNotNull(
        if (selected) stringResource(R.string.prompt_preset_selected) else null,
        if (!enabled) stringResource(R.string.prompt_preset_off) else null
    ).joinToString(" · ")
    Surface(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerLowest,
        border = if (selected) BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f)) else null
    ) {
        Row(Modifier.padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (status.isNotEmpty()) {
                        Surface(shape = RoundedCornerShape(8.dp),
                            color = if (enabled) colors.primaryContainer else colors.surfaceContainerHigh) {
                            Text(status, Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (enabled) colors.onPrimaryContainer else colors.onSurfaceVariant)
                        }
                    }
                }
                Text(if (summary.isBlank()) stringResource(R.string.prompt_preset_empty) else summary,
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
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
        Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                PromptTextFieldItem(profileId, id, "name", stringResource(R.string.ui_65731c12ae52), preset.name, viewModel,
                    placeholder = stringResource(R.string.ui_65731c12ae52), singleLine = true)
            }
            PromptOptimizationSettings(profile, preset, viewModel)
        }
        SettingsItemDivider()
        PromptTextFieldItem(profileId, id, "role", stringResource(R.string.ui_338affe37fbd), preset.role, viewModel,
            placeholder = stringResource(R.string.prompt_role_example))
        PromptTextFieldItem(profileId, id, "chat", stringResource(R.string.ui_7f80204448ae), preset.chat, viewModel,
            placeholder = stringResource(R.string.prompt_chat_example))
        PromptTextFieldItem(profileId, id, "opening", stringResource(R.string.ui_05adbf557d50), preset.opening, viewModel,
            placeholder = stringResource(R.string.prompt_preset_opening_hint), subtitle = stringResource(R.string.prompt_opening_help))
        Spacer(Modifier.height(6.dp))
    }
    PromptInjectionSettings(preset,
        onModeChange = { mode -> edit { it.copy(injectionMode = mode) } },
        onNaturalStyleChange = { enabled -> edit { it.copy(naturalStyle = enabled) } }
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (profile.activePrompt.id != id) {
            Button(onClick = {
                viewModel.selectPromptGroup(profileId, id)
                onClose()
            }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.prompt_preset_use))
            }
        } else Spacer(Modifier.weight(1f))
        TextButton(onClick = { deleting = true }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
            Icon(Icons.Default.Delete, null, Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.ui_3755f56f2f83))
        }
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
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = {
            onAdd(PromptGroup(UUID.randomUUID().toString(), context.getString(R.string.prompt_group_number, count + 1)))
        }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = PaddingValues(10.dp)) {
            Icon(Icons.Default.Add, null, Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.prompt_preset_create))
        }
        FilledTonalButton(onClick = { launcher.launch(arrayOf("*/*")) }, enabled = !importing,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp), contentPadding = PaddingValues(10.dp)) {
            Icon(Icons.Default.FileOpen, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(if (importing) R.string.ui_20d49aca4989 else R.string.ui_eff24c79566c))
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
