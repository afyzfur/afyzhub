package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import com.afyzfur.afyzhub.ui.components.ModelIcon
import com.afyzfur.afyzhub.ui.settings.ApiProfilesViewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import com.afyzfur.afyzhub.ui.components.glassSource
import com.afyzfur.afyzhub.ui.components.condensedGlass
import com.afyzfur.afyzhub.ui.components.LocalGlassEnabled
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.afyzfur.afyzhub.data.settings.ChatAppearance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.afyzfur.afyzhub.domain.model.SendPhase
import com.afyzfur.afyzhub.ui.components.ChatBackgroundLayer
import com.afyzfur.afyzhub.data.settings.MessageDisplayOptions
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import com.afyzfur.afyzhub.domain.model.Message
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import androidx.compose.animation.core.animate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.toSize
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.geometry.Rect
import org.koin.androidx.compose.koinViewModel

/**
 * 聊天页主体内容，与抽屉解耦。
 *
 * 阶段 3 改动：
 * - 顶栏为分离的抽屉圆泡与会话标题胶囊，有摘要时在标题下方显示
 * - 空会话交给 EmptyChatContent，不再是一行灰字
 * - 消息渲染交给 MessageBlock，助手消息全宽
 * - 输入区交给 ChatInputBar，单一圆角容器
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatContent(
    title: String?,
    providerLabel: String,
    modelName: String,
    searchEngine: String,
    thinkingEnabled: Boolean,
    thinkingEffort: ThinkingEffort,
    onOpenThinkingSettings: () -> Unit,
    appearance: ChatAppearance,
    quickPrompts: List<String>,
    shufflePrompts: Boolean,
    memoryTopics: List<String> = emptyList(),
    displayOptions: MessageDisplayOptions,
    searchOpacity: Float = 1f,
    thinkingOpacity: Float = 1f,
    bodyOpacity: Float = 1f,
    messages: List<Message>,
    isLoading: Boolean,
    sendPhase: SendPhase,
    error: String?,
    listState: LazyListState,
    focusRequestToken: Int,
    inputText: String,
    onInputChange: (String) -> Unit,
    onOpenDrawer: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    /** 点输入栏左下角的模型区域 */
    onPickModel: () -> Unit,
    /** 打开应用内浏览器 */
    onOpenBrowser: (String) -> Unit,
    /** 可撤回的删除，非空时在输入栏上方显示提示 */
    undoable: UndoableRemoval? = null,
    onUndoRemoval: () -> Unit = {},
    onDismissUndo: () -> Unit = {},
    onLongPress: (Message) -> Unit,
    onRetry: (Long) -> Unit,
    onClearError: () -> Unit,
    onTopBarBounds: (Rect?) -> Unit = {},
    summary: String? = null,
    conversationId: Long? = null,
    imageGenerationMode: Boolean = false,
    onRegenerate: (Long) -> Unit = {},
    onVersion: (Long) -> Unit = {},
    translate: suspend (Long) -> String = { error("无法翻译") }
) {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val speech = remember(conversationId) { ReplySpeech(context) }
    // Keep a version's translation across lazy item disposal and branch switches.
    val translations = remember(conversationId) { mutableMapOf<Long,ReplyTranslation>() }
    val translationScope = key(conversationId) { rememberCoroutineScope() }
    DisposableEffect(speech) { onDispose { speech.stop() } }
    LaunchedEffect(messages, speech) {
        val id = speech.speaking
        if (id != null && messages.none { it.id == id }) speech.stop()
    }
    DisposableEffect(onTopBarBounds) { onDispose { onTopBarBounds(null) } }
    var readingTitle by remember(conversationId) { mutableStateOf(false) }
    if (readingTitle) {
        ConversationTextDialog(title?.takeIf { it.isNotBlank() } ?: "AfyzHub", summary.orEmpty()) {
            readingTitle = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 背景图铺满整个页面（含系统栏区域）。图片与效果的组合逻辑
        val look = com.afyzfur.afyzhub.ui.theme.LocalLook.current
        val transparentCanvas = appearance.hasBackgroundImage || look[look.side+"bg"] !in listOf("跟随主题","图片")
        val maxContent = look.n("maxWidth")
        val extra = if(maxContent==0) 0.dp else ((androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp-maxContent)/2).coerceAtLeast(0).dp
        val edge = maxOf(look.n("edge").dp,extra)
        // 收在 ChatBackgroundLayer 里，设置页的预览用的是同一个组件，
        // 因此预览所见即此处所得
        ChatBackgroundLayer(
            appearance = appearance,
            modifier = Modifier.fillMaxSize().glassSource(0f)
        )

        Scaffold(
            // 有背景图时容器透明，让下层的图片透出；
            // 顶栏与输入框自身的色阶仍然保留，否则文字会直接压在图上
            containerColor = if (transparentCanvas) {
                Color.Transparent
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            // Scaffold/TopAppBar stay stable during IME animation. The content region below
            // consumes animated IME insets directly; no second tween or delayed height state.
            modifier = Modifier.fillMaxSize(),
            // 底部 inset 交给输入框自己处理，使其背景能延伸到屏幕底边。
            // 若保留默认值，Scaffold 与输入框会各加一次导航栏内边距
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
            ),
            topBar = {
                ChatBubbleTopBar(
                    modifier = Modifier.onGloballyPositioned { coordinates ->
                        onTopBarBounds(Rect(coordinates.positionOnScreen(), coordinates.size.toSize()))
                    },
                    title = title,
                    summary = summary,
                    conversationId = conversationId,
                    transparent = appearance.transparentTopBar,
                    onOpenDrawer = onOpenDrawer,
                    onReadTitle = { readingTitle = true }
                )
            }
        ) { paddingValues ->
            // Scaffold measures both bubbles and the safe top inset. Reserve that
            // height ONCE in the scrollable content, never clip the viewport there.
            val topSpace = paddingValues.calculateTopPadding()
            val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
            var inputBarHeight by remember { mutableStateOf(0.dp) }
            var expanded by remember(conversationId) { mutableStateOf(false) }
            val density = LocalDensity.current
            var inputSurfaceBounds by remember { mutableStateOf<Rect?>(null) }
            var messageViewportOrigin by remember { mutableStateOf(Offset.Zero) }
            val tailId = messages.lastOrNull()?.takeUnless { it.isFromUser }?.id
            val reading = remember(listState, conversationId, tailId) { ReadingAnchor(listState) }
            val overlayInput = appearance.inputBarFloating || appearance.inputBarDeepSeeThrough || appearance.condensedGlass
            val clipAtInputSurface = overlayInput && !appearance.inputBarDeepSeeThrough
            // Keep the collapsed baseline as the scroll inset in enhanced mode.
            // Expanding the lens reveals the real list underneath rather than pushing it out.
            var restingHeight by remember(conversationId) { mutableStateOf(0.dp) }
            val listInset=if(appearance.inputBarDeepSeeThrough && expanded && restingHeight>0.dp) minOf(inputBarHeight,restingHeight) else inputBarHeight
            val inputShape = inputPlateShape(appearance.inputBarFloating,look.n("inputRadius"))

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = paddingValues.calculateStartPadding(direction),
                        end = paddingValues.calculateEndPadding(direction),
                        bottom = paddingValues.calculateBottomPadding())
                    // Read system IME insets in the layout phase, on the SAME container
                    // that anchors the input bar and message viewport.
                    .imePadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            bottom = if (overlayInput) 0.dp else inputBarHeight
                        )
                ) {
                if (messages.isEmpty() && !isLoading) {
                    EmptyChatContent(
                        prompts = quickPrompts,
                        shufflePrompts = shufflePrompts,
                        memoryTopics = memoryTopics,
                        hasBackgroundImage = appearance.hasBackgroundImage,
                        avoidEditor = expanded || WindowInsets.ime.getBottom(density)>0,
                        modifier = Modifier.weight(1f).padding(
                            top = topSpace,
                            bottom = if (overlayInput) inputBarHeight else 0.dp
                        )
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("chat-message-viewport")
                            .onGloballyPositioned { messageViewportOrigin = it.positionInRoot() }
                            .glassSource(1f)
                            .then(
                                if (clipAtInputSurface) {
                                    Modifier.drawWithCache {
                                            // The list fills the screen. Subtract only the rounded input surface
                                            // so messages can still show in the corners and the bottom gap.
                                            val cutout = inputSurfaceBounds?.takeUnless { it.isEmpty }?.let { bounds ->
                                                val outline = inputShape.createOutline(
                                                    bounds.size, layoutDirection, this
                                                )
                                                Path().apply {
                                                    when (outline) {
                                                        is Outline.Rounded -> addRoundRect(outline.roundRect)
                                                        is Outline.Rectangle -> addRect(outline.rect)
                                                        is Outline.Generic -> addPath(outline.path)
                                                    }
                                                    translate(bounds.topLeft - messageViewportOrigin)
                                                }
                                            }
                                            onDrawWithContent {
                                                if (cutout == null) drawContent()
                                                else clipPath(cutout, ClipOp.Difference) { this@onDrawWithContent.drawContent() }
                                            }
                                        }
                                } else Modifier
                            ),
                        state = listState,
                        // Measure from the newest message so a wrapped line and the
                        // bottom edge move in one layout pass, not two drawn frames.
                        reverseLayout = true,
                        contentPadding = PaddingValues(
                            start = edge,
                            end = edge,
                            top = topSpace + look.n("safeTop").dp,
                            bottom = (if (overlayInput) listInset else 0.dp) + look.n("safeBottom").dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(look.n("gap").dp, Alignment.Top)
                    ) {
                        // A permanent first key keeps the bottom pinned even as new replies are inserted.
                        item(key = "bottom-anchor") { Spacer(Modifier.height(16.dp)) }
                        items(messages.asReversed(), key = { it.id }, contentType = { it.isFromUser }) { message ->
                            val translation = if(message.isFromUser || message.isSending) null else translations.getOrPut(message.id) { ReplyTranslation() }
                            val actionMessage = if(message.isSending && !message.isFromUser) remember(message.id,message.versions) {
                                message.copy(content="")
                            } else message
                            MessageBlock(
                                prepareActions = !message.isFromUser,
                                translationText = translation?.shown,
                                hideTranslation = { translation?.visible = false },
                                modifier = if (message.id != tailId) Modifier else Modifier.onGloballyPositioned { row ->
                                    val limit = inputSurfaceBounds?.top ?: return@onGloballyPositioned
                                    reading.placed(row.positionInRoot().y, row.size.height, limit, message.isSending)
                                },
                                footer = {
                                    ReplyActions(actionMessage, displayOptions, isLoading || actionMessage.isSending, speech,
                                        onRegenerate, onVersion, translate, onLongPress, translation, translationScope)
                                },
                                conversationModel = modelName,
                                message = message,
                                displayOptions = displayOptions,
                                appearance = appearance,
                                providerLabel = providerLabel,
                                searchEngine = searchEngine,
                                onRetry = { onRetry(message.id) },
                                onLongPress = { onLongPress(message) },
                                onLinkClick = onOpenBrowser,
                                searchOpacity = searchOpacity,
                                thinkingOpacity = thinkingOpacity,
                                bodyOpacity = bodyOpacity
                            )
                        }
                    }
                }

                }

                // 输入栏与撤回条一起叠在列表底部。
                //
                // 撤回条跟着输入栏走而非留在 Column 里：它的位置语义是
                // 「紧贴输入栏上方」，输入栏浮起来之后它也得跟上
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(top=topSpace)
                        .onSizeChanged { size ->
                            // 量出实际高度折算成列表底部留白。输入栏高度
                            // 随内容变化（多行输入、状态行），写死会在
                            // 多行时挡住最后一条消息
                            inputBarHeight = with(density) { size.height.toDp() }
                        }
                ) {
                    // 错误提示也移到这一层。它原本在列表所在的 Column 末尾，
                    // 而输入栏现在叠在上面，留在原处会被压住
                    error?.let { errorMessage ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = AppShapeTokens.SettingsGroup,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 16.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onClearError) {
                                    Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_6c14bd7f6f9e))
                                }
                            }
                        }
                    }
                    UndoBar(
                        removal = undoable,
                        onUndo = onUndoRemoval,
                        onDismiss = onDismissUndo
                    )
                    ChatInputBar(
                        transparent = appearance.transparentInputBar,
                        seeThrough = appearance.inputBarSeeThrough,
                        floating = appearance.inputBarFloating,
                        deepSeeThrough = appearance.inputBarDeepSeeThrough,
                        focusRequestToken = focusRequestToken,
                        conversationKey = conversationId,
                        imageGenerationMode = imageGenerationMode,
                        value = inputText,
                        onValueChange = onInputChange,
                        onSend = onSend,
                        onStop = onStop,
                        onPickModel = onPickModel,
                        providerLabel = providerLabel,
                        isLoading = isLoading,
                        statusLabel = sendPhase.label,
                        modelName = modelName,
                        thinkingEnabled = thinkingEnabled,
                        thinkingEffort = thinkingEffort,
                        onOpenThinkingSettings = onOpenThinkingSettings,
                        onExpandedChange = { next ->
                            if(next && !expanded) restingHeight=inputBarHeight
                            expanded=next
                        },
                        onSurfacePositioned = { coordinates ->
                            inputSurfaceBounds = Rect(coordinates.positionInRoot(), coordinates.size.toSize())
                        }
                    )
                }
            }
        }
    }
}



/** In reverse layout the visible row is positioned by its bottom, not its top.
 * Only counter the change in measured height, never the reader's own scroll delta.
 * dispatchRawDelta remeasures before draw and doesn't cancel an ongoing fling. */
private class ReadingAnchor(private val list: LazyListState) {
    private var lastHeight = 0
    private var reading = false
    private var streaming = false

    // The reverse list anchors the entire last row (including metadata at completion).
    // Once a previous row becomes the first visible item, its own key anchors the list.
    fun placed(top: Float, height: Int, inputTop: Float, sending: Boolean) {
        val growth = height - lastHeight
        lastHeight = height
        val wasStreaming = streaming
        streaming = sending
        if (!sending && !wasStreaming) {
            reading = false
            return
        }
        // Earlier rows already have a stable LazyColumn key when this row leaves the viewport.
        val inReply = list.firstVisibleItemIndex == 1
        val hidden = top + height > inputTop && list.canScrollBackward && inReply
        val compensate = reading && hidden && growth != 0
        reading = sending && hidden
        if (compensate) list.dispatchRawDelta(growth.toFloat())
    }
}
