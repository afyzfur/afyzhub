package com.afyzfur.afyzhub.ui.components

import com.afyzfur.afyzhub.ui.theme.*

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import com.afyzfur.afyzhub.ui.chat.reserveHorizontalTouch
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.util.markdown.InlineSpan
import com.afyzfur.afyzhub.util.markdown.InlineStyle
import com.afyzfur.afyzhub.util.markdown.MarkdownBlock
import com.afyzfur.afyzhub.util.markdown.MarkdownParser

/**
 * 渲染 Markdown 文本。
 *
 * 解析结果按 [text] 缓存，流式输出时每次增量只重算一次。
 */
@Composable
fun MarkdownText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    /**
     * 文档模式。用于更新日志这类长文：标题整体再放大一档，
     * 二级标题（版本号）之上加大间距并画分隔线。
     *
     * 聊天气泡里不开：那里的标题只是段落强调，放大会挤掉正文。
     */
    documentMode: Boolean = false,
    /** 链接点击回调。不传时链接仅渲染样式，不可点。 */
    onLinkClick: ((String) -> Unit)? = null,
    /** 长按回调。链接文本会用 pointerInput 消费指针事件,
     *  外层 combinedClickable 收不到长按, 故需在这里一并处理。 */
    onLongPress: (() -> Unit)? = null,
    streaming: Boolean = false
) {
    // Retain completed blocks through the sending -> success transition. The parser
    // returns the same result as a full parse even for incomplete fences and tables.
    val stream = remember { if (streaming) MarkdownParser.Stream() else null }
    val blocks = remember(text) { stream?.parse(text) ?: MarkdownParser.parse(text) }

    if (blocks.isEmpty()) {
        Text(text = text, color = color, modifier = modifier)
        return
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if(documentMode) 6.dp else LocalLook.current.n("para").dp)
    ) {
        blocks.forEachIndexed { index, block ->
            // 每个版本之间拉开距离并分隔。首个不加，
            // 否则页面顶部会多出一段空白
            if (documentMode &&
                index > 0 &&
                block is MarkdownBlock.Heading &&
                block.level == 2
            ) {
                Spacer(Modifier.height(20.dp))
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Spacer(Modifier.height(8.dp))
            }
            val stable = remember(block) { block }
            MarkdownBlockView(stable, color, documentMode, onLinkClick, onLongPress,
                streaming = streaming && index == blocks.lastIndex)
        }
    }
}

@Composable
private fun MarkdownBlockView(
    block: MarkdownBlock,
    color: Color,
    documentMode: Boolean = false,
    onLinkClick: ((String) -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    streaming: Boolean = false
) {
    // 所有块共用的主题色: 一次取用, 各分支直接传参。
    val look = LocalLook.current
    val linkColor = look.ink("link",MaterialTheme.colorScheme.primary)
    val codeBackground = look.ink("inlineBg",MaterialTheme.colorScheme.surfaceContainerHighest)
    val inline = look.ink("inline",Color.Unspecified)
    when (block) {
        is MarkdownBlock.Paragraph -> {
            // 流式时文本高频变化, 构建标注串开销大; 用 remember 缓存,
            // 同一段文本(以及主题色)不变时直接复用上次结果。
            val annotated = remember(block.spans, linkColor, codeBackground,inline) {
                block.spans.buildAnnotated(linkColor, codeBackground,inline)
            }
            // Simple line breaking keeps earlier lines fixed as the last line grows.
            val paragraphStyle = lookStyle("ai",MaterialTheme.typography.bodyLarge).copy(
                lineBreak = androidx.compose.ui.text.style.LineBreak.Simple,
                hyphens = androidx.compose.ui.text.style.Hyphens.None
            )
            LinkAwareText(text = annotated, color = color, style = paragraphStyle,
                onLinkClick = onLinkClick, onLongPress = onLongPress, streaming = streaming)
        }

        is MarkdownBlock.Heading -> LinkAwareText(
            text = block.spans.buildAnnotated(linkColor, codeBackground,inline),
            color = look.ink("heading",color),
            onLinkClick = onLinkClick, onLongPress = onLongPress, streaming = streaming,
            // 各级差距拉开：原先 titleMedium 与 titleSmall 只差 2sp，
            // 二级与三级标题几乎看不出层级，更新日志里的版本号
            // 与其下的分类标题混成一片。
            //
            // 文档模式再上调一档，让版本号明显区别于其下的"新增/修复"
            // 与条目正文——扫一眼就能定位到版本边界
            style = if (documentMode) {
                when (block.level) {
                    1 -> MaterialTheme.typography.displaySmall
                    2 -> MaterialTheme.typography.headlineLarge
                    3 -> MaterialTheme.typography.titleLarge
                    else -> MaterialTheme.typography.titleMedium
                }
            } else {
                when (block.level) {
                    1 -> MaterialTheme.typography.headlineMedium
                    2 -> MaterialTheme.typography.headlineSmall
                    3 -> MaterialTheme.typography.titleLarge
                    else -> MaterialTheme.typography.titleMedium
                }
            },
            fontWeight = if (onLinkClick == null) FontWeight.Bold else null
        )

        is MarkdownBlock.CodeBlock -> CodeBlockView(block)

        is MarkdownBlock.ListItem -> Row(
            modifier = Modifier.padding(start = (block.indentLevel * 12).dp)
        ) {
            Text(
                text = "${block.marker} ",
                color = color,
                style = MaterialTheme.typography.bodyLarge
            )
            LinkAwareText(text = block.spans.buildAnnotated(linkColor, codeBackground,inline),
                color = color, style = lookStyle("ai", MaterialTheme.typography.bodyLarge),
                onLinkClick = onLinkClick, onLongPress = onLongPress, streaming = streaming)
        }

        is MarkdownBlock.Table -> MarkdownTableView(
            block = block,
            color = color,
            linkColor = linkColor,
            codeBackground = codeBackground,
            onLinkClick = onLinkClick,
            onLongPress = onLongPress
        )
        is MarkdownBlock.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
            Surface(
                color = look.ink("rule",linkColor.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(2.dp),
                modifier = Modifier.width(3.dp).fillMaxHeight()
            ) {}
            Spacer(modifier = Modifier.width(12.dp))
            LinkAwareText(text = block.spans.buildAnnotated(linkColor, codeBackground,inline),
                color = look.ink("quote",color.copy(alpha = 0.85f)), style = MaterialTheme.typography.bodyMedium,
                onLinkClick = onLinkClick, onLongPress = onLongPress, streaming = streaming,
                fontStyle = if (onLinkClick == null) FontStyle.Italic else null)
        }

        // 上下留白：分隔线的作用是划分区块，紧贴文字反而像下划线。
        // 更新日志里它分隔各个版本，需要明显的呼吸空间
        MarkdownBlock.Divider -> HorizontalDivider(
            modifier = Modifier.padding(vertical = 12.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun MarkdownTableView(
    block: MarkdownBlock.Table,
    color: Color,
    linkColor: Color,
    codeBackground: Color,
    onLinkClick: ((String) -> Unit)?,
    onLongPress: (() -> Unit)?
) {
    val columns = maxOf(block.headers.size, block.rows.maxOfOrNull { it.size } ?: 0)
    if (columns == 0) return
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.bodySmall
    val density = androidx.compose.ui.platform.LocalDensity.current
    val look=LocalLook.current
    val grid=look.ink("grid",MaterialTheme.colorScheme.outlineVariant)
    val inline=look.ink("inline",Color.Unspecified)
    val rows = remember(block, linkColor, codeBackground,inline) {
        (listOf(block.headers) + block.rows).map { row ->
            List(columns) { row.getOrNull(it).orEmpty().buildAnnotated(linkColor, codeBackground,inline) }
        }
    }
    val widths = remember(rows, style, measurer, density) {
        List(columns) { index ->
            val px = rows.maxOf { measurer.measure(it[index], style, softWrap = false).size.width }
            with(density) { (((px.toDp().value + 37) / 16).toInt() * 16).dp.coerceIn(80.dp, 224.dp) }
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("markdown-table").reserveHorizontalTouch()
            .horizontalScroll(rememberScrollState())
    ) {
        Surface(
            shape = com.afyzfur.afyzhub.ui.theme.AppShapeTokens.CodeBlock,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column {
                rows.forEachIndexed { rowIndex, row ->
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        repeat(columns) { columnIndex ->
                            Surface(
                                color = if (rowIndex == 0) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    Color.Transparent
                                },
                                modifier = Modifier.width(widths[columnIndex]).fillMaxHeight().testTag("cell-$rowIndex-$columnIndex")
                            ) {
                                val annotated = row[columnIndex]
                                val cellInk = look.ink(if(rowIndex==0) "head" else "cell",color)
                                if (onLinkClick != null) {
                                    LinkAwareText(
                                        text = annotated,
                                        color = cellInk,
                                        style = MaterialTheme.typography.bodySmall,
                                        onLinkClick = onLinkClick,
                                        onLongPress = onLongPress,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                } else {
                                    Text(
                                        text = annotated,
                                        color = cellInk,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            if (columnIndex < columns - 1) {
                                VerticalDivider(color = grid)
                            }
                        }
                    }
                    if (rowIndex < rows.lastIndex) {
                        HorizontalDivider(Modifier.width(widths.fold(0.dp) { sum, width -> sum + width } + (columns - 1).dp),
                            color = grid)
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeBlockView(block: MarkdownBlock.CodeBlock) {
    val context = LocalContext.current

    Surface(
        shape = com.afyzfur.afyzhub.ui.theme.AppShapeTokens.CodeBlock,
            color = LocalLook.current.ink("codeBg",MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth().reserveHorizontalTouch()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = block.language ?: "code",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { copyToClipboard(context, block.code) }) {
                    Text(com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_4edd1d00875d), style = MaterialTheme.typography.labelSmall)
                }
            }

            // 代码不折行，横向滚动查看长行。
            Text(
                text = block.code,
                style = lookStyle("code",MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)),
                color = LocalLook.current.ink("codeInk",MaterialTheme.colorScheme.onSurface),
                softWrap = false,
                modifier = Modifier
                    .testTag("markdown-code").horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp)
            )
        }
    }
}


private data class InkRun(val start: Int, val end: Int, val born: Long? = null)

/** One clock for the active text block. Only the draw pass observes frame time. */
@Composable
private fun Modifier.fadeNewInk(text: String, layout: () -> TextLayoutResult?): Modifier {
    val duration = LocalLook.current.n("duration") * 1_000_000L
    val mask = 1f - LocalLook.current.fraction("visible")
    if(duration<=0L || mask<=0f) return this
    val seen = rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    var previous by remember { mutableStateOf(text.take(seen.intValue)) }
    var runs by remember { mutableStateOf(emptyList<InkRun>()) }
    var now by remember { mutableLongStateOf(0L) }
    SideEffect {
        if (previous != text) {
            // A resolved link or emphasis marker can rewrite the visible text.
            // Never replay the old paragraph as if it were a newly appended chunk.
            val nextRun = if (text.startsWith(previous)) InkRun(previous.length, text.length) else null
            runs = when {
                nextRun==null -> emptyList()
                runs.lastOrNull()?.born==null && runs.isNotEmpty() -> runs.dropLast(1)+runs.last().copy(end=text.length)
                else -> runs + nextRun
            }
            previous = text
            seen.intValue = text.length
        }
    }
    LaunchedEffect(duration) {
        while (true) {
            snapshotFlow { runs.isNotEmpty() }.first { it }
            while (runs.isNotEmpty()) {
                withFrameNanos { frame ->
                    now = frame
                    if (runs.lastOrNull()?.born == null) {
                        runs = runs.map { if (it.born == null) it.copy(born = frame) else it }
                    }
                    val first = runs.firstOrNull()?.born
                    if (first != null && frame - first >= duration) {
                        runs = runs.dropWhile { frame - (it.born ?: frame) >= duration }
                    }
                }
            }
        }
    }
    return drawWithCache {
        val result = layout()
        if (result == null || result.layoutInput.text.text != text || runs.isEmpty()) {
            onDrawWithContent { drawContent() }
        } else {
            // Use laid-out glyph ranges, not raw Markdown offsets or arbitrary pixels.
            val masks = runs.map { it.born to result.getPathForRange(it.start, it.end) }
            val paint = Paint()
            // Mask only the tail's lines, not an offscreen layer as large as the
            // entire paragraph. Draw the settled prefix outside that layer.
            val firstOffset=runs.first().start.coerceIn(0,text.length)
            val cut=(result.getLineTop(result.getLineForOffset(firstOffset))-4.dp.toPx()).coerceAtLeast(0f)
            val bounds = Rect(0f,cut,size.width,size.height)
            onDrawWithContent {
                val canvas = drawContext.canvas
                if(cut>0f) {
                    canvas.save()
                    canvas.clipRect(0f,0f,size.width,cut)
                    drawContent()
                    canvas.restore()
                }
                canvas.save()
                canvas.clipRect(bounds)
                canvas.saveLayer(bounds, paint)
                drawContent()
                for ((born, path) in masks) {
                    val progress = if (born == null) 0f else ((now - born).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    val remaining = 1f - progress
                    drawPath(path, Color.Black, alpha = mask * remaining * remaining, blendMode = BlendMode.DstOut)
                }
                canvas.restore()
                canvas.restore()
            }
        }
    }
}

/** 链接点击使用当前排版结果，长按交给消息外层。 */
@Composable
private fun LinkAwareText(
    text: AnnotatedString,
    color: Color,
    style: androidx.compose.ui.text.TextStyle,
    onLinkClick: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
    onLongPress: (() -> Unit)? = null,
    streaming: Boolean = false,
    fontWeight: FontWeight? = null,
    fontStyle: FontStyle? = null
) {
    val panel=com.afyzfur.afyzhub.ui.chat.LocalPanelAppearance.current
    val exposure=if(panel.assistantBubble==com.afyzfur.afyzhub.data.settings.BubbleStyle.PLAIN) 1f else 1f-panel.bodyOpacity
    val inkStyle=if(panel.hasBackgroundImage && exposure>0f) style.copy(
        shadow=com.afyzfur.afyzhub.ui.chat.wallpaperShadow(color,exposure)) else style
    if (onLinkClick == null && !streaming) {
        Text(text = text, color = color, style = inkStyle, modifier = modifier,
            fontWeight = fontWeight, fontStyle = fontStyle)
        return
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    // Keep the gesture detector alive while text grows; hit-test annotations from
    // the same layout that supplied the offset rather than a captured older delta.
    val currentLinkClick by androidx.compose.runtime.rememberUpdatedState(onLinkClick)
    Text(
        text = text,
        color = color,
        style = inkStyle,
        fontWeight = fontWeight,
        fontStyle = fontStyle,
        onTextLayout = { layout = it },
        modifier = modifier
            .then(if (streaming) Modifier.fadeNewInk(text.text) { layout } else Modifier)
            // 链接点击单独处理，但不消费普通按下/抬起；消息外层负责
            // 统一的点击涟漪和长按，保证 AI 正文与用户消息节奏一致。
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitFirstDown(requireUnconsumed = false)
                        val up = waitForUpOrCancellation() ?: continue
                        val result = layout ?: continue
                        val position = result.getOffsetForPosition(up.position)
                        val hit = result.layoutInput.text.getStringAnnotations(position, position)
                            .firstOrNull { it.tag == URL_TAG }
                        if (hit != null) {
                            val open = currentLinkClick ?: continue
                            open(hit.item)
                            up.consume()
                        }
                    }
                }
            }
    )
}

/**
 * 把解析出的行内片段转成 Compose 可渲染的富文本。
 *
 * 链接用 pushStringAnnotation 标记 URL 区间，点击位置由
 * [LinkAwareText] 的手势检测反查注释得到。不用 LinkAnnotation：
 * 该 API 在不同 Compose 小版本间签名变动过，标注法自 1.0 起稳定。
 */
private fun List<InlineSpan>.buildAnnotated(linkColor: Color, codeBackground: Color, inlineInk:Color=Color.Unspecified): AnnotatedString {

    return buildAnnotatedString {
        this@buildAnnotated.forEach { span ->
            val style = SpanStyle(
                fontWeight = if (InlineStyle.BOLD in span.styles) FontWeight.Bold else null,
                fontStyle = if (InlineStyle.ITALIC in span.styles) FontStyle.Italic else null,
                fontFamily = if (InlineStyle.CODE in span.styles) FontFamily.Monospace else null,
                background = if (InlineStyle.CODE in span.styles) codeBackground else Color.Unspecified,
                color = when { InlineStyle.LINK in span.styles -> linkColor; InlineStyle.CODE in span.styles -> inlineInk; else -> Color.Unspecified },
                textDecoration = when {
                    InlineStyle.STRIKETHROUGH in span.styles -> TextDecoration.LineThrough
                    InlineStyle.LINK in span.styles -> TextDecoration.Underline
                    else -> null
                }
            )
            if (span.url != null) {
                pushStringAnnotation(tag = URL_TAG, annotation = span.url)
                withStyle(style) { append(span.text) }
                pop()
            } else {
                withStyle(style) { append(span.text) }
            }
        }
    }
}

/** 链接区间注释的 tag */
private const val URL_TAG = "URL"

private fun copyToClipboard(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    manager?.setPrimaryClip(ClipData.newPlainText("code", text))
}
