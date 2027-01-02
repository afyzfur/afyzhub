package com.afyzfur.afyzhub.ui.chat

import com.afyzfur.afyzhub.ui.theme.*

import com.afyzfur.afyzhub.data.image.ChatImages
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.ActivityNotFoundException
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import android.net.Uri
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import com.afyzfur.afyzhub.ui.components.IconThinking
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import com.afyzfur.afyzhub.ui.components.ModelIcon
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Shadow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import com.afyzfur.afyzhub.ui.components.glassSource
import com.afyzfur.afyzhub.ui.components.GlassPlate
import com.afyzfur.afyzhub.ui.components.LocalGlassEnabled
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens

internal fun inputPlateShape(floating: Boolean, configured: Int): androidx.compose.foundation.shape.RoundedCornerShape {
    val radius=(configured.takeIf { it>=0 } ?: if(floating) 24 else 28).dp
    return if(floating) androidx.compose.foundation.shape.RoundedCornerShape(radius)
        else androidx.compose.foundation.shape.RoundedCornerShape(topStart=radius,topEnd=radius)
}

/** 聊天输入区，上排编辑文字，下排显示模型与思考等控件。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    providerLabel: String,
    isLoading: Boolean,
    /** 进行中的具体阶段文字。为空时显示提供商名 */
    statusLabel: String = "",
    /** 点击左下角的模型区域，打开模型切换页 */
    onPickModel: () -> Unit = {},
    /** 当前模型名，用于显示模型图标 */
    modelName: String = "",
    /** Native thinking controls. */
    thinkingEnabled: Boolean = false,
    thinkingEffort: ThinkingEffort = ThinkingEffort.DEFAULT,
    onOpenThinkingSettings: () -> Unit = {},
    transparent: Boolean = false,
    /** 透视强度，0 为不透明。开启 [transparent] 或 [deepSeeThrough] 时生效 */
    seeThrough: Float = 0.35f,
    /**
     * 是否悬浮样式。
     *
     * 悬浮式四周留边、四角全圆、不贴屏幕底边；通栏式铺满宽度、只圆
     * 上方两角。悬浮式露出的背景更多，透视的效果也更明显。
     */
    floating: Boolean = false,
    /**
     * 是否增强透视。
     *
     * 关闭时只让底色半透，文字与图标保持不透明，透上来的是背景图；
     * 开启时底层允许透出背后压着的消息；文字、光标与控件保持不透明。
     */
    deepSeeThrough: Boolean = false,
    /**
     * 报告输入栏本体的高度（不含悬浮式的外留白）。
     *
     * 由本组件报告而非在调用侧反推：调用侧只能量到"错误条 + 撤回条 +
     * 输入栏"的总高，而且悬浮式的外留白与导航栏内边距都混在里面，
     * 减不干净。列表要让位的恰恰只有本体这一段
     */
    onBodyHeightChange: (Dp) -> Unit = {},
    focusRequestToken: Int = 0,
    previewOnly: Boolean = false,
    previewExpanded: Boolean = false,
    applyWindowInsets: Boolean = true,
    modifier: Modifier = Modifier,
    onSurfacePositioned: (LayoutCoordinates) -> Unit = {},
    conversationKey: Long? = null,
    imageGenerationMode: Boolean = false,
    onExpandedChange: (Boolean) -> Unit = {}
) {
    val reportBounds = LocalInputSurfaceBounds.current
    androidx.compose.runtime.DisposableEffect(reportBounds) { onDispose { reportBounds(null) } }
    val density = LocalDensity.current
    val feedbackView = androidx.compose.ui.platform.LocalView.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var hasFocus by remember { mutableStateOf(false) }
    val imeVisibleState = rememberUpdatedState(WindowInsets.isImeVisible)
    LaunchedEffect(focusRequestToken, previewOnly) {
        if (previewOnly) return@LaunchedEffect
        when {
            focusRequestToken > 0 -> {
                // Let the gesture's state/layout update reach a frame before issuing IME work.
                // A reverse hide command cancels this wait rather than flashing show then hide.
                withFrameNanos { }
                if (!hasFocus) {
                    // Legacy String BasicTextField already shows IME when focus is acquired.
                    // Do not issue a second show() after requestFocus().
                    focusRequester.requestFocus()
                } else if (!imeVisibleState.value) {
                    keyboardController?.show()
                }
            }
            focusRequestToken < 0 -> keyboardController?.hide()
        }
    }
    val context = LocalContext.current
    val importScope = rememberCoroutineScope()
    val latestValue by rememberUpdatedState(value)
    val latestChange by rememberUpdatedState(onValueChange)
    val latestKey by rememberUpdatedState(conversationKey)
    val latestLoading by rememberUpdatedState(isLoading)
    var importing by remember { mutableStateOf(false) }
    var attachmentError by remember(conversationKey) { mutableStateOf<String?>(null) }
    var pickerKey by rememberSaveable { mutableStateOf<Long?>(null) }
    var attachmentMenu by remember(conversationKey) { mutableStateOf(false) }
    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val attachments = remember(value) { ChatImages.attachments(value) }
    val latestAttachments by rememberUpdatedState(attachments)
    val unsupported = if (imageGenerationMode && attachments.any { !it.isImage })
        "生图模式只支持图片，请移除文件或视频" else null
    fun importAttachments(uris: List<Uri>, kind: String, camera: Uri? = null) {
        if (uris.isEmpty() || importing || pickerKey != latestKey || latestLoading) {
            camera?.let { context.contentResolver.delete(it, null, null) }
            return
        }
        val origin = latestKey
        importing = true
        attachmentError = null
        importScope.launch {
            val imported = mutableListOf<ChatImages.Attachment>()
            try {
                require(uris.size + ChatImages.attachments(latestValue).size <= 4) { "每条消息最多添加 4 个附件" }
                uris.forEach { uri ->
                    imported += if (kind == "image") {
                        ChatImages.Attachment(ChatImages.import(context, uri), "jpg", "图片附件")
                    } else ChatImages.importFile(context, uri, video = kind == "video")
                }
                if (origin == latestKey && !latestLoading) {
                    val combined = ChatImages.attachments(latestValue) + imported
                    require(combined.size <= 4) { "每条消息最多添加 4 个附件" }
                    latestChange(ChatImages.draft(ChatImages.editableText(latestValue), combined))
                    imported.clear()
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { if (origin == latestKey) attachmentError = e.message ?: "附件添加失败，请重试" }
            finally {
                imported.forEach { it.file().delete() }
                importing = false
                camera?.let { context.contentResolver.delete(it, null, null) }
            }
        }
    }
    val cameraPicker = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        cameraUri = null
        if (uri != null) importAttachments(if (ok) listOf(uri) else emptyList(), "image", uri)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { importAttachments(it, "image") }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { importAttachments(listOf(it), "file") }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { importAttachments(listOf(it), "video") }
    }
    fun launchPicker(launch: () -> Unit) {
        attachmentMenu = false
        pickerKey = conversationKey
        attachmentError = null
        try {
            launch()
        } catch (e: Exception) {
            cameraUri?.let { context.contentResolver.delete(it, null, null) }
            cameraUri = null
            attachmentError = if (e is ActivityNotFoundException) "未找到可用的相机或文件选择器" else "无法打开附件，请重试"
        }
    }
    val canSend = value.isNotBlank() && !isLoading && !importing && unsupported == null
    var expanded by remember(conversationKey,previewExpanded) { mutableStateOf(previewOnly && previewExpanded) }
    val text = remember(value) { ChatImages.editableText(value) }
    var draft by remember(conversationKey) { mutableStateOf(TextFieldValue(text)) }
    val field = if (draft.text == text) draft else TextFieldValue(text)
    androidx.compose.runtime.SideEffect { if (draft.text != text) draft = field }
    fun edit(next: TextFieldValue) {
        if (isLoading) return
        val changed = next.text != draft.text
        draft = next
        if (changed) latestChange(ChatImages.draft(next.text, latestAttachments))
    }
    val removeAttachment: (String) -> Unit = { id ->
        attachmentError = null
        latestChange(ChatImages.remove(latestValue, id))
    }

    // 强度是"透多少"，alpha 取其反。不设下界：用户把强度拉满时
    // 就该是全透
    val alpha = if (transparent || deepSeeThrough) (1f - seeThrough).coerceIn(0f, 1f) else 1f

    // Transparency belongs to the backing plate, never to the editor/caret/placeholder.
    // Enhanced mode admits message sources while foreground and rim remain readable.
    val look = LocalLook.current
    val tick = look.on("inputTick")
    val surfaceColor = look.ink("inputBg",MaterialTheme.colorScheme.surfaceContainerHigh).let {
        it.copy(alpha = alpha)
    }
    val glass = LocalGlassEnabled.current
    val secondaryControlHeight = secondaryInputControlHeight()
    var plateDragged by remember(glass) { mutableStateOf(false) }
    val transmission = when {
        transparent || deepSeeThrough -> seeThrough
        glass -> 0.35f
        else -> 0f
    }
    val colors = MaterialTheme.colorScheme
    // Blend opaque foreground tones, not their alpha: moving over another part of the
    // wallpaper when the IME opens must not recolour the text or toolbar.
    val base = look.ink("inputBg",colors.surfaceContainerHigh)
    val ink = look.ink("editInk",lerp(lerp(colors.onSurface, colors.onSurfaceVariant, 0.42f), base, 0.035f))
    val toolInk = look.ink("icon",lerp(ink, base, 0.08f))
    val hintInk = look.ink("hint",lerp(ink, base, if (base.luminance() < 0.5f) 0.14f else 0.18f))
    val accentInk = lerp(toolInk, colors.primary, 0.18f)
    val caret = look.ink("cursor",lerp(colors.primary, toolInk, 0.32f))
    val selection = remember(caret,look) {
        TextSelectionColors(handleColor = look.ink("handle",caret), backgroundColor = look.ink("selection",caret.copy(alpha = 0.24f)))
    }
    val inputShadow = if(LocalPanelAppearance.current.hasBackgroundImage)
        wallpaperShadow(ink, ((transmission - .55f) / .45f).coerceIn(0f,1f))
    else if (transmission <= .65f) Shadow.None else Shadow(
        color=colors.surface.copy(alpha=(transmission-.65f)*.5f),blurRadius=with(density) { 1.5.dp.toPx() })
    val editorStyle = lookStyle("edit",MaterialTheme.typography.bodyLarge).copy(
        color = ink, fontWeight = FontWeight.Normal, shadow = inputShadow
    )
    val hint = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_a274f5f3a0f0)

    val containerShape = inputPlateShape(floating,look.n("inputRadius"))
    val windowHeight = if(previewExpanded) 720.dp else androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.let {
        with(density) { it.toDp() }
    }
    val expandedHeight = (windowHeight * look.fraction("expanded")).coerceAtLeast(144.dp)
    val margin = look.n("inputX").takeIf { it>=0 } ?: if(floating) 12 else 0
    val bottomGap = look.n("inputY").takeIf { it>=0 } ?: if(floating) 8 else 0
    val editorBack = com.afyzfur.afyzhub.ui.localBack(expanded && !previewOnly && !WindowInsets.isImeVisible) { expanded = false }
    val resizeMillis = if(previewOnly) 0 else com.afyzfur.afyzhub.ui.motionMillis(215)
    val rise = if (expanded) 1f else 0f
    val expansion = animateFloatAsState(rise,tween(resizeMillis),label="editor-expansion")
    val resizing by remember { androidx.compose.runtime.derivedStateOf { expansion.value > 0f } }
    val tall = expanded || resizing
    val collapsed = remember(conversationKey) { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(tall) { onExpandedChange(tall) }
    LaunchedEffect(isLoading) { if (isLoading) expanded = false }
    // The outer box only sets the floating margins.
    Box(
        modifier = modifier.fillMaxWidth().then(editorBack).then(if(floating && applyWindowInsets) Modifier.navigationBarsPadding() else Modifier)
            .padding(start=margin.dp,end=margin.dp,top=if(floating) 8.dp else 0.dp,bottom=bottomGap.dp)
    ) {
        GlassPlate(
            shape = containerShape,
            transparency = transmission,
            enhanced = deepSeeThrough, sourceLimit = if (deepSeeThrough) 2f else 1f,
            interactionEnabled = !previewOnly,
            onContactChange = { if (it) plateDragged = false },
            onDrag = { plateDragged = true },
            modifier = Modifier.fillMaxWidth()
                .testTag("chat-input-surface")
                .onGloballyPositioned { coordinates ->
                    reportBounds(androidx.compose.ui.geometry.Rect(coordinates.positionOnScreen(),
                        androidx.compose.ui.geometry.Size(coordinates.size.width.toFloat(), coordinates.size.height.toFloat())))
                    onSurfacePositioned(coordinates)
                }
                .graphicsLayer {
                    // Control colors stay opaque and identical in both transparency modes.
                    this.alpha = 1f
                    shape = containerShape
                    // Glass owns its clip inside the moving layer; an outer clip cuts off drag travel.
                    clip = !glass
                }
                .glassSource(2f)
                .then(if (glass) Modifier else Modifier.background(surfaceColor, containerShape))
        ) {
        // 导航栏内边距加在容器内部，使容器背景延伸到屏幕底边，
        // 而内容不被系统手势区域压住
        Column(
            modifier = Modifier
                .then(if (glass) Modifier.clip(containerShape) else Modifier)
                // Read the same progress in measurement and in the icon layer. The
                // editor gets its real intermediate constraints, never a clipped final layout.
                .layout { child, limits ->
                    val fraction = expansion.value
                    val measured = if (!tall) {
                        child.measure(limits).also { collapsed.intValue = it.height }
                    } else {
                        val from = collapsed.intValue.takeIf { it>0 } ?: 100.dp.roundToPx()
                        // The toolbar and attachment strip share this budget. Expanding
                        // must never make a multi-line editor smaller than it was.
                        val line=editorStyle.lineHeight.roundToPx()
                        val to = maxOf(expandedHeight.roundToPx(),from+line)
                        val h = limits.constrainHeight(androidx.compose.ui.util.lerp(from,to,fraction))
                        child.measure(limits.copy(minHeight=h,maxHeight=h))
                    }
                    layout(measured.width,measured.height) { measured.place(0,0) }
                }
                .padding(top = 4.dp)
                // 只测量输入栏本体，不把悬浮式外部留白计入列表让位。
                .onSizeChanged { size ->
                    onBodyHeightChange(with(density) { size.height.toDp() })
                }
                .then(if (floating || !applyWindowInsets) Modifier else Modifier.navigationBarsPadding())
        ) {

            ChatImageStrip(value, if (isLoading || importing || previewOnly) null else removeAttachment)
            if (importing || attachmentError != null || unsupported != null) Text(
                text = if (importing) "正在处理附件…" else unsupported ?: attachmentError.orEmpty(),
                color = if (importing) ink else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelMedium.copy(shadow = inputShadow),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            // 上层：文本输入。用 BasicTextField 而非 TextField，
            // 后者自带的 label / indicator / 内边距无法与容器化布局对齐
            Row(Modifier.fillMaxWidth().then(if (tall) Modifier.weight(1f) else Modifier).padding(end = 8.dp)) {
                CompositionLocalProvider(LocalTextSelectionColors provides selection) {
                    BasicTextField(
                        value = field,
                        onValueChange = ::edit,
                        enabled = !isLoading && !previewOnly,
                        textStyle = editorStyle,
                        cursorBrush = SolidColor(caret),
                        maxLines = if (tall) Int.MAX_VALUE else look.n("lines"),
                        modifier = Modifier.weight(1f).then(if (tall) Modifier.fillMaxHeight() else Modifier).testTag("chat-editor")
                            .focusRequester(focusRequester)
                            .onFocusChanged { hasFocus = it.isFocused }
                            .heightIn(min = 44.dp)
                            .padding(start = look.n("inset").dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                        decorationBox = { inner ->
                            Box(propagateMinConstraints = true) {
                                if (field.text.isEmpty()) Text(hint, Modifier.testTag("chat-editor-hint"),
                                    style = editorStyle.copy(color = hintInk))
                                inner()
                            }
                        }
                    )
                }
                Box(Modifier.size(44.dp).testTag(if (expanded) "collapse-editor" else "expand-editor")
                    .inputAction(AppShapeTokens.CircleButton, !previewOnly && !isLoading) {
                        if (!plateDragged) expanded = !expanded
                    }, contentAlignment = Alignment.Center) {
                    val iconSize=22.dp*look.fraction("tool")
                    val iconInk=look.ink("expand",toolInk)
                    Icon(Icons.Default.Fullscreen,if(!expanded) "展开输入栏" else null,
                        Modifier.size(iconSize).graphicsLayer { this.alpha=1f-expansion.value },tint=iconInk)
                    Icon(Icons.Default.FullscreenExit,if(expanded) "收起输入栏" else null,
                        Modifier.size(iconSize).graphicsLayer { this.alpha=expansion.value },tint=iconInk)
                }
            }

            // 下层：功能行
            Row(
                verticalAlignment = Alignment.CenterVertically,
                // 左右边距不相等是刻意的。文本的 20dp 加在 BasicTextField 上，
                // 那是文字基线的边距；而发送键是 44dp 的圆，圆的视觉边缘比
                // 它的布局盒边缘更靠内。两侧都给 20dp 时，圆看起来会比文字
                // 更往里缩。右侧收到 12dp 做光学对齐，让圆的最右点与文字右
                // 边缘看齐
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, bottom = 8.dp)
            ) {
                // 模型与思考只保留图标/文字，不再铺独立底板；发送按钮仍保留强调底色。
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(secondaryControlHeight)
                        .testTag("model-picker-button")
                        .semantics { contentDescription = "切换模型：${modelName.ifBlank { providerLabel }}" }
                        .inputAction(AppShapeTokens.CircleButton, !isLoading && !previewOnly) {
                            if (!plateDragged) { if(tick) feedbackView.selectionTick(); onPickModel() }
                        }
                        .alpha(if (isLoading) 0.5f else 0.94f)
                ) {
                    ModelIcon(modelName = modelName, size = 20.dp*look.fraction("tool"), modifier = Modifier.testTag("model-button-content"), bare = true)
                }

                Spacer(Modifier.width(look.n("toolGap").dp))

                // Reserve attachment and send targets before measuring a long effort label.
                Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically) {
                    ThinkingEffortButton(
                        enabled = !isLoading && !previewOnly,
                        thinkingEnabled = thinkingEnabled,
                        effort = thinkingEffort,
                        controlHeight = secondaryControlHeight,
                        contentColor = look.ink("effort",if (thinkingEnabled) accentInk else hintInk).copy(alpha = if (isLoading) 0.5f else 1f),
                        textShadow = inputShadow,
                        onClick = { if (!plateDragged) { if(tick) feedbackView.selectionTick(); onOpenThinkingSettings() } }
                    )
                    Spacer(Modifier.width(look.n("toolGap").dp))
                    if (statusLabel.isNotEmpty()) Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium.copy(shadow = inputShadow),
                        color = accentInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
                Box {
                    val canAttach = !isLoading && !importing && attachments.size < 4
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(40.dp).testTag("attach-menu-button")
                            .inputAction(AppShapeTokens.CircleButton, canAttach && !previewOnly) {
                                if (!plateDragged) {
                                    if(tick) feedbackView.selectionTick()
                                    attachmentMenu = true
                                }
                            }
                            .alpha(if (canAttach) 1f else 0.38f)
                    ) {
                        Icon(Icons.Default.Add, "添加附件", Modifier.size(24.dp*look.fraction("tool")).testTag("attach-button-content"), tint = look.ink("plus",toolInk))
                    }
                    DropdownMenu(
                        expanded = attachmentMenu,
                        onDismissRequest = { attachmentMenu = false },
                        shape = MaterialTheme.shapes.large,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shadowElevation = 3.dp
                    ) {
                        DropdownMenuItem(
                            text = { Text("图片") },
                            leadingIcon = { Icon(Icons.Default.Image, null) },
                            onClick = { launchPicker { picker.launch("image/*") } }
                        )
                        DropdownMenuItem(
                            text = { Text("视频") },
                            leadingIcon = { Icon(Icons.Default.Videocam, null) },
                            enabled = !imageGenerationMode,
                            onClick = { launchPicker { videoPicker.launch(arrayOf("video/*")) } }
                        )
                        DropdownMenuItem(
                            text = { Text("拍照") },
                            leadingIcon = { Icon(Icons.Default.CameraAlt, null) },
                            onClick = { launchPicker {
                                val file = File(context.cacheDir, "shared_images").apply { mkdirs() }
                                    .resolve("camera-${java.util.UUID.randomUUID()}.jpg")
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.images", file)
                                cameraUri = uri
                                cameraPicker.launch(uri)
                            } }
                        )
                        DropdownMenuItem(
                            text = { Text("文件") },
                            leadingIcon = { Icon(Icons.Default.AttachFile, null) },
                            enabled = !imageGenerationMode,
                            onClick = { launchPicker { filePicker.launch(arrayOf("*/*")) } }
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                SendButton(
                    canSend = canSend,
                    toolInk = toolInk,
                    isLoading = isLoading,
                    feedbackEnabled = !previewOnly,
                    onSend = { if (!plateDragged) onSend() },
                    onStop = { if (!plateDragged) onStop() }
                )
            }
        }
    }
    }
}

/**
 * 思考程度按钮。
 *
 * 点击打开悬浮设置。在透明底板上通过前景色和档位标签渐变区分开关。
 */
@Composable
private fun ThinkingEffortButton(
    enabled: Boolean,
    thinkingEnabled: Boolean,
    effort: ThinkingEffort,
    controlHeight: Dp,
    contentColor: Color,
    textShadow: Shadow,
    onClick: () -> Unit
) {
    val glass = LocalGlassEnabled.current
    val changeMs = com.afyzfur.afyzhub.ui.motionMillis(150)
    val activeContentColor by animateColorAsState(
        contentColor, animationSpec = tween(changeMs), label = "thinking-content-color"
    )
    Surface(
        color = Color.Transparent,
        contentColor = activeContentColor,
        shape = AppShapeTokens.Pill,
        modifier = Modifier
            .testTag("thinking-effort-button")
            .then(if (glass) Modifier.height(controlHeight) else Modifier.heightIn(min = controlHeight))
            .inputAction(AppShapeTokens.Pill, enabled, onClick)
    ) {
        // Let the shared control height centre the label, including enlarged font metrics.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.testTag("thinking-button-content")
                .padding(horizontal = if (glass) 8.dp else 10.dp, vertical = if (glass) 0.dp else 6.dp)
        ) {
            Icon(
                imageVector = IconThinking,
                contentDescription = null,
                modifier = Modifier.size((if (glass) 16.dp else 18.dp)*LocalLook.current.fraction("tool"))
            )
            // 档名始终显示，包括关闭时。此前关闭态只有一个图标，
            // 既看不出当前是什么状态，点击区域也小得容易点偏
            Spacer(Modifier.width(5.dp))
            Crossfade(targetState = if (thinkingEnabled) effort.id.uppercase() else "OFF",
                animationSpec = tween(changeMs), label = "thinking-label") { label ->
                val style = if (glass) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
                androidx.compose.foundation.text.BasicText(
                    text = label, style = style.copy(shadow = textShadow,color=activeContentColor,fontWeight=FontWeight.Medium),
                    autoSize=androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize=8.sp,maxFontSize=style.fontSize),
                    maxLines = 1, softWrap = false)
            }
        }
    }
}

/**
 * 发送按钮，生成中切换为暂停。
 *
 * 复用同一位置而非另设一个按钮：生成中不可能同时需要发送，
 * 两个功能互斥；就地切换也让用户不必寻找暂停在哪。
 *
 * 不可用时降低对比度而非隐藏，保持布局稳定并暗示"补全输入即可发送"。
 */
@Composable
private fun SendButton(
    canSend: Boolean,
    toolInk: Color,
    isLoading: Boolean,
    feedbackEnabled: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit
) {
    // Keep the action surface opaque even at full transmission. Preview disables clicks,
    // not the visual state of a populated draft.
    val colors = MaterialTheme.colorScheme
    val look=LocalLook.current
    val container = when {
        isLoading -> look.ink("stop",colors.error)
        canSend -> look.ink("send",lerp(colors.primaryContainer, colors.primary, 0.16f))
        else -> lerp(colors.surfaceContainerHigh, toolInk, 0.12f)
    }
    val content = when {
        isLoading -> colors.onError
        canSend -> look.ink("arrow",lerp(colors.onPrimaryContainer, toolInk, 0.55f))
        else -> lerp(toolInk, container, 0.32f)
    }

    val glass = LocalGlassEnabled.current
    val buttonSize = if (glass) maxOf(42.dp, secondaryInputControlHeight() + 8.dp) else 44.dp
    Box(Modifier.size(buttonSize).testTag("send-button")
        .inputAction(AppShapeTokens.CircleButton, feedbackEnabled && (isLoading || canSend),
            if (isLoading) onStop else onSend)
        .background(container), contentAlignment = Alignment.Center) {
            if (isLoading) {
                // 方块而非图标：material-icons-core 里没有 stop 图标，
                // 而实心方块是停止的通用表意，也不需要额外依赖
                Box(
                    modifier = Modifier
                        .testTag("stop-button-content")
                        .size(if (glass) 13.dp else 14.dp)
                        .background(content, AppShapeTokens.StopSquare)
                )
            } else {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_1214d633a448),
                    tint = content,
                    modifier = Modifier.testTag("send-button-content").size((if (glass) 19.dp else 20.dp)*look.fraction("tool"))
                )
            }
    }
}

/** Local feedback only. The parent plate owns all translation and spring motion. */
@Composable
private fun Modifier.inputAction(shape: Shape, enabled: Boolean, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.955f else 1f,
        tween(com.afyzfur.afyzhub.ui.motionMillis(if (pressed) 85 else 135)), label = "input-press")
    val feedback = MaterialTheme.colorScheme.onSurface
    return graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(shape)
        .drawWithContent {
            drawContent()
            drawRect(feedback, alpha = (1f - scale) * .85f)
        }
        .clickable(interactionSource = source, indication = null,
            enabled = enabled, role = Role.Button, onClick = onClick)
}

/** Shared visible height keeps the model circle and effort capsule on one rhythm.
 * Respect enlarged text instead of forcing its line box into a clipped fixed height. */
@Composable
private fun secondaryInputControlHeight(): Dp {
    val lineHeight = MaterialTheme.typography.labelMedium.lineHeight
    return with(LocalDensity.current) { maxOf(34.dp, lineHeight.toDp() + 10.dp) }
}

/** Let Android honour the user's system haptic settings. Only committed clicks
 * or actual detent changes call this; no ripple, brightness pulse or raw vibration. */
internal fun android.view.View.selectionTick() {
    if (isAttachedToWindow && isHapticFeedbackEnabled) {
        performHapticFeedback(if (android.os.Build.VERSION.SDK_INT >= 34)
            android.view.HapticFeedbackConstants.SEGMENT_TICK
        else android.view.HapticFeedbackConstants.CLOCK_TICK)
    }
}
