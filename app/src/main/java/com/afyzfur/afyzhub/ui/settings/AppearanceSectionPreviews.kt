package com.afyzfur.afyzhub.ui.settings
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.afyzfur.afyzhub.data.settings.UiPreferences
import com.afyzfur.afyzhub.domain.model.ConversationItem
import com.afyzfur.afyzhub.ui.chat.ConversationRow
import com.afyzfur.afyzhub.ui.motionMillis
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
    val screenHeight = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
    val ms=motionMillis(210)
    val open = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    if(expanded || open.currentState || !open.isIdle) androidx.compose.ui.window.Dialog(onDismissRequest={expanded=false},properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        open.targetState=expanded
        val back = com.afyzfur.afyzhub.ui.localBack(enabled=expanded,onBack={ expanded=false })
        val view=androidx.compose.ui.platform.LocalView.current
        DisposableEffect(view) {
            val window=(view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window?.setWindowAnimations(0)
            onDispose { }
        }
        androidx.compose.animation.AnimatedVisibility(visibleState=open,
            enter=androidx.compose.animation.fadeIn(tween(ms)), exit=androidx.compose.animation.fadeOut(tween(ms))) {
            val zoom=Modifier.animateEnterExit(enter=androidx.compose.animation.scaleIn(tween(ms),initialScale=.965f),
                exit=androidx.compose.animation.scaleOut(tween(ms),targetScale=.965f))
            Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                Box(Modifier.matchParentSize().background(Color.Black.copy(alpha=.28f))
                    .clickable(interactionSource=remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication=null,onClickLabel="关闭预览") { expanded=false })
                Surface(shape=AppShapeTokens.SettingsGroup,color=studioDialogColor(),modifier=Modifier.safeDrawingPadding().padding(10.dp).then(back).then(zoom).studioEdge(appearance.condensedGlass)) {
                    Column(Modifier.fillMaxWidth()) {
                        Box(Modifier.weight(1f,fill=false).verticalScroll(androidx.compose.foundation.rememberScrollState())) { StudioPreview(prefs,target,true) }
                        androidx.compose.material3.TextButton(onClick={expanded=false},modifier=Modifier.align(Alignment.CenterHorizontally)) { Text("关闭预览") }
                    }
                }
            }
        }
    }
    // Only the full sample has a scroll viewport; swiping a thumbnail scrolls its page.
    val scene = when { target=="translation" || target=="expanded" -> target; large -> "full"; target=="opacity" -> "input"; else -> target }
    val overview=target.isEmpty() || target=="plan"
    val inset=if(large || target=="plan") 0.dp else 16.dp
    val glass=remember { dev.chrisbanes.haze.HazeState() }
    // Keep margins and corner radius in screen units. Inside, render wallpaper, Haze
    // and controls at one pixel density; no transformed child or nested crop viewport.
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal=inset).clip(AppShapeTokens.SettingsGroup)
        .studioEdge(appearance.condensedGlass).testTag("studio-preview")) {
        val width=maxWidth.value
        val compact=screenHeight<620.dp || width<320f
        val slot=when {
            overview || large -> 0.dp
            scene=="motion" -> 104.dp
            else -> (screenHeight*.255f).coerceIn(146.dp,234.dp)
        }
        com.afyzfur.afyzhub.ui.theme.LookTheme(look) {
            val base=LocalDensity.current
            val font=base.fontScale.coerceAtLeast(1f)
            val logicalWidth=when {
                large -> 0f
                overview -> if(compact) 444f else 460f
                else -> 398f
            }
            val widthScale=if(large) 1f else (width/logicalWidth).coerceAtMost(1f)
            val heightScale=when {
                large -> 1f
                scene=="expanded" -> (slot.value/(720f*look.fraction("expanded")+60f)).coerceAtMost(1f)
                overview -> (screenHeight.value/1050f).coerceIn(.62f,.85f)
                else -> (slot.value/265f).coerceIn(.65f,1f)
            }
            val scale=minOf(widthScale,heightScale)/if(large) 1f else kotlin.math.sqrt(font)
            val units=remember(base,scale) { Density(base.density*scale.coerceAtLeast(.25f),base.fontScale) }
            Box(Modifier.fillMaxWidth().heightIn(min=slot).background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment=Alignment.Center) {
                CompositionLocalProvider(LocalDensity provides units,
                    com.afyzfur.afyzhub.ui.components.LocalGlassState provides glass,
                    com.afyzfur.afyzhub.ui.components.LocalGlassEnabled provides appearance.condensedGlass,
                    com.afyzfur.afyzhub.ui.chat.LocalPanelAppearance provides appearance) {
                    Box(Modifier.matchParentSize().glassSource(0f).testTag("studio-wallpaper")) {
                        ChatBackgroundLayer(appearance,Modifier.fillMaxSize())
                    }
                    // Fade just the incoming sample. Old controls and glass sources are
                    // removed together; wallpaper and the tap target stay mounted.
                    val opacity=remember { androidx.compose.animation.core.Animatable(1f) }
                    var last by remember { mutableStateOf(scene) }
                    LaunchedEffect(scene) {
                        if(last!=scene) {
                            last=scene
                            if(ms>0) opacity.snapTo(.62f)
                            opacity.animateTo(1f,tween(ms))
                        }
                    }
                    Box(Modifier.fillMaxWidth().graphicsLayer {
                        alpha=opacity.value
                        translationY=(1f-alpha)*9.dp.toPx()
                    }.clearAndSetSemantics {}) {
                        PreviewScene(prefs,scene,large,compact)
                    }
                }
                if(!large) Box(Modifier.matchParentSize().clickable(interactionSource=remember {
                    androidx.compose.foundation.interaction.MutableInteractionSource()
                },indication=null,onClickLabel="放大预览") { expanded=true })
                else Box(Modifier.matchParentSize().pointerInput(Unit) { awaitPointerEventScope { while(true) awaitPointerEvent() } })
            }
        }
    }
}


@Composable
private fun PreviewScene(prefs:UiPreferences, scene:String, large:Boolean, compact:Boolean) {
    val look=prefs.look
    val appearance=prefs.chatAppearance
    val full=scene in listOf("","full","plan")
    val colors=MaterialTheme.colorScheme
    val input=scene in listOf("input","stop","hint","lines","expanded")
    val info=scene=="info" || large
    val top=full || (input && scene!="expanded" && scene!="lines") || scene=="colors"
    val short=full && !large
    val assistant=remember(short) { Message(1,1,if(short) "你好，这是示例消息。" else "**你好**，这是 `Markdown` 示例。",Constants.ROLE_ASSISTANT,createdAt=1700000000000L,
        promptTokens=180,completionTokens=56,cachedTokens=90,latencyMs=1400) }
    val user=remember { Message(2,1,"试试新的配色吧！",Constants.ROLE_USER,createdAt=1700000000000L) }
    val options=if(info) prefs.messageDisplay else prefs.messageDisplay.copy(showTokenUsage=false,showSpeed=false,showLatency=false)
    Column(Modifier.fillMaxWidth().testTag("studio-scene").padding(top=if(top) 8.dp else 0.dp)) {
        if(top) com.afyzfur.afyzhub.ui.chat.ChatBubbleTopBar(title="AfyzHub",summary="本地外观预览",transparent=appearance.transparentTopBar,
            onOpenDrawer={},onReadTitle={},applyWindowInsets=false,previewOnly=true)
        when(scene) {
            "translation" -> Column(Modifier.fillMaxWidth().padding(14.dp)) {
                if(look["translationMode"]!="替换原文") {
                    com.afyzfur.afyzhub.ui.components.MarkdownText("The sky is clear today.",look.ink("aiInk",colors.onSurface))
                }
                com.afyzfur.afyzhub.ui.chat.TranslationResult("今天天气晴朗。",{})
            }
            "drawer" -> Column(Modifier.fillMaxWidth(look.fraction("drawerWidth")).testTag("preview-drawer")
                .background(colors.surfaceContainer).padding(vertical=12.dp)) {
                listOf("新的对话" to "试试会话卡片的间距", "阅读笔记" to "整理今天的想法").forEachIndexed { i,(title,note) ->
                    ConversationRow(ConversationItem(-1L-i,title,0L,note,null),i==0,emptyList(),
                        onClick={},onTogglePin={},onToggleStar={},onRename={},onUpdateNote={},
                        onRegenerateMetadata={},summarizing=false,onMoveToGroup={},onDelete={})
                }
            }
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
            "colors" -> Row(Modifier.fillMaxWidth().padding(horizontal=16.dp).clip(AppShapeTokens.SettingsGroup)
                .background(colors.surfaceContainerLowest).padding(horizontal=14.dp,vertical=6.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(20.dp).background(colors.secondaryContainer,androidx.compose.foundation.shape.CircleShape))
                Column(Modifier.weight(1f)) {
                    Text("主题色",color=colors.primary,style=MaterialTheme.typography.titleMedium)
                    Text("辅助文字",color=colors.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                }
                androidx.compose.material3.Switch(checked=true,onCheckedChange=null)
            }
        }
        if(full || scene in listOf("colors","messages","inks","avatars","layout","background","info","user","userActions","motion")) {
            val layout=scene=="layout" || large
            val gap=look.n("gap").let { if(short && compact) it.coerceAtMost(10) else it }
            val pad=when { scene=="background" -> 38; short && compact -> 5; else -> 10 }
            val width=if(layout) look.n("maxWidth") else 0
            val chat=if(width>0) Modifier.widthIn(max=width.coerceAtLeast(160).dp) else Modifier
            Column(Modifier.align(Alignment.CenterHorizontally).then(chat).fillMaxWidth()
                .padding(horizontal=look.n("edge").dp)
                .padding(top=if(layout) look.n("safeTop").dp else pad.dp,bottom=if(layout) look.n("safeBottom").dp else pad.dp),
                verticalArrangement=Arrangement.spacedBy(gap.dp)) {
                if(scene!="user" && scene!="userActions") {
                    if(info) {
                        MessageBlock(assistant,options,appearance,"Gemini",conversationModel="Gemini",footer={
                            SampleActions(assistant,options)
                        })
                    } else MessageBlock(assistant,options,appearance,"Gemini",conversationModel="Gemini")
                }
                if(scene=="userActions") MessageBlock(user,options,appearance,"Gemini",footer={SampleActions(user,options)})
                else if(scene!="info" && scene!="colors" && scene!="background" && scene!="motion") MessageBlock(user,options,appearance,"Gemini")
            }
        }
        if(full || input) {
            if(!full) Spacer(Modifier.height(12.dp))
            val example=when(scene) {
                "hint" -> ""
                "lines" -> "输入消息…\n第二行\n第三行\n第四行"
                else -> "输入消息…"
            }
            val slot=if(scene=="expanded") Modifier.height(720.dp*look.fraction("expanded")+48.dp) else Modifier
            Box(Modifier.fillMaxWidth().then(slot),contentAlignment=Alignment.BottomCenter) {
                if(appearance.inputBarDeepSeeThrough && input) {
                    Box(Modifier.matchParentSize().glassSource(1f).padding(horizontal=22.dp),contentAlignment=Alignment.Center) {
                        Text("上一条消息",color=colors.onSurfaceVariant.copy(alpha=.52f),style=MaterialTheme.typography.bodySmall,maxLines=1)
                    }
                }
                ChatInputBar(value=example,onValueChange={},onSend={},onStop={},providerLabel="",modelName="gpt-4o",isLoading=scene=="stop",
                    thinkingEnabled=true,floating=appearance.inputBarFloating,transparent=appearance.transparentInputBar,
                    seeThrough=appearance.inputBarSeeThrough,deepSeeThrough=appearance.inputBarDeepSeeThrough,previewOnly=true,
                    previewExpanded=scene=="expanded",applyWindowInsets=false)
            }
        }
    }
}

@Composable
private fun SampleActions(message:Message, options:MessageDisplayOptions) {
    val context=androidx.compose.ui.platform.LocalContext.current.applicationContext
    val speech=remember { com.afyzfur.afyzhub.ui.chat.ReplySpeech(context) }
    DisposableEffect(speech) { onDispose { speech.stop() } }
    com.afyzfur.afyzhub.ui.chat.ReplyActions(message,options,false,speech,{},{},{""},{})
}
