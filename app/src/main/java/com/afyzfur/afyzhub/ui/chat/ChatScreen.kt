package com.afyzfur.afyzhub.ui.chat

import com.afyzfur.afyzhub.data.settings.resolve

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.*
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.afyzfur.afyzhub.data.settings.ChatAppearance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.afyzfur.afyzhub.domain.model.SendPhase
import com.afyzfur.afyzhub.ui.components.ChatBackgroundLayer
import com.afyzfur.afyzhub.data.settings.MessageDisplayOptions
import com.afyzfur.afyzhub.ui.components.glassControl
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import com.afyzfur.afyzhub.domain.model.Message
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import androidx.compose.animation.core.animate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.geometry.Rect
import org.koin.androidx.compose.koinViewModel

/**
 * 聊天页，应用的根页面。
 *
 * 结构变更（阶段 2）：原先由 HomeScreen 经导航进入并接收 conversationId 参数，
 * 现在改为应用启动目标，会话列表移入抽屉。因此当前会话不再来自路由参数，
 * 而是由 [ChatHostViewModel] 持有。
 *
 * 启动时为空白新会话（id 为 null），首次发送消息才落库，
 * 避免每次打开应用都产生一条空的"新对话"记录。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    onNavigateToSettings: () -> Unit,
    onNavigateToProvider: () -> Unit,
    onOpenBrowser: (String) -> Unit = {},
    apiProfilesViewModel: ApiProfilesViewModel = koinViewModel(),
    hostViewModel: ChatHostViewModel = koinViewModel(),
    viewModel: ChatViewModel = koinViewModel()
) {
    val globalPrefs by hostViewModel.uiPreferences.collectAsState()
    val currentConversationId by hostViewModel.currentConversationId.collectAsState()
    val dark = com.afyzfur.afyzhub.ui.theme.LocalLook.current.dark
    val uiPreferences = remember(globalPrefs,currentConversationId,dark) { globalPrefs.resolve(currentConversationId,dark) }
    val drawerFraction = uiPreferences.look.fraction("drawerWidth")
    com.afyzfur.afyzhub.ui.theme.LookTheme(uiPreferences.look) {
    val inputSurfaceScreenBounds = remember { mutableStateOf<Rect?>(null) }
    val reportInputBounds: (Rect?) -> Unit = remember { { bounds -> inputSurfaceScreenBounds.value = bounds } }
    val horizontalTouch = remember { HorizontalTouch() }
    val topBarScreenBounds = remember { mutableStateOf<Rect?>(null) }
    val reportTopBarBounds: (Rect?) -> Unit = remember { { bounds -> topBarScreenBounds.value = bounds } }
    val glassState = remember { dev.chrisbanes.haze.HazeState() }
    var floatingPress by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Unspecified) }
    androidx.compose.runtime.CompositionLocalProvider(
        com.afyzfur.afyzhub.ui.components.LocalGlassState provides glassState,
        com.afyzfur.afyzhub.ui.components.LocalGlassEnabled provides uiPreferences.chatAppearance.condensedGlass,
        LocalHorizontalTouch provides horizontalTouch,
        LocalInputSurfaceBounds provides reportInputBounds,
        LocalPanelAppearance provides uiPreferences.chatAppearance,
        LocalFloatingPress provides floatingPress) {

    val conversations by hostViewModel.conversations.collectAsState()
    val groups by hostViewModel.groups.collectAsState()
    val selectionError by hostViewModel.selectionError.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val metadataBusy by viewModel.metadataBusy.collectAsState()
    val metadataError by viewModel.metadataError.collectAsState()
    metadataError?.let { text ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = viewModel::clearMetadataError,
            title = { Text("对话总结") }, text = { Text(text) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = viewModel::clearMetadataError) { Text("知道了") } }
        )
    }
    val isLoading by viewModel.isLoading.collectAsState()
    val sendPhase by viewModel.sendPhase.collectAsState()

    /** 长按选中的消息，非空时显示操作表 */
    var actionTarget by remember { mutableStateOf<Message?>(null) }

    /** 「信息」选中的消息，与操作表分开以便先关表再开对话框 */
    var infoTarget by remember { mutableStateOf<Message?>(null) }

    val clipboard = LocalClipboardManager.current
    val error by viewModel.error.collectAsState()
    val listState = rememberLazyListState()
    var inputText by remember { mutableStateOf("") }

    // 「编辑并重发」记下的消息 id：非空时下一次发送要先删掉它及其后续。
    // 记在这里而非直接执行删除，是为了让用户改完不发时消息不会丢
    var editingMessageId by remember { mutableStateOf<Long?>(null) }

    /** 思考程度选择表的开关 */
    var showImageSettings by remember { mutableStateOf(false) }
    var showEffortSheet by remember { mutableStateOf(false) }

    /** 模型选择半屏选择器开关 */
    var showModelPicker by remember { mutableStateOf(false) }
    var pendingInputPanel by remember { mutableStateOf<String?>(null) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var focusRequestToken by remember { mutableIntStateOf(0) }
    val imeVisible = WindowInsets.isImeVisible
    InputPanelLaunchEffect(pendingInputPanel, imeVisible,
        hideKeyboard = { keyboardController?.hide() },
        onReady = { pending ->
            showEffortSheet = pending == "thinking"
            showModelPicker = pending == "model"
            pendingInputPanel = null
        })

    val undoable by viewModel.undoable.collectAsState()

    val scope = rememberCoroutineScope()

    // 会话切换时重新订阅消息；空白新会话则清空列表
    LaunchedEffect(currentConversationId) {
        val id = currentConversationId
        if (id != null) {
            viewModel.loadMessages(id)
        } else {
            viewModel.clearMessages()
        }
    }

    // Reverse layout anchors index zero in the measure pass, including on line wraps.
    // Only reset on a conversation change or an explicit new user turn.
    LaunchedEffect(currentConversationId, messages.lastOrNull { it.isFromUser }?.id) {
        if (messages.isNotEmpty() && listState.canScrollBackward) listState.scrollToItem(0)
    }
    val resolved by key(currentConversationId) {
        remember { hostViewModel.settingsFor(currentConversationId) }.collectAsState(initial = null)
    }
    val settings = resolved ?: com.afyzfur.afyzhub.data.settings.AppSettings(model = "请选择模型")
    val connect = com.afyzfur.afyzhub.ui.rememberNetworkAction(settings.baseUrl,currentConversationId)

    val memorySnapshot by hostViewModel.memorySnapshot.collectAsState()
    // Input and streamed tokens must not rescan history or allocate a memory list.
    val currentItem = remember(conversations, currentConversationId) {
        conversations.firstOrNull { it.id == currentConversationId }
    }
    val memoryTopics = remember(memorySnapshot) {
        if (memorySnapshot.enabled) memorySnapshot.items.map { it.content } else emptyList()
    }
    val density = LocalDensity.current
    // 抽屉动画固定为统一的轻微弹性效果，不读取个性化里的消息动画选项。

    var drawerWidthPx by remember { mutableFloatStateOf(0f) }
    // One coordinate owns rendering AND animation. No snap/drag-coordinate handoff.
    var drawerDragX by remember { mutableFloatStateOf(-100000f) }
    var drawerOpen by remember { mutableStateOf(false) }
    var drawerVisible by remember { mutableStateOf(false) }
    var drawerInteractive by remember { mutableStateOf(false) }
    var drawerTargetOpen by remember { mutableStateOf(false) }
    var drawerAnimation by remember { mutableStateOf<Job?>(null) }
    val drawerFillColor = MaterialTheme.colorScheme.surfaceContainer
    val rootScreenOrigin = remember { mutableStateOf(Offset.Zero) }

    val drawerMotion = com.afyzfur.afyzhub.ui.motionMillis(200)
    val drawerSpeed = uiPreferences.look.fraction("speed")
    fun animateDrawer(open: Boolean, after: () -> Unit = {}) {
        drawerAnimation?.cancel()
        drawerTargetOpen = open
        drawerVisible = true
        drawerOpen = open
        drawerInteractive = open
        val start = drawerDragX.coerceIn(-drawerWidthPx, 0f)
        val end = if (open) 0f else -drawerWidthPx
        drawerAnimation = scope.launch {
            if (drawerMotion > 0) animate(start, end, animationSpec = spring<Float>(dampingRatio = 0.82f, stiffness = 520f*drawerSpeed*drawerSpeed)) { x, _ ->
                drawerDragX = x
            }
            drawerDragX = end
            drawerOpen = open
            if (!open) drawerVisible = false
            drawerInteractive = open
            after()
        }
    }
    // State containers update without restarting a pointer coroutine or capturing stale callbacks.
    val drawerOpenState = rememberUpdatedState(drawerInteractive)
    val drawerTargetState = rememberUpdatedState(drawerTargetOpen)
    val animateDrawerState = rememberUpdatedState<(Boolean) -> Unit>({ animateDrawer(it) })
    val drawerWidthState = rememberUpdatedState(drawerWidthPx)
    val imeVisibleState = rememberUpdatedState(imeVisible)
    val keyboardBottomState = rememberUpdatedState(!listState.canScrollBackward)
    val keyboardActionState = rememberUpdatedState<(Int) -> Unit>({ action ->
        val next = kotlin.math.abs(focusRequestToken) + 1
        focusRequestToken = if (action < 0) next else -next
    })
    fun drawerX(): Float = drawerDragX.coerceAtLeast(-drawerWidthPx)
    fun drawerProgress(): Float =
        if (drawerWidthPx > 0f) ((drawerX() + drawerWidthPx) / drawerWidthPx).coerceIn(0f, 1f) else 0f
    androidx.activity.compose.PredictiveBackHandler(enabled = drawerInteractive) { events ->
        drawerAnimation?.cancel()
        val start = drawerX().coerceAtMost(0f)
        try {
            events.collect { event ->
                drawerDragX = start - (drawerWidthPx + start) * event.progress.coerceIn(0f,1f)
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            animateDrawer(true)
            throw cancel
        }
        animateDrawer(false)
    }
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                val width = size.width * drawerFraction
                if (width != drawerWidthPx && width > 0f) {
                    drawerAnimation?.cancel()
                    drawerWidthPx = width
                    drawerDragX = if (drawerTargetOpen) 0f else -width
                    drawerOpen = drawerTargetOpen
                    drawerVisible = drawerTargetOpen
                    drawerInteractive = drawerTargetOpen
                }
            }
            .onGloballyPositioned { rootScreenOrigin.value = it.positionOnScreen() }
            // Reserve only a bounded central left-edge segment on the root chat screen.
            // Android caps gesture exclusion height; other pages remain system-owned.
            .systemGestureExclusion { coordinates ->
                val h = with(density) { 180.dp.toPx() }
                val w = with(density) { 24.dp.toPx() }
                val center = coordinates.size.height * 0.5f
                Rect(0f, center - h / 2f, w, center + h / 2f)
            }
            .pointerInput(Unit) {
                val trigger = 32f
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitHorizontalOwner(horizontalTouch)
                    // A modal message menu owns its own scroll and outside tap.
                    if (actionTarget != null) return@awaitEachGesture
                    floatingPress = down.position + rootScreenOrigin.value
                    val openAtDown = drawerOpenState.value
                    if (!drawerTargetState.value && !openAtDown) {
                        drawerAnimation?.cancel()
                        drawerDragX = -drawerWidthState.value
                        drawerVisible = false
                    }
                    val gesture = ChatGestureState(
                        slop = slop, drawerTrigger = trigger,
                        // Only a second upward swipe that starts at the bottom may show the keyboard.
                        keyboardTrigger = with(density) { 48.dp.toPx() },
                        keyboardCanShow = keyboardBottomState.value && !listState.isScrollInProgress,
                        keyboardGestureEligible = inputSurfaceScreenBounds.value?.contains(down.position + rootScreenOrigin.value) != true,
                        // 主聊天页全屏横向唤出/收起；方向锁定后不与竖向键盘手势混用。
                        drawerEligible = drawerGestureEligible(openAtDown,
                            down.position.x >= drawerWidthState.value - with(density) { 24.dp.toPx() },
                            horizontalTouch.reserved ||
                                inputSurfaceScreenBounds.value?.contains(down.position + rootScreenOrigin.value) == true ||
                                topBarScreenBounds.value?.contains(down.position + rootScreenOrigin.value) == true),
                        drawerInitiallyOpen = drawerTargetState.value
                    )
                    var lastScreen = down.position + rootScreenOrigin.value
                    var drawerCaptured = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val screen = change.position + rootScreenOrigin.value
                            val delta = screen - lastScreen
                            lastScreen = screen
                            val step = gesture.move(delta.x, delta.y)
                            if (step.consume && drawerWidthState.value > 0f) {
                                change.consume()
                                if (!drawerCaptured) {
                                    drawerAnimation?.cancel()
                                    drawerCaptured = true
                                    drawerOpen = true
                                    drawerVisible = true
                                    drawerInteractive = true
                                    // 已确认横向才收键盘，不清焦点，不影响竖向连续操作。
                                    if (imeVisibleState.value) keyboardActionState.value(1)
                                }
                                // Before activation: directly follow. After threshold: elastic slide-out.
                                if (!gesture.drawerWasActivated) {
                                    drawerDragX = (drawerDragX + step.drawerDelta).coerceIn(-drawerWidthState.value, 0f)
                                }
                                step.drawerTarget?.let { animateDrawerState.value(it) }
                            } else if (!openAtDown && step.keyboardAction != 0) {
                                keyboardActionState.value(step.keyboardAction)
                            }
                        }
                    } finally {
                        if (drawerCaptured && !gesture.drawerWasActivated) {
                            animateDrawerState.value(gesture.drawerTargetOpen)
                        }
                    }
                }
            }
    ) {

        val missingModel = resolved == null && currentConversationId != null
        ChatContent(
            title = currentItem?.title,
            // Match the drawer's edited description, but never substitute the last message.
            summary = currentItem?.note?.takeIf { it.isNotBlank() } ?: currentItem?.summary,
            conversationId = currentConversationId,
            onTopBarBounds = reportTopBarBounds,
            providerLabel = settings.profileLabel,
            imageGenerationMode = settings.imageGeneration.resolved(settings.provider, settings.model, settings.baseUrl) != null,
            modelName = resolved?.model.orEmpty(),
            searchEngine = settings.searchEngine,
            thinkingEnabled = settings.thinkingEnabled,
            thinkingEffort = settings.thinkingEffort,
            onOpenThinkingSettings = {
                focusManager.clearFocus()
                pendingInputPanel = if (resolved == null) "model" else "thinking"
            },
            appearance = uiPreferences.chatAppearance,
            quickPrompts = uiPreferences.quickPrompts,
            shufflePrompts = uiPreferences.shufflePrompts,
            memoryTopics = memoryTopics,
            displayOptions = uiPreferences.messageDisplay,
            searchOpacity = uiPreferences.chatAppearance.searchOpacity,
            thinkingOpacity = uiPreferences.chatAppearance.thinkingOpacity,
            bodyOpacity = uiPreferences.chatAppearance.bodyOpacity,
            messages = messages,
            isLoading = isLoading,
            sendPhase = sendPhase,
            error = selectionError ?: error ?: if (missingModel) "原 API 或模型不可用，请点击模型图标重新选择" else null,
            listState = listState,
            focusRequestToken = focusRequestToken,
            inputText = inputText,
            onInputChange = { inputText = it },
            onOpenDrawer = { animateDrawer(true) },
            onSend = {
                val text = inputText
                if (resolved == null) showModelPicker = true
                else if (text.isNotBlank() && viewModel.canSubmitMessage()) connect {
                    if (inputText != text || !viewModel.canSubmitMessage()) return@connect
                    inputText = ""
                    val editing = editingMessageId
                    editingMessageId = null
                    // 会话 id 的获取延迟到 ViewModel 的协程内，
                    // 空白新会话在那时才落库
                    if (editing != null) {
                        viewModel.editAndResend(editing, text) {
                            hostViewModel.ensureConversation()
                        }
                    } else {
                        viewModel.sendMessage(text) { hostViewModel.ensureConversation() }
                    }
                }
            },
            onStop = { viewModel.stopGenerating() },
            onPickModel = {
                focusManager.clearFocus()
                pendingInputPanel = "model"
            },
            onOpenBrowser = onOpenBrowser,
            undoable = undoable,
            onUndoRemoval = { viewModel.undoRemoval() },
            onDismissUndo = { viewModel.dismissUndo() },
            onLongPress = { message -> actionTarget = message },
            onRetry = { messageId -> connect { viewModel.retryMessage(messageId) } },
            onClearError = { hostViewModel.clearSelectionError(); viewModel.clearError() },
            onRegenerate = { messageId -> connect { viewModel.regenerate(messageId) } },
            onVersion = { editingMessageId = null; viewModel.selectVersion(it) },
            translate = viewModel::translate
        )
        // 只有抽屉打开时才建立遮罩交互层；关闭时不能覆盖聊天页面，
        // 否则会拦截菜单、输入框和消息点击。
        if (drawerVisible) Box(
            Modifier
                .fillMaxSize()
                // 在绘制阶段读取位移：每帧只重绘，不重组聊天页
                .drawBehind {
                    val progress = drawerProgress()
                    val xr = drawerX().roundToInt().toFloat()
                    if (progress > 0f) {
                        drawRect(Color.Black.copy(alpha = 0.32f * progress))
                    }
                    // 抽屉左侧圆角会缺出一小块，加上弹簧回弹露出的缝隙，
                    // 一起用抽屉同色填满，所以不会透出聊天页背景
                    val patchWidth = 40.dp.toPx()
                    val patchStart = if (progress > 0f) minOf(0f, xr) else 0f
                    val patchEnd = if (progress > 0f) maxOf(patchStart, minOf(size.width, xr + patchWidth)) else 0f
                    if (patchEnd > patchStart) {
                        drawRect(
                            color = drawerFillColor,
                            topLeft = Offset(patchStart, 0f),
                            size = Size(patchEnd - patchStart, size.height)
                        )
                    }
                }
                .then(
                    if (drawerInteractive) Modifier.pointerInput(Unit) {
                        detectTapGestures(onTap = { animateDrawerState.value(false) })
                    } else Modifier
                )
        )
            ModalDrawerSheet(
                drawerShape = AppShapeTokens.Drawer,
                // 与补齐色块用同一个颜色，圆角处不会出现色差
                drawerContainerColor = drawerFillColor,
                drawerTonalElevation = 0.dp,
                // 按屏宽取比例而非用 Material 默认的固定 360dp：后者在
                // 窄屏上几乎铺满，看不见背后的聊天页，也就失去了"临时
                // 拉出一层"的意味。留出的那一截同时是关闭抽屉的点击区
                modifier = Modifier
                    // Closing visuals must not keep the sheet's clickable children in hit testing.
                    // Place its layout off-screen immediately; translate DRAWING ONLY for the tail.
                    .offset { IntOffset(if (drawerInteractive) drawerX().roundToInt() else -drawerWidthPx.roundToInt(), 0) }
                    .drawWithContent {
                        val visualOffset = if (drawerInteractive) 0f else drawerX() + drawerWidthPx
                        translate(left = visualOffset) { this@drawWithContent.drawContent() }
                    }
                    .fillMaxWidth(drawerFraction)
            ) {
                ConversationDrawer(
                    existingGroups = groups,
                    onTogglePin = hostViewModel::setPinned,
                    onToggleStar = hostViewModel::setStarred,
                    onRenameConversation = hostViewModel::renameConversation,
                    onUpdateNote = hostViewModel::updateNote,
                    onRegenerateMetadata = viewModel::regenerateConversationMetadata,
                    metadataBusy = metadataBusy,
                    onMoveToGroup = hostViewModel::moveToGroup,
                    conversations = conversations,
                    currentConversationId = currentConversationId,
                    modelLabel = settings.model,
                    drawerVisible = drawerVisible,
                    appearance = uiPreferences.chatAppearance,
                    // Keep this session's editor state and draft independent of other conversations.
                    onConversationClick = { id ->
                         if (id != currentConversationId) editingMessageId = null
                         hostViewModel.openConversation(id)
                         animateDrawer(false)
                     },
                    onNewConversation = {
                         editingMessageId = null
                         hostViewModel.startNewConversation()
                         animateDrawer(false)
                     },
                    onDeleteConversation = { id ->
                        hostViewModel.deleteConversation(id)
                    },
onSettingsClick = { animateDrawer(false) { onNavigateToSettings() } },
                    onModelClick = { animateDrawer(false) { onNavigateToProvider() } }

                )
            }

        actionTarget?.let { target ->
            val dismiss = { actionTarget = null }
            MessageActionSheet(
            fromUser = target.isFromUser,
            onDismiss = dismiss,
            onCopy = {
                clipboard.setText(AnnotatedString(target.plainAnswer()))
                dismiss()
            },
            onDelete = {
                viewModel.deleteMessage(target.id)
                dismiss()
            },
            onInfo = {
                // 先关操作表再开对话框，两者同时存在会叠在一起
                dismiss()
                infoTarget = target
            },
            onRegenerate = {
                connect { viewModel.regenerate(target.id) }
                dismiss()
            },
            onEditResend = {
                // 只回填输入框并记下待替换的消息，删除留到真正发送时
                // 一起做。此前在这里就先删，用户若改完不发，消息已经
                // 没了；而且删除与发送是两个独立协程，暂停键会失灵
                inputText = target.content
                editingMessageId = target.id
                dismiss()
            },
            onRollback = {
                // 把被回滚掉的第一条内容填进输入栏。回滚通常是
                // "这轮问得不好，重新问"，内容还要用
                viewModel.rollbackTo(target.id) { content -> inputText = content }
                dismiss()
            }
            )
        }
    }

    infoTarget?.let { target ->
        MessageInfoDialog(message = target, onDismiss = { infoTarget = null })
    }

    if (showEffortSheet && resolved != null) {
        ThinkingEffortSheet(
            thinkingEnabled = settings.thinkingEnabled,
            current = settings.thinkingEffort,
            thinkingGuidanceEnabled = settings.thinkingGuidanceEnabled,
            onThinkingEnabledChange = { hostViewModel.setThinkingEnabled(it, settings.parameterBindingKey) },
            onEffortChange = { hostViewModel.setThinkingEffort(it, settings.parameterBindingKey) },
            onGuidanceEnabledChange = { hostViewModel.setThinkingGuidanceEnabled(it, settings.parameterBindingKey) },
            onDismiss = { showEffortSheet = false }
        )
    }

    if (showImageSettings) {
        ImageGenerationSheet(settings, onSave = { options ->
            hostViewModel.saveImageGeneration(settings.parameterBindingKey, settings.model, options)
        }, onDismiss = { showImageSettings = false })
    }
    if (showModelPicker) {
        val store by apiProfilesViewModel.store.collectAsState()
        ModelPickerSheet(
            store = store.copy(activeId = settings.parameterBindingKey, profiles = store.profiles.map { p ->
                if (p.id == settings.parameterBindingKey) p.copy(model = settings.model) else p
            }),
            onSelect = hostViewModel::selectModel,
            onDismiss = { showModelPicker = false },
            onManageProfiles = onNavigateToProvider,
            onImageSettings = { showImageSettings = true }
        )
    }
    }
    }
}

@Composable
internal fun ModelPickerHeader(
    shadow: androidx.compose.ui.graphics.Shadow,
    enabled: Boolean,
    onImageSettings: () -> Unit,
    onManageProfiles: () -> Unit
) {
    Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp)) {
        val compact = LocalDensity.current.fontScale > 1.3f
        ChatSelectorHeader(null, stringResource(com.afyzhub.chat.R.string.ui_4e769dd289db), shadow) {
            if (compact) {
                IconButton(onClick = onImageSettings, enabled = enabled) {
                    Icon(Icons.Outlined.AutoFixHigh, "生图设置", Modifier.size(22.dp))
                }
            } else {
                TextButton(onClick = onImageSettings, enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Icon(Icons.Outlined.AutoFixHigh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("生图设置", style = MaterialTheme.typography.labelLarge.copy(shadow = shadow))
                }
            }
            IconButton(onClick = onManageProfiles, enabled = enabled) {
                Icon(Icons.Outlined.Tune, stringResource(com.afyzhub.chat.R.string.ui_8d9fe7d003c0), Modifier.size(22.dp))
            }
        }
    }
}

@Composable
internal fun ModelPickerRow(
    model: String,
    isSelected: Boolean,
    shadow: androidx.compose.ui.graphics.Shadow,
    enabled: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val progress by androidx.compose.animation.core.animateFloatAsState(
        if (isSelected) 1f else 0f, tween(com.afyzfur.afyzhub.ui.motionMillis(140)), label = "model-selection")
    val tint = androidx.compose.ui.graphics.lerp(colors.onSurface, colors.primary, 0.12f)
    val strength = if (colors.surface.luminance() < 0.5f) 0.13f else 0.085f
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(AppShapeTokens.InputField)
            .background(tint.copy(alpha = strength * progress))
            .semantics(mergeDescendants = true) { selected = isSelected }
            .then(if (onClick == null) Modifier else Modifier.clickable(
                enabled = enabled, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null, onClick = onClick))
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        ModelIcon(modelName = model, size = 20.dp, bare = true)
        Spacer(Modifier.width(12.dp))
        Text(model, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.copy(shadow = shadow),
            color = colors.onSurface, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        // Keep the label width fixed throughout the crossfade. Only the current row is announced.
        Box(Modifier.size(20.dp)) {
            if (progress > 0f) Icon(Icons.Default.Check,
                contentDescription = if (isSelected) stringResource(com.afyzhub.chat.R.string.ui_297318c2765c) else null,
                tint = tint.copy(alpha = progress), modifier = Modifier.size(20.dp))
        }
    }
}

/** Keep the actual dialog alive through confirmation and the shared scrim fade.
 * The save callback never dismisses a host screen or a subsequently opened picker. */
@Composable
internal fun ModelPickerSheet(
    store: com.afyzfur.afyzhub.domain.model.ApiProfileStore,
    onSelect: (String, String, (Boolean) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onManageProfiles: () -> Unit,
    onImageSettings: () -> Unit = {}
) {
    val activeId = store.activeId
    val labelShadow = chatTextShadow(LocalPanelAppearance.current.modelPanelSeeThrough)
    var imageSettings by remember { mutableStateOf(false) }
    var manage by remember { mutableStateOf(false) }
    FloatingPanel(onDismiss = {
        onDismiss()
        if (manage) onManageProfiles()
        if (imageSettings) onImageSettings()
    }, bottom = true, wide = true, tag = "model-picker-popup") {
        val close = LocalDismissFloatingPanel.current
        val view = androidx.compose.ui.platform.LocalView.current
        val modelTick = com.afyzfur.afyzhub.ui.theme.LocalLook.current.on("modelTick")
        var pending by remember { mutableStateOf<Pair<String, String>?>(null) }
        var saved by remember { mutableStateOf(false) }
        val selectionMs = com.afyzfur.afyzhub.ui.motionMillis(140)
        LaunchedEffect(saved) {
            if (saved) {
                withFrameNanos { }
                delay((selectionMs * (coroutineContext[androidx.compose.ui.MotionDurationScale]?.scaleFactor ?: 1f)).toLong())
                close()
            }
        }
        ModelPickerHeader(
            shadow = labelShadow,
            enabled = pending == null && !manage && !imageSettings,
            onImageSettings = { imageSettings = true; close() },
            onManageProfiles = { manage = true; close() }
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
        ) {
            store.profiles.forEach { profile ->
                    if (profile.effectiveSelectedModels.isNotEmpty() || profile.model.isNotBlank()) {
                    item(key = "header-${profile.id}") {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.labelLarge.copy(shadow = labelShadow),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    items(
                        items = (profile.effectiveSelectedModels + listOfNotNull(profile.model.takeIf { it.isNotBlank() })).distinct(),
                        key = { "${profile.id}-$it" }
                    ) { model ->
                        val chosen = pending
                        val isSelected = if (chosen == null) profile.id == activeId && model == profile.effectiveModel
                            else profile.id == chosen.first && model == chosen.second
                        ModelPickerRow(model, isSelected, labelShadow, enabled = pending == null && !manage && !imageSettings) {
                            pending = profile.id to model
                            if(modelTick) view.selectionTick()
                            onSelect(profile.id, model) { success ->
                                if (success) saved = true else pending = null
                            }
                        }
                    }
                    item(key = "gap-${profile.id}") { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }
}


