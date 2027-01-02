package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.afyzfur.afyzhub.data.image.ChatImages

@Composable
internal fun ChatImageStrip(content: String, onRemove: ((String) -> Unit)? = null) {
    val attachments = remember(content) { ChatImages.attachments(content) }
    if (attachments.isNotEmpty()) AttachmentRow(attachments, onRemove = onRemove)
}

@Composable
internal fun MessageAttachments(attachments: List<ChatImages.Attachment>, fromUser: Boolean, onLongPress: () -> Unit) {
    if (fromUser) {
        AttachmentRow(attachments, onLongPress = onLongPress)
        return
    }
    val images = attachments.filter { it.isImage }
    if (images.isNotEmpty()) {
        var opened by remember { mutableStateOf<String?>(null) }
        val page: @Composable (Int) -> Unit = { index ->
            val id = images[index].id
            AttachmentImage(id, Modifier.fillMaxWidth().clip(AppShapeTokens.AssistantMessage),
                ContentScale.FillWidth, { opened = id }, onLongPress)
        }
        if (images.size == 1) page(0) else {
            val pager = rememberPagerState { images.size }
            HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().reserveHorizontalTouch()
                .testTag("assistant-images"), pageSpacing = 8.dp, key = { images[it].id }) { page(it) }
        }
        opened?.let { ImagePreview(it) { opened = null } }
    }
    val files = attachments.filterNot { it.isImage }
    if (files.isNotEmpty()) AttachmentRow(files, onLongPress = onLongPress)
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AttachmentRow(attachments: List<ChatImages.Attachment>, onRemove: ((String) -> Unit)? = null,
                          onLongPress: (() -> Unit)? = null) {
    var opened by remember { mutableStateOf<String?>(null) }
    val sent = onLongPress != null
    val row = if (sent) Modifier.testTag("sent-attachments") else Modifier.fillMaxWidth()
    Row(row.then(if (attachments.size > 1) Modifier.reserveHorizontalTouch() else Modifier)
        .horizontalScroll(rememberScrollState(), reverseScrolling = sent)
        .then(if (sent) Modifier else Modifier.padding(horizontal = 12.dp, vertical = 8.dp)),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (if (sent) attachments.asReversed() else attachments).forEach { item ->
            val id = item.id
            if (!item.isImage) {
                Surface(modifier = if (onLongPress == null) Modifier else Modifier.clip(AppShapeTokens.SettingsGroup)
                    .combinedClickable(onClick = {}, onLongClick = onLongPress),
                    shape = AppShapeTokens.SettingsGroup, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.widthIn(max = 156.dp)) {
                            Text(item.name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                            val type = when {
                                item.isVideo -> "视频"
                                item.mime == "application/pdf" -> "PDF 文档"
                                item.extension == "txt" -> "文本文件"
                                else -> "文件"
                            }
                            Text(type, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (onRemove != null) IconButton(onClick = { onRemove(id) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, "移除附件 ${item.name}", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                return@forEach
            }
            Box(Modifier.size(if (sent) 116.dp else 80.dp).clip(AppShapeTokens.Thumbnail)) {
                AttachmentImage(id, Modifier.fillMaxSize(), ContentScale.Crop, { opened = id }, onLongPress)
                if (onRemove != null) IconButton(onClick = { onRemove(id) },
                    modifier = Modifier.align(Alignment.TopEnd).size(28.dp).background(Color.Black.copy(alpha = 0.55f), AppShapeTokens.CircleButton)) {
                    Icon(Icons.Default.Close, "移除图片附件", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
    opened?.let { ImagePreview(it) { opened = null } }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AttachmentImage(id: String, modifier: Modifier, scale: ContentScale,
                            open: () -> Unit, onLongPress: (() -> Unit)?) {
    SubcomposeAsyncImage(
        model = ChatImages.file(id), contentDescription = null,
        contentScale = scale,
        modifier = modifier.testTag("attachment-$id").semantics { contentDescription = "查看图片附件" }
            .combinedClickable(onClick = open, onLongClick = onLongPress),
        loading = { Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp)) } },
        error = { Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) { Text("图片已丢失", style = MaterialTheme.typography.labelSmall) } }
    )
}

@Composable
private fun ImagePreview(id: String, close: () -> Unit) {
        Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            var scale by remember(id) { mutableFloatStateOf(1f) }
            var offset by remember(id) { mutableStateOf(Offset.Zero) }
            val transform = rememberTransformableState { zoom, pan, _ ->
                scale = (scale * zoom).coerceIn(1f, 5f)
                offset = if (scale == 1f) Offset.Zero else offset + pan
            }
            Box(Modifier.fillMaxSize().then(com.afyzfur.afyzhub.ui.localBack(onBack=close)).background(Color.Black).transformable(transform)) {
                SubcomposeAsyncImage(model = ChatImages.file(id), contentDescription = "图片附件，可双指缩放",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
                    }, error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("图片附件已丢失", color = Color.White) } })
                ChatImageActions(id, Modifier.align(Alignment.BottomCenter))
                IconButton(onClick = close, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding()) {
                    Icon(Icons.Default.Close, "关闭图片预览", tint = Color.White)
                }
            }
        }
}
