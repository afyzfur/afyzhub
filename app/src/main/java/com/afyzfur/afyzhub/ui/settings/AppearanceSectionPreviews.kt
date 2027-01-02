package com.afyzfur.afyzhub.ui.settings
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.afyzfur.afyzhub.ui.chat.ModelPickerHeader
import com.afyzfur.afyzhub.ui.chat.ChatSelectorHeader
import com.afyzfur.afyzhub.ui.components.IconThinking
import com.afyzfur.afyzhub.ui.chat.ModelPickerRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.ui.Alignment
import com.afyzfur.afyzhub.ui.components.glassSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.TransformOrigin
import kotlin.math.roundToInt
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
internal fun AppearanceLivePreview(section: AppearanceSection, appearance: ChatAppearance, modifier: Modifier = Modifier,
    target: Int = 0, onTargetChange: (Int) -> Unit = {}) {
    val fallback = Brush.linearGradient(listOf(
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer,
        MaterialTheme.colorScheme.secondaryContainer
    ))
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = AppShapeTokens.SettingsGroup, modifier = modifier.fillMaxWidth().testTag("appearance-preview-card")) {
        Column {
            if (section != AppearanceSection.INPUT) {
                Text(stringResource(R.string.appearance_preview), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            } else Spacer(Modifier.height(8.dp))
            when (section) {
                AppearanceSection.AVATARS -> AvatarPreview(appearance, fallback)
                AppearanceSection.INPUT -> {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                            .clip(AppShapeTokens.SettingsGroup)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        listOf("顶栏与输入", "模型浮层", "思考浮层").forEachIndexed { index, title ->
                            val selected = target == index
                            Box(
                                Modifier.weight(1f).clip(AppShapeTokens.SettingsGroup)
                                    .selectable(selected = selected, onClick = { onTargetChange(index) }, role = Role.Tab)
                                    .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                                    .testTag("preview-target-$index")
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (target == 0) InputPreview(appearance, fallback)
                    else FloatingPanelsPreview(appearance, initialThinking = target == 2, embedded = true)
                }
                else -> Unit
            }
            Text(if (section == AppearanceSection.INPUT) "实时预览 · 松手保存" else stringResource(R.string.appearance_preview_live_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun PreviewCanvas(appearance: ChatAppearance, fallback: Brush, height: androidx.compose.ui.unit.Dp = 230.dp, content: @Composable () -> Unit) {
    val state = androidx.compose.runtime.remember { dev.chrisbanes.haze.HazeState() }
    androidx.compose.runtime.CompositionLocalProvider(
        com.afyzfur.afyzhub.ui.components.LocalGlassState provides state,
        com.afyzfur.afyzhub.ui.components.LocalGlassEnabled provides appearance.condensedGlass,
        com.afyzfur.afyzhub.ui.chat.LocalPanelAppearance provides appearance
    ) {
    Box(Modifier.fillMaxWidth().height(height).padding(horizontal = 12.dp).clip(AppShapeTokens.SettingsGroup)) {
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

/** Measure the full sample first, then scale both its drawing and its occupied space.
 * Never squeeze the real input's text/button rows into a smaller height constraint. */
@Composable
private fun CompactPreview(content: @Composable () -> Unit) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Layout(content = content, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val scale = 0.76f / fontScale
        val logicalWidth = (constraints.maxWidth / scale).roundToInt()
        val sample = measurables.single().measure(Constraints.fixedWidth(logicalWidth))
        layout(constraints.maxWidth, (sample.height * scale).roundToInt()) {
            sample.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}

@Composable
internal fun InputPreview(appearance: ChatAppearance, brush: Brush = Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.tertiaryContainer))) {
    CompactPreview {
        PreviewCanvas(appearance, brush, height = 208.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) {
            if (appearance.inputBarDeepSeeThrough) {
                Column(Modifier.fillMaxSize().glassSource(1f).padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.Bottom) {
                    Text(stringResource(R.string.appearance_preview_answer), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.alpha(0.25f))
                }
            }
            Column(Modifier.fillMaxSize()) {
                com.afyzfur.afyzhub.ui.chat.ChatBubbleTopBar(
                    title = stringResource(R.string.appearance_preview_title),
                    summary = stringResource(R.string.appearance_preview_summary),
                    transparent = appearance.transparentTopBar,
                    onOpenDrawer = {}, onReadTitle = {}, applyWindowInsets = false,
                    previewOnly = true, modifier = Modifier.testTag("preview-top-bar")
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
}
/** Inline, non-persistent samples: dragging a preference previews its current override. */
@Composable
internal fun FloatingPanelsPreview(appearance: ChatAppearance, modifier: Modifier = Modifier,
    initialThinking: Boolean = false, embedded: Boolean = false) {
    var thinking by remember(initialThinking) { mutableStateOf(initialThinking) }
    var effort by remember { mutableStateOf(com.afyzfur.afyzhub.domain.model.ThinkingEffort.HIGH) }
    val brush = Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.secondaryContainer))
    Surface(modifier.fillMaxWidth().testTag("floating-panels-preview"),
        shape = AppShapeTokens.SettingsGroup, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column {
            if (!embedded) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !thinking, onClick = { thinking = false }, modifier = Modifier.weight(1f).testTag("preview-select-model"), label = {
                    Text("模型选择")
                })
                FilterChip(selected = thinking, onClick = { thinking = true }, modifier = Modifier.weight(1f).testTag("preview-select-thinking"), label = {
                    Text("思考设置")
                })
            }
            CompactPreview {
            PreviewCanvas(appearance, brush, height = 208.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) {
                Column(Modifier.fillMaxSize().glassSource(1f).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.18f),
                        shape = AppShapeTokens.AssistantMessage, modifier = Modifier.fillMaxWidth(0.55f)) {
                        Text("今天有什么计划？", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f), modifier = Modifier.padding(10.dp))
                    }
                }
                Box(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                    val strength = if (thinking) appearance.thinkingPanelSeeThrough else appearance.modelPanelSeeThrough
                    com.afyzfur.afyzhub.ui.chat.FloatingPanelPlate(
                        glass = appearance.condensedGlass, transparency = strength,
                        modifier = Modifier.fillMaxWidth().testTag("preview-floating-plate"), selector = true
                    ) {
                        val labelShadow = com.afyzfur.afyzhub.ui.chat.chatTextShadow(strength)
                        if (thinking) {
                            Box(Modifier.padding(horizontal = 20.dp)) {
                                ChatSelectorHeader(IconThinking, stringResource(R.string.thinking_mode), labelShadow)
                            }
                            Box(Modifier.padding(horizontal = 20.dp)) {
                                com.afyzfur.afyzhub.ui.chat.AnimatedThinkingEffortSelector(effort, true, feedbackEnabled = false) { effort = it }
                            }
                        } else {
                            ModelPickerHeader(labelShadow, enabled = false, onImageSettings = {}, onManageProfiles = {})
                            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                                ModelPickerRow("GPT-4o", true, labelShadow)
                                ModelPickerRow("Claude Sonnet", false, labelShadow)
                            }
                        }
                    }
                }
            }
            }
            if (!embedded) Text("拖动即预览，松手保存 · 示例不修改聊天配置",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp))
        }
    }
}

/** The example never subscribes to conversation data. Measure without a height cap first. */
@Composable
internal fun StudioPreview(prefs: com.afyzfur.afyzhub.data.settings.UiPreferences, target:String="",large:Boolean=false) {
    var expanded by remember { mutableStateOf(false) }
    val appearance = prefs.chatAppearance
    val look = prefs.look
    val scaleLimit = if(large) .95f else .78f
    val cap = if(large) 640.dp else (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp*.29f).coerceIn(114f,240f).dp
    if(expanded) androidx.compose.ui.window.Dialog(onDismissRequest={expanded=false},properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(shape=AppShapeTokens.SettingsGroup,modifier=Modifier.fillMaxWidth(.97f)) {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                StudioPreview(prefs,target,true)
                androidx.compose.material3.TextButton(onClick={expanded=false}) { Text("关闭预览") }
            }
        }
    }
    com.afyzfur.afyzhub.ui.theme.LookTheme(look) {
        if(target=="modelSee" || target=="thinkSee") {
            FloatingPanelsPreview(appearance,initialThinking=target=="thinkSee",embedded=true)
        } else if(target=="input" || target=="inputSee") {
            InputPreview(appearance)
        } else {
            val glass = remember { dev.chrisbanes.haze.HazeState() }
            CompositionLocalProvider(com.afyzfur.afyzhub.ui.components.LocalGlassState provides glass,
                com.afyzfur.afyzhub.ui.components.LocalGlassEnabled provides appearance.condensedGlass,
                com.afyzfur.afyzhub.ui.chat.LocalPanelAppearance provides appearance) {
                Box(Modifier.fillMaxWidth().padding(horizontal=14.dp).clip(AppShapeTokens.SettingsGroup).background(MaterialTheme.colorScheme.surfaceContainerLowest)) {
                    Layout(content={
                        Box(Modifier.fillMaxWidth()) {
                            Box(Modifier.matchParentSize().glassSource(0f).background(MaterialTheme.colorScheme.surfaceContainer)) {
                                ChatBackgroundLayer(appearance,Modifier.fillMaxSize())
                            }
                            Column(Modifier.fillMaxWidth()) {
                                com.afyzfur.afyzhub.ui.chat.ChatBubbleTopBar(title="AfyzHub",summary="本地外观预览",transparent=appearance.transparentTopBar,
                                    onOpenDrawer={},onReadTitle={},applyWindowInsets=false,previewOnly=true)
                                val example = when(target) {
                                    "type" -> "# 阅读 Aa 123，。\n中文与 English · `val x = 1`\n```kt\nfun demo() = 42\n```"
                                    "info" -> "**消息信息** · 本地示例"
                                    else -> "**你好**，这是 `Markdown` 示例。"
                                }
                                val assistant = remember(example) { Message(1,1,example,Constants.ROLE_ASSISTANT,createdAt=1700000000000L,promptTokens=180,completionTokens=56,cachedTokens=90) }
                                val user = remember { Message(2,1,"试试新的配色吧！",Constants.ROLE_USER,createdAt=1700000000000L) }
                                val options = if(target=="info" || large) prefs.messageDisplay else prefs.messageDisplay.copy(showTokenUsage=false,showSpeed=false,showLatency=false)
                                Column(Modifier.fillMaxWidth().padding(horizontal=look.n("edge").dp), verticalArrangement=Arrangement.spacedBy(look.n("gap").dp)) {
                                    MessageBlock(assistant,options,appearance,"Gemini",conversationModel="Gemini")
                                    MessageBlock(user,options,appearance,"Gemini")
                                }
                                Spacer(Modifier.height(8.dp))
                                ChatInputBar(value="输入消息…",onValueChange={},onSend={},onStop={},providerLabel="",modelName="gpt-4o",isLoading=false,
                                    thinkingEnabled=true,floating=appearance.inputBarFloating,transparent=appearance.transparentInputBar,
                                    seeThrough=appearance.inputBarSeeThrough,deepSeeThrough=appearance.inputBarDeepSeeThrough,previewOnly=true,applyWindowInsets=false)
                            }
                        }
                    },modifier=Modifier.fillMaxWidth().testTag("studio-preview")) { children,c ->
                        val w = (c.maxWidth/scaleLimit).roundToInt()
                        val p = children.single().measure(Constraints.fixedWidth(w))
                        val factor = minOf(scaleLimit,cap.toPx()/p.height.coerceAtLeast(1))
                        layout(c.maxWidth,(p.height*factor).roundToInt()) {
                            p.placeWithLayer(((c.maxWidth-p.width*factor)/2).roundToInt(),0) { scaleX=factor; scaleY=factor; transformOrigin=TransformOrigin(0f,0f) }
                        }
                    }
                    if(!large) Box(Modifier.matchParentSize().clickable { expanded=true })
                }
            }
        }
    }
}
