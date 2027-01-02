package com.afyzfur.afyzhub.ui.settings
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import com.afyzfur.afyzhub.ui.theme.ink
import com.afyzfur.afyzhub.ui.theme.lookStyle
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
    val cap = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp*.36f).coerceIn(108f,320f).dp
    val ms = com.afyzfur.afyzhub.ui.motionMillis(175)
    val open = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    if(expanded || open.currentState) androidx.compose.ui.window.Dialog(onDismissRequest={expanded=false},properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)) {
        open.targetState=expanded
        val back = com.afyzfur.afyzhub.ui.localBack(onBack={ expanded=false })
        androidx.compose.animation.AnimatedVisibility(visibleState=open,modifier=back,
            enter=androidx.compose.animation.fadeIn(tween(ms))+androidx.compose.animation.scaleIn(tween(ms),initialScale=.96f),
            exit=androidx.compose.animation.fadeOut(tween(ms))+androidx.compose.animation.scaleOut(tween(ms),targetScale=.96f)) {
            Surface(shape=AppShapeTokens.SettingsGroup,modifier=Modifier.fillMaxWidth(.97f)) {
                Column(Modifier.navigationBarsPadding().statusBarsPadding()) {
                    Box(Modifier.weight(1f,fill=false).verticalScroll(androidx.compose.foundation.rememberScrollState())) { StudioPreview(prefs,target,true) }
                    androidx.compose.material3.TextButton(onClick={expanded=false},modifier=Modifier.align(Alignment.CenterHorizontally)) { Text("关闭预览") }
                }
            }
        }
    }
    val scene = if(large) "full" else target
    val previewScroll=androidx.compose.foundation.rememberScrollState()
    LaunchedEffect(scene) { previewScroll.scrollTo(0) }
    com.afyzfur.afyzhub.ui.theme.LookTheme(look) {
            val glass = remember { dev.chrisbanes.haze.HazeState() }
            CompositionLocalProvider(com.afyzfur.afyzhub.ui.components.LocalGlassState provides glass,
                com.afyzfur.afyzhub.ui.components.LocalGlassEnabled provides appearance.condensedGlass,
                com.afyzfur.afyzhub.ui.chat.LocalPanelAppearance provides appearance) {
                val inset = if (large || target=="plan") 0.dp else 16.dp
                Box(Modifier.fillMaxWidth().padding(horizontal=inset).clip(AppShapeTokens.SettingsGroup)
                    .background(MaterialTheme.colorScheme.surfaceContainer).testTag("studio-preview")) {
                    Box(Modifier.matchParentSize().glassSource(0f).testTag("studio-wallpaper")) {
                        ChatBackgroundLayer(appearance,Modifier.fillMaxSize())
                    }
                    val limit=if(large) Modifier else Modifier.heightIn(max=cap).verticalScroll(previewScroll)
                    Box(Modifier.fillMaxWidth().animateContentSize(tween(ms)).then(limit)) {
                    androidx.compose.animation.Crossfade(scene,modifier=Modifier.fillMaxWidth(),
                        animationSpec=tween(ms),label="preview-scene") { current ->
                        val baseScale=when(current) {
                            "full" -> 1f
                            "", "plan" -> .58f
                            "type", "code" -> .87f
                            "info", "input", "modelSee", "thinkSee" -> .78f
                            else -> .74f
                        }
                        val scale=if(large) 1f else baseScale / LocalDensity.current.fontScale.coerceAtLeast(1f)
                        // Width is the only scale constraint. The viewport scrolls on short screens.
                        Layout(content={
                            PreviewScene(prefs,current,large)
                        },modifier=Modifier.fillMaxWidth()) { children,c ->
                            val width=(c.maxWidth/scale).roundToInt().coerceAtLeast(1)
                            val p=children.single().measure(Constraints.fixedWidth(width))
                            val factor=c.maxWidth.toFloat()/width
                            layout(c.maxWidth,(p.height*factor).roundToInt()) {
                                p.placeWithLayer(0,0) { scaleX=factor; scaleY=factor; transformOrigin=TransformOrigin(0f,0f) }
                            }
                        }
                    }
                    if(!large) Box(Modifier.matchParentSize().clickable(onClickLabel="放大预览") { expanded=true })
                    else Box(Modifier.matchParentSize().pointerInput(Unit) { awaitPointerEventScope { while(true) awaitPointerEvent() } })
                    }
                }
            }
    }
}


@Composable
private fun PreviewScene(prefs:com.afyzfur.afyzhub.data.settings.UiPreferences, scene:String, large:Boolean) {
    val look=prefs.look
    val appearance=prefs.chatAppearance
    val full=scene in listOf("","full","plan")
    val colors=MaterialTheme.colorScheme
    val input=scene=="input" || scene=="stop" || scene=="hint"
    val info=scene=="info" || large
    val top=full || input || scene=="colors" || scene=="opacity"
    val assistant=remember { Message(1,1,"**你好**，这是 `Markdown` 示例。",Constants.ROLE_ASSISTANT,createdAt=1700000000000L,
        promptTokens=180,completionTokens=56,cachedTokens=90,latencyMs=1400) }
    val user=remember { Message(2,1,"试试新的配色吧！",Constants.ROLE_USER,createdAt=1700000000000L) }
    val options=if(info) prefs.messageDisplay else prefs.messageDisplay.copy(showTokenUsage=false,showSpeed=false,showLatency=false)
    Column(Modifier.fillMaxWidth().testTag("studio-scene")) {
        if(top) com.afyzfur.afyzhub.ui.chat.ChatBubbleTopBar(title="AfyzHub",summary="本地外观预览",transparent=appearance.transparentTopBar,
            onOpenDrawer={},onReadTitle={},applyWindowInsets=false,previewOnly=true)
        when(scene) {
            "modelSee", "thinkSee" -> {
                val thinking=scene=="thinkSee"
                val strength=if(thinking) appearance.thinkingPanelSeeThrough else appearance.modelPanelSeeThrough
                val shadow=com.afyzfur.afyzhub.ui.chat.chatTextShadow(strength)
                Box(Modifier.padding(14.dp)) {
                    com.afyzfur.afyzhub.ui.chat.FloatingPanelPlate(appearance.condensedGlass,strength,Modifier.fillMaxWidth().testTag("preview-floating-plate"),selector=true) {
                        if(thinking) {
                            Box(Modifier.padding(horizontal=20.dp)) { ChatSelectorHeader(IconThinking,stringResource(R.string.thinking_mode),shadow) }
                            Box(Modifier.padding(horizontal=20.dp)) { com.afyzfur.afyzhub.ui.chat.AnimatedThinkingEffortSelector(com.afyzfur.afyzhub.domain.model.ThinkingEffort.HIGH,true,feedbackEnabled=false) {} }
                        } else {
                            ModelPickerHeader(shadow,enabled=false,onImageSettings={},onManageProfiles={})
                            ModelPickerRow("GPT-4o",true,shadow)
                            ModelPickerRow("Claude Sonnet",false,shadow)
                        }
                    }
                }
            }
            "type", "code", "quote", "table" -> {
                Surface(Modifier.fillMaxWidth().padding(12.dp),color=look.ink("aiPlate",colors.surfaceContainerHigh).copy(alpha=look.fraction("aiAlpha")),shape=AppShapeTokens.AssistantMessage) {
                    val text=when(scene) {
                        "quote" -> "[阅读示例](https://example.invalid)\n\n> 让每一行文字都清晰易读。"
                        "table" -> "| 名称 | 数值 |\n| --- | --- |\n| 字符 | 123 |"
                        else -> "### 阅读 Aa 123，。\n中文与 English · `val x = 1`\n```kt\nfun demo() = 42\n```"
                    }
                    com.afyzfur.afyzhub.ui.components.MarkdownText(text,look.ink("aiInk",colors.onSurface),Modifier.padding(14.dp))
                }
            }
            "think" -> com.afyzfur.afyzhub.ui.chat.ReasoningBlock("梳理思路，再组织回答。",true,opacity=appearance.thinkingOpacity,modifier=Modifier.padding(14.dp))
            "search" -> Surface(Modifier.fillMaxWidth().padding(14.dp),shape=AppShapeTokens.AssistantMessage,color=look.ink("searchBg",colors.surfaceContainerHigh).copy(alpha=appearance.searchOpacity)) {
                Text("搜索结果 · 本地预览",Modifier.padding(18.dp),color=look.ink("searchInk",colors.onSurface))
            }
            "colors" -> Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                Text("主题色",color=colors.primary,style=MaterialTheme.typography.titleMedium)
                androidx.compose.material3.Switch(checked=true,onCheckedChange=null)
            }
        }
        if(full || scene in listOf("colors","messages","inks","avatars","layout","background","info","user","motion")) {
            Column(Modifier.fillMaxWidth().padding(horizontal=look.n("edge").dp,vertical=if(scene=="background") 38.dp else 9.dp),verticalArrangement=Arrangement.spacedBy(look.n("gap").dp)) {
                if(scene!="user") {
                    if(info) {
                        val context=androidx.compose.ui.platform.LocalContext.current.applicationContext
                        val speech=remember { com.afyzfur.afyzhub.ui.chat.ReplySpeech(context) }
                        MessageBlock(assistant,options,appearance,"Gemini",conversationModel="Gemini",footer={
                            com.afyzfur.afyzhub.ui.chat.ReplyActions(assistant,options,false,speech,{},{},{""},{})
                        })
                    } else MessageBlock(assistant,options,appearance,"Gemini",conversationModel="Gemini")
                }
                if(scene!="info" && scene!="colors" && scene!="background") MessageBlock(user,options,appearance,"Gemini")
            }
        }
        if(full || input || scene=="opacity") {
            Spacer(Modifier.height(8.dp))
            ChatInputBar(value=if(scene=="hint") "" else "输入消息…",onValueChange={},onSend={},onStop={},providerLabel="",modelName="gpt-4o",isLoading=scene=="stop",
                thinkingEnabled=true,floating=appearance.inputBarFloating,transparent=appearance.transparentInputBar,
                seeThrough=appearance.inputBarSeeThrough,deepSeeThrough=appearance.inputBarDeepSeeThrough,previewOnly=true,applyWindowInsets=false)
        }
    }
}
