package com.afyzfur.afyzhub.ui.settings

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    val current = profile.activePrompt
    val switchLabel = stringResource(R.string.prompt_preset_enabled)
    val hint = when {
        !activeApi -> stringResource(R.string.prompt_group_inactive)
        !profile.effectivePromptsEnabled -> stringResource(R.string.prompt_preset_off)
        profile.effectiveSystemPrompt.isBlank() -> stringResource(R.string.prompt_group_empty)
        else -> current.role.ifBlank { current.chat }.trim()
    }
    var expanded by remember(profile.id) { mutableStateOf(false) }
    SettingsGroup {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.ui_19398128e0f8), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Switch(checked = profile.effectivePromptsEnabled, enabled = !switching,
                modifier = Modifier.semantics { contentDescription = switchLabel },
                onCheckedChange = { enabled -> viewModel.changePrompts(profile.id) { p ->
                    p.editPrompt(selectedId) { it.copy(enabled = enabled) }
                } })
        }
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                Surface(onClick = { expanded = true }, enabled = !switching, shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Forum, stringResource(R.string.ui_2401b106e4ec), Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary)
                        Text(labels.getValue(selectedId), Modifier.weight(1f), maxLines = 1,
                            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(18.dp))
                    }
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    presets.forEachIndexed { index, preset ->
                        DropdownMenuItem(text = { Text(labels.getValue(preset.id), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("settings-dropdown-option-$index"),
                            trailingIcon = { if (preset.id == selectedId) Icon(Icons.Default.Check, null) },
                            onClick = {
                                expanded = false
                                if (!switching && preset.id != selectedId) {
                                    switching = true
                                    viewModel.selectPromptGroup(profile.id, preset.id)
                                }
                            })
                    }
                }
            }
            TextButton(onClick = onManage) {
                Icon(Icons.Default.EditNote, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.prompt_preset_manage))
            }
        }
    }
}

@Composable
fun PromptAdvancedScreen(profileId: String, onNavigateBack: () -> Unit, viewModel: ApiProfilesViewModel = koinViewModel()) {
    val store by viewModel.store.collectAsState()
    val profile = store.profiles.firstOrNull { it.id == profileId }
    // 编辑目标来自点开的列表项，绝不跟随聊天选中项。找不到目标也不能回退到首项。
    var editingId by rememberSaveable(profileId) { mutableStateOf<String?>(null) }
    var deletingId by remember(profileId) { mutableStateOf<String?>(null) }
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
                    presets.forEachIndexed { index, preset ->
                        key(preset.id) {
                            PresetCard(preset, labels.getValue(preset.id), selected == preset.id,
                                preset.enabled ?: profile.promptsEnabled, index, presets.lastIndex,
                                onEdit = { editingId = preset.id },
                                onApply = { viewModel.applyPreset(profileId, preset.id) },
                                onToggle = { enabled -> viewModel.changePrompts(profileId) { p ->
                                    p.editPrompt(preset.id) { it.copy(enabled = enabled) }
                                } },
                                onMove = { viewModel.movePreset(profileId, preset.id, it) },
                                onDelete = { deletingId = preset.id })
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
                    Button(onClick = { deletingId = target },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 54.dp),
                        shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer)) {
                        Icon(Icons.Default.Delete, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.prompt_preset_remove), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            presets.firstOrNull { it.id == deletingId }?.let { removing ->
                val defaultName = stringResource(R.string.ui_881373050260)
                val label = viewModel.promptSnapshot(profileId, removing).name.ifBlank { presetLabels(presets).getValue(removing.id) }
                AlertDialog(
                    onDismissRequest = { deletingId = null },
                    title = { Text(stringResource(R.string.ui_30352098391a)) },
                    text = { Text(stringResource(R.string.prompt_delete_confirm, label)) },
                    confirmButton = { TextButton(onClick = {
                        deletingId = null
                        viewModel.deletePreset(profileId, removing.id, defaultName)
                        if (editingId == removing.id) back()
                    }) { Text(stringResource(R.string.ui_3755f56f2f83), color = MaterialTheme.colorScheme.error) } },
                    dismissButton = { TextButton(onClick = { deletingId = null }) { Text(stringResource(R.string.ui_4d0b4688c787)) } }
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PresetCard(
    preset: PromptGroup, label: String, selected: Boolean, enabled: Boolean, index: Int, lastIndex: Int,
    onEdit: () -> Unit, onApply: () -> Unit, onToggle: (Boolean) -> Unit,
    onMove: (Int) -> Unit, onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val summary = preset.role.ifBlank { preset.chat }.ifBlank { preset.opening }.trim()
    val status = listOfNotNull(
        if (selected) stringResource(R.string.prompt_preset_selected) else null,
        if (!enabled) stringResource(R.string.prompt_preset_off) else null
    ).joinToString(" · ")
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerLowest,
        border = if (selected) BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f)) else null
    ) {
        Row(Modifier.combinedClickable(onClick = onEdit, onLongClick = { menu = true },
            onLongClickLabel = stringResource(R.string.prompt_preset_more))
            .padding(start = 18.dp, end = 4.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
            if (!selected || !enabled) {
                FilledTonalButton(onClick = onApply, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.prompt_preset_apply))
                }
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, stringResource(R.string.prompt_preset_more), tint = colors.onSurfaceVariant)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (!selected || !enabled) DropdownMenuItem(
                        text = { Text(stringResource(R.string.prompt_preset_use)) },
                        leadingIcon = { Icon(Icons.Default.Check, null) }, onClick = { menu = false; onApply() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.prompt_preset_edit)) },
                        leadingIcon = { Icon(Icons.Default.EditNote, null) }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text(stringResource(if (enabled) R.string.prompt_preset_turn_off else R.string.prompt_preset_turn_on)) },
                        leadingIcon = { Icon(Icons.Default.Forum, null) }, onClick = { menu = false; onToggle(!enabled) })
                    if (index > 0) DropdownMenuItem(text = { Text(stringResource(R.string.prompt_preset_move_up)) },
                        leadingIcon = { Icon(Icons.Default.KeyboardArrowUp, null) }, onClick = { menu = false; onMove(-1) })
                    if (index < lastIndex) DropdownMenuItem(text = { Text(stringResource(R.string.prompt_preset_move_down)) },
                        leadingIcon = { Icon(Icons.Default.KeyboardArrowDown, null) }, onClick = { menu = false; onMove(1) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.prompt_preset_remove), color = colors.error) },
                        leadingIcon = { Icon(Icons.Default.Delete, null, tint = colors.error) }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun PresetEditor(profile: ApiProfile, preset: PromptGroup, viewModel: ApiProfilesViewModel, onClose: () -> Unit) {
    val profileId = profile.id
    val id = preset.id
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
    if (profile.activePrompt.id != id || !profile.effectivePromptsEnabled) {
        Button(onClick = {
            viewModel.applyPreset(profileId, id)
            onClose()
        }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).heightIn(min = 48.dp)) {
            Icon(Icons.Default.Check, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.prompt_preset_use))
        }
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
