package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.testTag

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import com.afyzfur.afyzhub.ui.components.glassSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.ChatAppearance
import com.afyzfur.afyzhub.data.settings.MessageDisplayOptions
import com.afyzfur.afyzhub.domain.model.Message
import com.afyzfur.afyzhub.ui.chat.ChatInputBar
import com.afyzfur.afyzhub.ui.chat.MessageBlock
import com.afyzfur.afyzhub.ui.components.ChatBackgroundLayer
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens
import com.afyzfur.afyzhub.util.Constants
import com.afyzhub.chat.R

@Composable
internal fun AppearanceLivePreview(section: AppearanceSection, appearance: ChatAppearance, modifier: Modifier = Modifier) {
    val fallback = Brush.linearGradient(listOf(
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer,
        MaterialTheme.colorScheme.secondaryContainer
    ))
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = AppShapeTokens.SettingsGroup, modifier = modifier.fillMaxWidth()) {
        Column {
            Text(stringResource(R.string.appearance_preview), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            when (section) {
                AppearanceSection.AVATARS -> AvatarPreview(appearance, fallback)
                AppearanceSection.INPUT -> InputPreview(appearance, fallback)
                else -> Unit
            }
            Text(stringResource(R.string.appearance_preview_live_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun PreviewCanvas(appearance: ChatAppearance, fallback: Brush, content: @Composable () -> Unit) {
    val state = androidx.compose.runtime.remember { dev.chrisbanes.haze.HazeState() }
    androidx.compose.runtime.CompositionLocalProvider(
        com.afyzfur.afyzhub.ui.components.LocalGlassState provides state,
        com.afyzfur.afyzhub.ui.components.LocalGlassEnabled provides appearance.condensedGlass
    ) {
    Box(Modifier.fillMaxWidth().height(230.dp).padding(horizontal = 12.dp).clip(AppShapeTokens.SettingsGroup)) {
        Box(Modifier.fillMaxSize().glassSource(0f).background(fallback)) {
            ChatBackgroundLayer(appearance, Modifier.fillMaxSize())
        }
        content()
    }
    }
}

@Composable
internal fun AvatarPreview(appearance: ChatAppearance, brush: Brush = Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.tertiaryContainer))) {
    val options = androidx.compose.runtime.remember {
        MessageDisplayOptions(showTimestamp = false, showActions = false, showModelName = false,
            showTokenUsage = false, showSpeed = false, showLatency = false)
    }
    val assistantText = stringResource(R.string.appearance_preview_answer)
    val userText = stringResource(R.string.appearance_preview_user_message)
    val assistant = androidx.compose.runtime.remember(assistantText) {
        Message(1, 1, assistantText, Constants.ROLE_ASSISTANT, createdAt = 0L)
    }
    val user = androidx.compose.runtime.remember(userText) {
        Message(2, 1, userText, Constants.ROLE_USER, createdAt = 0L)
    }
    PreviewCanvas(appearance, brush) {
        Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            MessageBlock(assistant, options, appearance, providerLabel = "AfyzHub", onLongPress = {})
            MessageBlock(user, options, appearance, providerLabel = "AfyzHub", onLongPress = {})
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InputPreview(appearance: ChatAppearance, brush: Brush = Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.tertiaryContainer))) {
    PreviewCanvas(appearance, brush) {
        if (appearance.inputBarDeepSeeThrough) {
            Column(Modifier.fillMaxSize().glassSource(1f).padding(horizontal = 28.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.Bottom) {
                repeat(4) {
                    Text(stringResource(R.string.appearance_preview_answer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
        Column(Modifier.fillMaxSize()) {
            // Match the real chat TopAppBar (no system-bar inset inside a preview card).
            TopAppBar(
                modifier = Modifier.testTag("preview-top-bar"),
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (appearance.transparentTopBar) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer
                ),
                title = {
                    Column {
                        Text(stringResource(R.string.appearance_preview_title), style = MaterialTheme.typography.titleMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.appearance_preview_subtitle), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Menu, contentDescription = null)
                    }
                }
            )
            Spacer(Modifier.weight(1f))
            ChatInputBar(
                value = stringResource(R.string.appearance_preview_input), onValueChange = {}, onSend = {}, onStop = {},
                providerLabel = "", modelName = "gpt-4o", isLoading = false, thinkingEnabled = true,
                floating = appearance.inputBarFloating,
                transparent = appearance.transparentInputBar, seeThrough = appearance.inputBarSeeThrough,
                deepSeeThrough = appearance.inputBarDeepSeeThrough, previewOnly = true,
                applyWindowInsets = false,
                modifier = Modifier.fillMaxWidth().testTag("preview-input-bar")
            )
        }
    }
}
/** Inline, non-persistent samples: dragging a preference previews its current override. */
@Composable
internal fun FloatingPanelsPreview(appearance: ChatAppearance, modifier: Modifier = Modifier) {
    var thinking by remember { mutableStateOf(false) }
    var effort by remember { mutableStateOf(com.afyzfur.afyzhub.domain.model.ThinkingEffort.HIGH) }
    val brush = Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.secondaryContainer))
    Surface(modifier.fillMaxWidth().testTag("floating-panels-preview"),
        shape = AppShapeTokens.SettingsGroup, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = { thinking = false }, modifier = Modifier.testTag("preview-select-model")) {
                    Text(if (!thinking) "模型选择 · 预览中" else "模型选择")
                }
                TextButton(onClick = { thinking = true }, modifier = Modifier.testTag("preview-select-thinking")) {
                    Text(if (thinking) "思考设置 · 预览中" else "思考设置")
                }
            }
            PreviewCanvas(appearance, brush) {
                Column(Modifier.fillMaxSize().glassSource(1f).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(7) { Text("AfyzHub · 背景内容预览", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    com.afyzfur.afyzhub.ui.chat.FloatingPanelPlate(
                        glass = appearance.condensedGlass,
                        transparency = if (thinking) appearance.thinkingPanelSeeThrough else appearance.modelPanelSeeThrough,
                        modifier = Modifier.fillMaxWidth().testTag("preview-floating-plate"), contentPadding = 12.dp
                    ) {
                        Text(if (thinking) "思考设置" else "模型选择", style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        if (thinking) {
                            com.afyzfur.afyzhub.ui.chat.AnimatedThinkingEffortSelector(effort, true) { effort = it }
                        } else {
                            Text("✓  GPT-4o", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                            Text("    Claude Sonnet", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        }
                    }
                }
            }
            Text("拖动下方滑块实时预览；示例操作不修改实际模型或思考设置。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp))
        }
    }
}
