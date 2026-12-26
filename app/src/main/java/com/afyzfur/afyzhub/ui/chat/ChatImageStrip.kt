package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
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
    ChatImageStrip(content, large = false, onRemove = onRemove)
}
@Composable
internal fun ChatImageStrip(content: String, large: Boolean, onRemove: ((String) -> Unit)? = null) {
    val attachments = remember(content) { ChatImages.attachments(content) }
    var opened by remember { mutableStateOf<String?>(null) }
    if (attachments.isEmpty()) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        attachments.forEach { item ->
            val id = item.id
            if (!item.isImage) {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.widthIn(max = 156.dp).padding(end = 6.dp)) {
                            Text(item.name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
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
            Box(Modifier.size(if (large) 180.dp else 80.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                SubcomposeAsyncImage(
                    model = ChatImages.file(id), contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().semantics { contentDescription = "查看图片附件" }.clickable { opened = id },
                    loading = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp)) } },
                    error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("图片已丢失", style = MaterialTheme.typography.labelSmall) } }
                )
                if (onRemove != null) IconButton(onClick = { onRemove(id) },
                    modifier = Modifier.align(Alignment.TopEnd).size(28.dp).background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(14.dp))) {
                    Icon(Icons.Default.Close, "移除图片附件", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
    opened?.let { id ->
        Dialog(onDismissRequest = { opened = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            var scale by remember(id) { mutableFloatStateOf(1f) }
            var offset by remember(id) { mutableStateOf(Offset.Zero) }
            val transform = rememberTransformableState { zoom, pan, _ ->
                scale = (scale * zoom).coerceIn(1f, 5f)
                offset = if (scale == 1f) Offset.Zero else offset + pan
            }
            Box(Modifier.fillMaxSize().background(Color.Black).transformable(transform)) {
                SubcomposeAsyncImage(model = ChatImages.file(id), contentDescription = "图片附件，可双指缩放",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
                    }, error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("图片附件已丢失", color = Color.White) } })
                ChatImageActions(id, Modifier.align(Alignment.BottomCenter))
                IconButton(onClick = { opened = null }, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding()) {
                    Icon(Icons.Default.Close, "关闭图片预览", tint = Color.White)
                }
            }
        }
    }
}
