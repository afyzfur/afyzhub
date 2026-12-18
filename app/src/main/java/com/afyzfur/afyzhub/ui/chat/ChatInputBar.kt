package com.afyzfur.afyzhub.ui.chat

import com.afyzfur.afyzhub.data.image.ChatImages
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import com.afyzfur.afyzhub.ui.components.glassControl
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

/** 聊天输入区，上排编辑文字，下排显示模型、思考程度和发送控件。 */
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
    applyWindowInsets: Boolean = true,
    modifier: Modifier = Modifier,
    onSurfacePositioned: (LayoutCoordinates) -> Unit = {},
    conversationKey: Long? = null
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
    var imageError by remember { mutableStateOf<String?>(null) }
    var pickerKey by remember { mutableStateOf<Long?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty() && !importing && pickerKey == latestKey && !latestLoading) {
            val origin = latestKey
            val room = 4 - ChatImages.ids(latestValue).size
            if (uris.size > room) {
                imageError = "每条消息最多添加 4 张图片"
            } else {
                importing = true
                imageError = null
                importScope.launch {
                    val imported = mutableListOf<String>()
                    try {
                        uris.forEach { imported += ChatImages.import(context, it) }
                        if (origin == latestKey && !latestLoading) {
                            latestChange(latestValue + "\n" + imported.joinToString("\n") { ChatImages.reference(it) })
                            imported.clear()
                        }
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { imageError = e.message ?: "图片添加失败，请重试" }
                    finally {
                        imported.forEach { ChatImages.file(it).delete() }
                        importing = false
                    }
                }
            }
        }
    }
    val canSend = value.isNotBlank() && !isLoading && !importing

    // 强度是"透多少"，alpha 取其反。不设下界：用户把强度拉满时
    // 就该是全透
    val alpha = if (transparent || deepSeeThrough) (1f - seeThrough).coerceIn(0f, 1f) else 1f

    // Transparency belongs to the backing plate, never to the editor/caret/placeholder.
    // Enhanced mode admits message sources while foreground and rim remain readable.
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh.let {
        it.copy(alpha = alpha)
    }
    val glass = LocalGlassEnabled.current
    val secondaryControlHeight = secondaryInputControlHeight()
    var controlContact by remember { mutableStateOf(false) }
    var modelDragged by remember { mutableStateOf(false) }
    // A small glyph-local shadow protects text against busy wallpaper without fogging the plate.
    val inputShadow = if (transparent || deepSeeThrough || glass) androidx.compose.ui.graphics.Shadow(
        color = if (MaterialTheme.colorScheme.onSurface.luminance() > 0.5f)
            Color.Black.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.8f),
        offset = androidx.compose.ui.geometry.Offset.Zero,
        blurRadius = with(density) { 1.5.dp.toPx() }
    ) else androidx.compose.ui.graphics.Shadow.None

    val containerShape = if (floating) {
        AppShapeTokens.FloatingInputContainer
    } else {
        AppShapeTokens.InputContainer
    }
    // The outer box only sets the floating margins.
    Box(
        modifier = modifier.fillMaxWidth().then(
            if (floating) Modifier
                .then(if (applyWindowInsets) Modifier.navigationBarsPadding() else Modifier)
                .padding(horizontal = 12.dp, vertical = 8.dp)
            else Modifier
        )
    ) {
        GlassPlate(
            shape = containerShape,
            transparency = if (transparent || deepSeeThrough) seeThrough else 0.35f,
            enhanced = deepSeeThrough, sourceLimit = if (deepSeeThrough) 2f else 1f, dragLimit = 12.dp,
            dragSuppressed = controlContact, interactionEnabled = !previewOnly,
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
                .padding(top = 4.dp)
                // 只测量输入栏本体，不把悬浮式外部留白计入列表让位。
                .onSizeChanged { size ->
                    onBodyHeightChange(with(density) { size.height.toDp() })
                }
                .then(if (floating || !applyWindowInsets) Modifier else Modifier.navigationBarsPadding())
        ) {

            ChatImageStrip(value, if (isLoading || importing || previewOnly) null else { id ->
                onValueChange(ChatImages.remove(value, id))
            })
            if (importing || imageError != null) Text(
                text = if (importing) "正在处理图片…" else imageError.orEmpty(),
                color = if (imageError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            // 上层：文本输入。用 BasicTextField 而非 TextField，
            // 后者自带的 label / indicator / 内边距无法与容器化布局对齐
            BasicTextField(
                value = ChatImages.editableText(value),
                onValueChange = { text ->
                    val images = ChatImages.ids(value)
                    onValueChange(if (images.isEmpty()) text else text + "\n" + images.joinToString("\n") { ChatImages.reference(it) })
                },
                enabled = !isLoading && !previewOnly,
                textStyle = LocalTextStyle.current.merge(
                    MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface, shadow = inputShadow
                    )
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { hasFocus = it.isFocused }
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                decorationBox = { innerTextField ->
                    if (ChatImages.editableText(value).isEmpty()) {
                        Text(
                            text = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_a274f5f3a0f0),
                            style = MaterialTheme.typography.bodyLarge.copy(shadow = inputShadow),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    innerTextField()
                }
            )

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
                IconButton(
                    onClick = { pickerKey = conversationKey; picker.launch("image/*") },
                    enabled = !isLoading && !importing && !previewOnly && ChatImages.ids(value).size < 4,
                    modifier = Modifier.size(34.dp).testTag("attach-image-button")
                ) { Icon(Icons.Default.Add, "添加图片附件", modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(4.dp))
                // 最左是模型图标，其次思考程度，与 statusLabel 同一行。
                // 把"以什么模型、想多久"放在离发送键最远的一侧：
                // 它们是发送前要确认的信息，不该和发送键挤在一起误触
                // 图标合成一个可点区域，直通模型切换页。此前要换模型
                // 得走设置 → API 配置 → 进某组 → 找到模型区，而换模型是
                // 聊天时最频繁的操作，值得一个就近入口。
                // 生成中禁用：这次请求已经带着旧模型发出去了
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    modifier = Modifier
                        .testTag("model-picker-button")
                        .inputControlGlass(AppShapeTokens.CircleButton, androidx.compose.ui.graphics.lerp(
                            MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.primaryContainer, 0.32f),
                            !isLoading && !previewOnly,
                            onContactChange = { controlContact = it; if (it) modelDragged = false },
                            onDrag = { modelDragged = true })
                        .then(if (glass) Modifier.size(secondaryControlHeight) else Modifier.clip(AppShapeTokens.CircleButton))
                        .clip(AppShapeTokens.CircleButton)
                        .clickable(interactionSource = remember { MutableInteractionSource() },
                            indication = if (glass) null else androidx.compose.material3.ripple(), enabled = !isLoading && !previewOnly, onClick = { if (!glass || !modelDragged) {
                                feedbackView.selectionTick()
                                onPickModel()
                            } })
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Box(Modifier.testTag("model-button-content"), contentAlignment = Alignment.Center) {
                        ModelIcon(modelName = modelName, size = 18.dp)
                    }
                }

                Spacer(Modifier.width(8.dp))

                ThinkingEffortButton(
                    enabled = !isLoading && !previewOnly,
                    thinkingEnabled = thinkingEnabled,
                    effort = thinkingEffort,
                    controlHeight = secondaryControlHeight,
                    // 生成中不允许改：这次请求已经发出，改了会让人
                    // 以为对当前回复生效
                    onClick = { feedbackView.selectionTick(); onOpenThinkingSettings() },
                    onContactChange = { controlContact = it }
                )

                Spacer(Modifier.width(8.dp))

                // 这里仅显示生成阶段，空闲时不占位。
                if (statusLabel.isNotEmpty()) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
                // 单个带 weight 的 Spacer 吃掉剩余宽度。此前这里是
                // 文字带 weight(1f, fill = false) 再跟一个 Box(weight(1f))，
                // 两个 weight 争抢剩余空间，Row 的高度与基线对齐都被打乱，
                // 发送键因此偏离左侧那一行
                Spacer(modifier = Modifier.weight(1f))
                SendButton(
                    canSend = canSend && !previewOnly,
                    isLoading = isLoading,
                    feedbackEnabled = !previewOnly,
                    onSend = onSend,
                    onStop = onStop,
                    onContactChange = { controlContact = it }
                )
            }
        }
    }
    }
}

/**
 * 思考程度按钮。
 *
 * 点击打开悬浮设置。开/关保留统一强调底色，仅文字对比度和档位标签
 * 以短渐变区分，避免 OFF 边框突然出现。
 */
@Composable
private fun ThinkingEffortButton(
    enabled: Boolean,
    thinkingEnabled: Boolean,
    effort: ThinkingEffort,
    controlHeight: Dp,
    onClick: () -> Unit,
    onContactChange: (Boolean) -> Unit = {}
) {
    var dragged by remember { mutableStateOf(false) }
    val active = thinkingEnabled

    val glass = LocalGlassEnabled.current
    val activeColor by animateColorAsState(
        if (!glass || active) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.lerp(
            MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surfaceContainerHigh, 0.40f),
        animationSpec = tween(150), label = "thinking-surface-color")
    val activeContentColor by animateColorAsState(
        if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
        animationSpec = tween(150), label = "thinking-content-color"
    )


    Surface(
        color = if (glass) Color.Transparent else activeColor,
        contentColor = activeContentColor,
        shape = AppShapeTokens.Pill,
        border = null,
        modifier = Modifier
            .testTag("thinking-effort-button")
            .then(if (glass) Modifier.height(controlHeight) else Modifier)
            .inputControlGlass(AppShapeTokens.Pill, activeColor, enabled,
                { onContactChange(it); if (it) dragged = false }, { dragged = true })
            .alpha(if (enabled) 1f else 0.5f)
            .clip(AppShapeTokens.Pill)
            .clickable(interactionSource = remember { MutableInteractionSource() },
                indication = if (glass) null else androidx.compose.material3.ripple(), enabled = enabled,
                role = androidx.compose.ui.semantics.Role.Button) { if (!dragged) onClick() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.testTag("thinking-button-content")
                .padding(horizontal = if (glass) 8.dp else 10.dp, vertical = if (glass) 5.dp else 6.dp)
        ) {
            Icon(
                imageVector = IconThinking,
                contentDescription = null,
                modifier = Modifier.size(if (glass) 16.dp else 18.dp)
            )
            // 档名始终显示，包括关闭时。此前关闭态只有一个图标，
            // 既看不出当前是什么状态，点击区域也小得容易点偏
            Spacer(Modifier.width(5.dp))
            Crossfade(targetState = if (thinkingEnabled) effort.id.uppercase() else "OFF",
                animationSpec = tween(150), label = "thinking-label") { label ->
                Text(text = label, style = if (glass) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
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
    isLoading: Boolean,
    feedbackEnabled: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onContactChange: (Boolean) -> Unit = {}
) {
    var dragged by remember { mutableStateOf(false) }
    // 暂停用 error 色：它是一个中断性操作，与发送的正向语义相反，
    // 用主色会让两种状态难以区分
    val container = when {
        isLoading -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val content = when {
        isLoading -> MaterialTheme.colorScheme.onError
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    val glass = LocalGlassEnabled.current
    val buttonSize = if (glass) maxOf(42.dp, secondaryInputControlHeight() + 8.dp) else 44.dp
    Surface(
        color = if (glass) Color.Transparent else container,
        shape = AppShapeTokens.CircleButton,
        modifier = Modifier.size(buttonSize).testTag("send-button")
            // Drag feedback stays enabled on the disabled-empty send action; only click remains gated.
            .inputControlGlass(AppShapeTokens.CircleButton, container, feedbackEnabled,
                { onContactChange(it); if (it) dragged = false }, { dragged = true })
    ) {
        // Click availability is independent of decorative drag; empty input stays unsendable.
        // Use the exact visual circle for feedback instead of a second, larger ripple layer.
        Box(Modifier.size(buttonSize).clip(AppShapeTokens.CircleButton)
            .clickable(interactionSource = remember { MutableInteractionSource() },
                indication = if (glass) null else androidx.compose.material3.ripple(),
                enabled = isLoading || canSend, role = androidx.compose.ui.semantics.Role.Button) {
                if (!dragged) { if (isLoading) onStop() else onSend() }
            }, contentAlignment = Alignment.Center) {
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
                    modifier = Modifier.testTag("send-button-content").size(if (glass) 19.dp else 20.dp)
                )
            }
        }
    }
}

/** Same material and finger response as the input plate, scaled to a small control.
 * The skin deforms, while icons and labels translate rigidly. No extra Haze sources.
 */
@Composable
private fun Modifier.inputControlGlass(shape: androidx.compose.ui.graphics.Shape,
    tint: Color, enabled: Boolean, onContactChange: (Boolean) -> Unit, onDrag: () -> Unit = {}): Modifier {
    if (!LocalGlassEnabled.current) return this
    // All three input actions share one tonal skin. Theme colors carry contrast;
    // highlight and shade strength stay identical in light and dark palettes.
    val top = androidx.compose.ui.graphics.lerp(tint, Color.White, 0.12f)
    val bottom = androidx.compose.ui.graphics.lerp(tint, Color.Black, 0.06f)
    return glassControl(shape, tint, enabled, onContactChange, onDrag,
        paintSurface = false, activateOnDrag = true)
        .then(Modifier.background(androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(top, tint, bottom)), shape))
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
