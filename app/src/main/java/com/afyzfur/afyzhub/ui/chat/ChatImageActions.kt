package com.afyzfur.afyzhub.ui.chat

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.afyzfur.afyzhub.data.image.ChatImages
import com.afyzfur.afyzhub.data.image.imageMime
import com.afyzfur.afyzhub.data.image.imageExtension
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun ChatImageActions(id: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var exportId by remember { mutableStateOf<String?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/*")) { uri ->
        val selected = exportId
        exportId = null
        busy = false
        if (uri != null && selected != null) {
            busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        checkNotNull(context.contentResolver.openOutputStream(uri)) { "无法写入所选位置" }.use { output ->
                            ChatImages.file(selected).inputStream().use { it.copyTo(output) }
                        }
                    }
                    Toast.makeText(context, "图片已保存", Toast.LENGTH_SHORT).show()
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { Toast.makeText(context, e.message ?: "保存失败", Toast.LENGTH_LONG).show() }
                finally { busy = false }
            }
        }
    }
    Row(modifier.navigationBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(enabled = !busy, onClick = {
            val file = ChatImages.file(id)
            if (file.isFile) {
                val header = file.inputStream().use { input -> ByteArray(12).also { input.read(it) } }
                exportId = id
                busy = true
                saver.launch("AfyzHub-${System.currentTimeMillis()}.${imageExtension(header)}")
            } else Toast.makeText(context, "图片已丢失", Toast.LENGTH_SHORT).show()
        }) { Text("保存图片", color = Color.White) }
        TextButton(enabled = !busy, onClick = {
            busy = true
            scope.launch {
                try {
                    val shared = withContext(Dispatchers.IO) {
                        val source = ChatImages.file(id)
                        val header = source.inputStream().use { input -> ByteArray(12).also { input.read(it) } }
                        val directory = File(context.cacheDir, "shared_images").apply { mkdirs() }
                        directory.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }?.forEach { it.delete() }
                        val copy = File(directory, "$id.${imageExtension(header)}")
                        source.copyTo(copy, overwrite = true)
                        copy to imageMime(header)
                    }
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.images", shared.first)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = shared.second
                        putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = android.content.ClipData.newUri(context.contentResolver, "图片", uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "分享图片"))
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { Toast.makeText(context, e.message ?: "分享失败", Toast.LENGTH_LONG).show() }
                finally { busy = false }
            }
        }) { Text(if (busy) "正在处理…" else "分享图片", color = Color.White) }
    }
}