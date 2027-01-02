package com.afyzfur.afyzhub.ui.chat

import com.afyzfur.afyzhub.ui.theme.*

import androidx.compose.foundation.layout.Arrangement
import coil.compose.SubcomposeAsyncImage
import com.afyzfur.afyzhub.data.image.ChatImages
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import com.afyzfur.afyzhub.data.repository.nextRevealEnd
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.afyzfur.afyzhub.ui.components.matchModelIcon
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.collect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.AvatarMode
import com.afyzfur.afyzhub.data.settings.BubbleStyle
import com.afyzfur.afyzhub.data.settings.ChatAppearance
import com.afyzfur.afyzhub.data.settings.MessageDisplayOptions
import com.afyzfur.afyzhub.domain.model.Message
import com.afyzfur.afyzhub.domain.model.parseThinking
import com.afyzfur.afyzhub.domain.model.ContentBlock
import com.afyzfur.afyzhub.domain.model.parseContentBlocks
import com.afyzfur.afyzhub.domain.model.parseSearchQuery
import com.afyzfur.afyzhub.domain.model.parseSearchSources
import com.afyzfur.afyzhub.domain.model.stripSearchSources
import com.afyzfur.afyzhub.domain.model.stripSearchTag
import com.afyzfur.afyzhub.ui.components.LocalImage
import com.afyzfur.afyzhub.ui.components.ModelIcon
import com.afyzfur.afyzhub.ui.components.UserAvatar
import com.afyzfur.afyzhub.ui.components.MarkdownText
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens

/**
 * 单条消息。
 *
 * 气泡与否由 [ChatAppearance] 决定，用户与助手各自可选。
 * 无气泡时占满宽度，代码块与表格能完整展开；有气泡时宽度随内容
 * 并限制上限，避免长行贴满屏幕。
 *
 * 头像与日期在正文上方独立排布，用户靠右、助手靠左。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBlock(
    message: Message,
    displayOptions: MessageDisplayOptions,
    appearance: ChatAppearance,
    providerLabel: String,
    searchEngine: String = "bing",
    onRetry: () -> Unit = {},
    onLongPress: () -> Unit = {},
    /** 链接点击: 导航到应用内浏览器 */
    onLinkClick: ((String) -> Unit)? = null,
    searchOpacity: Float = appearance.searchOpacity,
    thinkingOpacity: Float = appearance.thinkingOpacity,
    bodyOpacity: Float = appearance.bodyOpacity,
    modifier: Modifier = Modifier,
    conversationModel: String? = null,
    prepareActions: Boolean = false,
    translationText: String? = null,
    hideTranslation: () -> Unit = {},
    footer: (@Composable () -> Unit)? = null
) {
    val fromUser = message.isFromUser
    val look = LocalLook.current
    val side = if (fromUser) "user" else "ai"
    val width = look.n(side+"Width")
    val userAlpha = if ("userAlpha" in look.values) look.fraction("userAlpha") else if("aiAlpha" in look.values) 1f else bodyOpacity
    val style = if (fromUser) appearance.userBubble else appearance.assistantBubble
    Column(modifier.fillMaxWidth(), horizontalAlignment = if (fromUser) Alignment.End else Alignment.Start) {
        if (fromUser) {
            if (appearance.showUserAvatar || displayOptions.showTimestamp) {
                Row(Modifier.fillMaxWidth().padding(bottom = look.n("headerGap").dp).testTag("user-header"),
                    horizontalArrangement = Arrangement.spacedBy(look.n("avatarGap").dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (displayOptions.showTimestamp) {
                        MessageTime(message.createdAt, Modifier.weight(1f, fill = false).testTag("user-time"), true)
                    }
                    if (appearance.showUserAvatar) UserAvatar(appearance, Modifier.testTag("user-avatar"), size = look.n("userAvatar").dp)
                }
            }
        } else {
            val avatar = appearance.showAssistantAvatar
            // 只在没有历史记录时才使用会话模型，切换 API 不会给旧回复改名。
            val model = message.model?.trim()?.takeIf { it.isNotEmpty() }
                ?: conversationModel?.trim()?.takeIf { it.isNotEmpty() }
            if (avatar || model != null || displayOptions.showTimestamp) {
                Row(Modifier.fillMaxWidth().padding(bottom = look.n("headerGap").dp).testTag("reply-header"), verticalAlignment = Alignment.CenterVertically) {
                    if (avatar) {
                        AssistantAvatar(appearance, providerLabel, model, message.isSending)
                        Spacer(Modifier.size(look.n("avatarGap").dp))
                    }
                    Column(Modifier.weight(1f)) {
                        if (model != null) {
                            val scroll = remember(message.id, model) { androidx.compose.foundation.ScrollState(0) }
                            val modelInk=look.ink("modelInk",MaterialTheme.colorScheme.onSurface)
                            Text(model, Modifier.testTag("reply-model").reserveHorizontalTouch().horizontalScroll(scroll),
                                fontSize = look.n("modelSize").sp, lineHeight = (look.n("modelSize")+4).sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                style=androidx.compose.material3.LocalTextStyle.current.copy(shadow=wallpaperShadow(modelInk,1f)),
                                color = modelInk, maxLines = 1, softWrap = false)
                        }
                        if (displayOptions.showTimestamp) MessageTime(message.createdAt, Modifier.testTag("reply-time"))
                    }
                }
            }
        }

        Column(
            horizontalAlignment = if (fromUser) Alignment.End else Alignment.Start,
            modifier = if(width>0) Modifier.widthIn(max=width.coerceAtLeast(160).dp) else Modifier.fillMaxWidth()
        ) {
            when {
                message.isFailed && (fromUser || message.content.isBlank()) -> FailedMessage(
                    message = message,
                    onRetry = onRetry,
                    // 失败消息此前没接长按，导致发失败的消息既删不掉
                    // 也复制不了，只能一直留在会话里
                    onLongPress = onLongPress
                )
                else -> MessageBody(
                    message = message,
                    style = style,
                    fromUser = fromUser,
                    searchEngine = searchEngine,
                    onLongPress = onLongPress,
                    onLinkClick = onLinkClick,
                    searchOpacity = searchOpacity,
                    thinkingOpacity = thinkingOpacity,
                    bodyOpacity = if(fromUser) userAlpha else bodyOpacity,
                    replacement = translationText?.takeIf { look["translationMode"]=="替换原文" },
                    hideTranslation = hideTranslation
                )
            }
            if (!fromUser && translationText!=null && look["translationMode"]!="替换原文") {
                TranslationResult(translationText,hideTranslation,onLinkClick)
            }
        }
        if (!fromUser && message.isFailed && message.content.isNotBlank()) {
            Text("回复中断，已保留收到的内容",style=MaterialTheme.typography.bodySmall,
                color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(top=6.dp))
        }
        if (prepareActions && footer != null) {
            // Measure the actual wrapped control row once while the model is working.
            // Do not place it until success: no drawing, focus or taps on hidden controls.
            androidx.compose.ui.layout.Layout(content={ Column { footer() } }) { children,c ->
                val controls=children.single().measure(c)
                layout(controls.width,controls.height) { if(!message.isSending) controls.place(0,0) }
            }
        } else if (!message.isSending) {
            if (footer != null) footer()
            else if (!fromUser && !message.isFailed && displayOptions.anyUsageShown) {
                ReplyStats(message, displayOptions, Modifier.padding(top = 6.dp))
            }
        }
    }
}
@Composable
private fun WaitingBubble(opacity: Float) {
    val colors = MaterialTheme.colorScheme
    val pulse = rememberInfiniteTransition(label = "waiting")
    val phase by pulse.animateFloat(0f, 1f,
        infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "waiting-dots")
    Surface(shape = AppShapeTokens.AssistantMessage,
        color = colors.surfaceContainerHigh.copy(alpha = opacity.coerceIn(0f, 1f)),
        modifier = Modifier.testTag("assistant-waiting").semantics { contentDescription = "等待模型回复" }) {
        Canvas(Modifier.size(64.dp, 36.dp)) {
            repeat(3) { i ->
                val lift = ((kotlin.math.sin((phase - i * 0.16f) * 2 * Math.PI) + 1) / 2).toFloat()
                drawCircle(colors.primary.copy(alpha = 0.35f + 0.55f * lift), 3.dp.toPx(),
                    Offset(center.x + (i - 1) * 11.dp.toPx(), center.y + (0.5f - lift) * 5.dp.toPx()))
            }
        }
    }
}

/**
 * 消息正文。
 *
 * 用户消息按原样显示不解析 Markdown——用户输入的 `*` 之类符号
 * 通常是字面意思，解析反而会吞掉字符。
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun MessageBody(
    message: Message,
    style: BubbleStyle,
    fromUser: Boolean,
    searchEngine: String,
    onLongPress: () -> Unit,
    onLinkClick: ((String) -> Unit)? = null,
    renderSegments: Boolean = true,
    searchOpacity: Float = 1f,
    thinkingOpacity: Float = 1f,
    bodyOpacity: Float = 1f,
    replacement: String? = null,
    hideTranslation: () -> Unit = {}
) {
    // Only the outer assistant message contains protocol tags. Answer children are already split.
    val contentBlocks = remember(message.content, fromUser, renderSegments) {
        when {
            fromUser || !renderSegments -> emptyList()
            '<' !in message.content && message.content.isNotBlank() -> listOf(ContentBlock.Answer(message.content.trim()))
            else -> parseContentBlocks(message.content).filterNot { it is ContentBlock.Think && it.text.isBlank() }
        }
    }
    val answerText = message.content
    val searchSources = remember(contentBlocks, message.content) {
        if (contentBlocks.any { it is ContentBlock.Search }) parseSearchSources(message.content) else emptyList()
    }

    val look = LocalLook.current
    val side = if(fromUser) "user" else "ai"
    val content: @Composable (String) -> Unit = { text ->
        if (fromUser) {
            val ink=look.ink("userInk",if(style==BubbleStyle.BUBBLE) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
            val exposure=if(style==BubbleStyle.BUBBLE) 1f-bodyOpacity else 1f
            Text(text=text,style=lookStyle("user",MaterialTheme.typography.bodyLarge).copy(shadow=wallpaperShadow(ink,exposure)),color=ink)
        } else {
            MarkdownText(
                text = if (message.isSending && look.on("fade")) streamingAnswer(message.id, text) else text,
                streaming = message.isSending && look.on("fade"),
                color = look.ink("aiInk",MaterialTheme.colorScheme.onSurface),
                onLinkClick = onLinkClick,
                // 链接文本内部的 pointerInput 会消费指针事件,
                // 外层 combinedClickable 收不到长按, 故在这里一并传递
                onLongPress = onLongPress
            )
        }
    }


    // 思考/搜索块按出现顺序独立成栏, 与正式回答是并列关系。
    // 两次思考+一次搜索 = 三个条, 段落先后与模型实际行为一致
    if (!fromUser && renderSegments) {
        if (message.isSending && contentBlocks.isEmpty()) {
            WaitingBubble(bodyOpacity)
            return
        }
        var answerIndex = 0
        val shownBlocks = if(replacement==null) contentBlocks else contentBlocks.filterNot { it is ContentBlock.Answer }
        shownBlocks.forEachIndexed { index, block ->
            if (index > 0) Spacer(Modifier.size(8.dp))
            when (block) {
                is ContentBlock.Think -> ReasoningBlock(reasoning = block.text, thinking = block.ongoing, bubbleStyle = style, opacity = thinkingOpacity, modifier = Modifier.padding(bottom = 6.dp))
                is ContentBlock.Search -> SearchBlock(query = block.query, sources = searchSources, searchEngine = searchEngine, opacity = searchOpacity, onLinkClick = onLinkClick, modifier = Modifier.padding(bottom = 6.dp))
                is ContentBlock.Answer -> androidx.compose.runtime.key(message.id, answerIndex++) {
                    MessageBody(message = message.copy(content = block.text), style = style, fromUser = false,
                        searchEngine = searchEngine, onLongPress = onLongPress, onLinkClick = onLinkClick,
                        renderSegments = false, bodyOpacity = bodyOpacity)
                }
            }
        }
        if (replacement != null) {
            val files=remember(answerText) { ChatImages.attachments(answerText) }
            if(files.isNotEmpty()) MessageAttachments(files,false,onLongPress)
            TranslationResult(replacement,hideTranslation,onLinkClick)
        }
        return
    }
    val attachments = remember(answerText) {
        if("![" in answerText) ChatImages.attachments(answerText) else emptyList()
    }
    val text = remember(answerText) { if(attachments.isEmpty()) answerText.trim() else ChatImages.text(answerText) }
    if (attachments.isNotEmpty()) {
        MessageAttachments(attachments, fromUser, onLongPress)
        if (text.isNotBlank()) Spacer(Modifier.size(8.dp))
    }
    if (text.isBlank()) return

    val radius = look.n(side+"Corner").dp
    val mirror = look.on(side+"Mirror")
    when (style) {
        BubbleStyle.BUBBLE -> Surface(
            color = look.ink(side+"Plate",if(fromUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh).copy(alpha=bodyOpacity.coerceIn(0f,1f)),
            modifier = Modifier.testTag("message-body"),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(
                topStart=if(mirror && !fromUser) radius*.25f else radius,topEnd=if(mirror && fromUser) radius*.25f else radius,
                bottomStart=radius,bottomEnd=radius)
        ) {
            SelectionContainer(modifier = Modifier.padding(horizontal = look.n(side+"X").dp, vertical = look.n(side+"Y").dp)) {
                content(text)
            }
        }
        BubbleStyle.PLAIN -> SelectionContainer(
            modifier = if (fromUser) Modifier else Modifier.fillMaxWidth()
        ) {
            content(text)
        }
        }
    }

/**
 * 头像。
 *
 * 自定义图片缺失时回落到内置图标而非留空——留空会让头像列出现空洞，
 * 破坏消息的竖直对齐。
 */
@Composable
private fun AssistantAvatar(
    appearance: ChatAppearance,
    providerLabel: String,
    modelName: String?,
    sending: Boolean
) {
    val path = appearance.assistantAvatarPath
    val look = LocalLook.current
    val size = look.n("aiAvatar").dp
    val brand = size*(26f/30f)
    val useCustom = appearance.avatarMode == AvatarMode.CUSTOM && !path.isNullOrBlank() && remember(path) { java.io.File(path).isFile }
    Box(contentAlignment = Alignment.Center,modifier=Modifier.requiredSize(size).testTag("reply-avatar").clip(look.avatar("ai"))) {
        if (useCustom) {
            LocalImage(path=path.orEmpty(),version=appearance.imageVersion,contentDescription=null,
                blur=if("aiBlur" in look.values) look.fraction("aiBlur") else appearance.avatarBlur,modifier=Modifier.size(size))
        } else {
            val known = remember(modelName) { matchModelIcon(modelName.orEmpty()) != null }
            if (sending && !known) {
                Icon(Icons.Default.SmartToy, "AI 助手", Modifier.size(brand), tint = MaterialTheme.colorScheme.onSurface)
            } else {
                ModelIcon(modelName = modelName ?: providerLabel, size = brand, bare = true,
                    modifier = Modifier.testTag("assistant-model-$modelName"))
            }
        }
    }
}

/**
 * 失败消息。
 *
 * 始终用容器承载：错误内容需要视觉上被隔离出来，
 * 无容器的错误文本容易被当成正常回复。
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun FailedMessage(
    message: Message,
    onRetry: () -> Unit,
    onLongPress: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = AppShapeTokens.AssistantMessage
    ) {
        val attachments = remember(message.content) { ChatImages.attachments(message.content) }
        Column(horizontalAlignment = Alignment.End) {
            if (attachments.isNotEmpty()) MessageAttachments(attachments, true, onLongPress)
            val text = ChatImages.text(message.content)
            if (text.isNotBlank()) SelectionContainer {
                Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            }
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = message.errorMessage ?: com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_e767d34c7847),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error
        )
        TextButton(onClick = onRetry) {
            Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_e2d53a6d3a6a))
        }
    }
}

/**
 * 联网搜索块: 展示这条回复触发的搜索查询。
 *
 * 与思考块同样的独立成栏处理——它是回复的附属信息,
 * 不是正文的一部分。样式刻意做得低调: 一行图标加文字,
 * 不与气泡争夺注意力
 */
/** 由页面 url 取站点 favicon 地址。直连站点自身最可靠： */
private fun faviconUrl(url: String): String {
    val host = url.removePrefix("https://").removePrefix("http://")
        .substringBefore('/')
    return if (host.isBlank()) "" else "https://$host/favicon.ico"
}

/**
 * 站点图标。三级降级：站点 favicon -> 首字母圆形占位。
 *
 * 不用 Google 的 favicon 服务：该域名在部分网络下不可达，
 * 请求超时后只剩空白。直连站点自身兼容性最好，失败时用
 * 首字母占位保证始终有可辨识的视觉锚点。
 */
@Composable
private fun SiteIcon(url: String, size: Dp) {
    val host = url.removePrefix("https://").removePrefix("http://")
        .substringBefore('/')
    val letter = host.removePrefix("www.").firstOrNull()?.uppercase() ?: "·"
    SubcomposeAsyncImage(
        model = faviconUrl(url),
        contentDescription = null,
        modifier = Modifier
            .size(size)
            .clip(CircleShape),
        loading = {
            // 加载中给同尺寸的浅色圆点占位，避免行高跳动
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            )
        },
        error = {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = letter,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    )
}

@Composable
internal fun SearchBlock(
    query: String,
    sources: List<Pair<String, String>>,
    searchEngine: String = "bing",
    modifier: Modifier = Modifier,
    opacity: Float = 1f,
    onLinkClick: ((String) -> Unit)? = null
) {
    // DeepSeek 风格: 收起一行(favicon+标题+查询词), 展开为来源列表。
    // 每条来源 = favicon + 标题, 点整行进内置浏览器; 不显示摘要
    var expanded by remember { mutableStateOf(false) }
    Surface(
        color = LocalLook.current.ink("searchBg",MaterialTheme.colorScheme.surfaceContainerHigh).copy(alpha = opacity.coerceIn(0f, 1f)),
        shape = AppShapeTokens.AssistantMessage,
        modifier = modifier.fillMaxWidth().testTag("message-search")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShapeTokens.AssistantMessage)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                // 图标跟随当前实际选择的搜索引擎。
                SiteIcon(
                    url = when (searchEngine.lowercase()) {
                        "baidu" -> "https://www.baidu.com"
                        "google" -> "https://www.google.com"
                        else -> "https://www.bing.com"
                    },
                    size = 16.dp
                )
                Spacer(Modifier.size(10.dp))
                Text(
                    text = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_ea4bd73a9632),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = query + "  [" + searchEngine + " · " + sources.size + com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_3f188da9eead),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalLook.current.ink("searchInk",MaterialTheme.colorScheme.onSurfaceVariant),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.size(8.dp))
                Icon(
                    imageVector = if (expanded) {
                        Icons.Filled.KeyboardArrowUp
                    } else {
                        Icons.Filled.KeyboardArrowDown
                    },
                    contentDescription = if (expanded) com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_5d5815647c76) else com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_b0e24833f752),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            // 来源列表: favicon + 标题, 点整行进内置浏览器
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(bottom = 10.dp)) {
                    if (sources.isEmpty()) {
                        // streaming: sources not yet persisted
                        // 与下方来源行同宽的内边距, 否则文字贴左边缘
                        Text(
                            text = com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_7e79e0dfc05f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                    sources.forEach { (title, url) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(AppShapeTokens.AssistantMessage)
                                .clickable { onLinkClick?.invoke(url) }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            // 站点图标: 直连 favicon, 失败退首字母
                            SiteIcon(url = url, size = 16.dp)
                            Spacer(Modifier.size(10.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalLook.current.ink("searchInk",MaterialTheme.colorScheme.onSurface),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

}

/** Presentation only. Completion, cancellation and non-streaming bypass this buffer. */
@Composable
private fun streamingAnswer(id: Long, text: String): String {
    val shown = androidx.compose.runtime.saveable.rememberSaveable(id) {
        androidx.compose.runtime.mutableIntStateOf(if(text.length>256) text.length else nextRevealEnd(text, 0, 5))
    }
    val target by rememberUpdatedState(text)
    LaunchedEffect(id) {
        androidx.compose.runtime.snapshotFlow { target }.collect {
            // Keep at most a small live tail queued. Never replay a long restored
            // answer or spend five full layouts on an already buffered response.
            val backlog = target.length - shown.intValue
            val budget = when {
                backlog > 256 || target.length > 4096 -> 1
                backlog > 80 || target.length > 1024 -> 2
                else -> 4
            }
            for (frames in budget downTo 1) {
                if (shown.intValue == target.length) break
                withFrameNanos {
                    val current = target
                    val start = shown.intValue.coerceAtMost(current.length)
                    shown.intValue = if(current.length-start>256) current.length else nextRevealEnd(current, start, frames)
                }
            }
        }
    }
    // Never replay an already visible prefix after LazyColumn recycling or a
    // protocol correction. Only slice the latest answer, never a stale string.
    return text.take(com.afyzfur.afyzhub.data.repository.safeRevealBoundary(text, shown.intValue))
}
