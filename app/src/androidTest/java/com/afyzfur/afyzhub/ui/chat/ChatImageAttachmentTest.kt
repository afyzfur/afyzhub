package com.afyzfur.afyzhub.ui.chat

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.afyzfur.afyzhub.data.image.ChatImages
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class ChatImageAttachmentTest {
    @get:Rule val compose = createComposeRule()

    @Test fun chatMenuShowsVideoDirectlyAfterImagesAndPlainFileLabel() {
        compose.setContent {
            MaterialTheme {
                ChatInputBar("", {}, {}, {}, "OpenAI", isLoading = false, applyWindowInsets = false)
            }
        }
        compose.onNodeWithContentDescription("添加附件").performClick()
        val positions = listOf("图片", "视频", "拍照", "文件").map {
            compose.onNodeWithText(it).assertIsEnabled().fetchSemanticsNode().boundsInRoot.top
        }
        assertTrue(positions.zipWithNext().all { (a, b) -> a < b })
    }

    @Test fun binaryFileKeepsBytesAndNameAcrossDraftRoundTrip() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ChatImages.initialize(context)
        val dir = File(context.cacheDir, "shared_images").apply { mkdirs() }
        val source = File.createTempFile("archive", ".unknown-format", dir)
        try {
            val bytes = byteArrayOf(0, 1, -1, 64)
            source.writeBytes(bytes)
            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.images", source)
            val item = ChatImages.importFile(context, uri, video = false)
            try {
                val restored = ChatImages.attachments(item.reference).single()
                assertEquals(source.name, restored.name)
                assertEquals("application/octet-stream", restored.mime)
                assertArrayEquals(bytes, restored.file().readBytes())
            } finally { item.file().delete() }
        } finally { source.delete() }
    }

    @Test fun textFileIsImportedAndRemovable() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ChatImages.initialize(context)
        val dir = File(context.cacheDir, "shared_images").apply { mkdirs() }
        val source = File.createTempFile("notes", ".txt", dir)
        try {
            source.writeText("示例内容")
            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.images", source)
            val item = ChatImages.importFile(context, uri, video = false)
            try {
                assertEquals("示例内容", item.file().readText())
                var removed: String? = null
                compose.setContent { MaterialTheme { ChatImageStrip(item.reference) { removed = it } } }
                compose.onNodeWithContentDescription("移除附件 ${source.name}").performClick()
                compose.runOnIdle { assertEquals(item.id, removed) }
            } finally { item.file().delete() }
        } finally { source.delete() }
    }

    @Test fun importedImagePersistsAndCanBePreviewedAndRemoved() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ChatImages.initialize(context)
        val source = File.createTempFile("image-test", ".png", context.cacheDir)
        val bitmap = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888)
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        var id: String? = null
        try {
            val imported = ChatImages.import(context, Uri.fromFile(source))
            id = imported
            assertTrue(ChatImages.file(imported).isFile)
            var removed: String? = null
            compose.setContent { MaterialTheme { ChatImageStrip(ChatImages.reference(imported)) { removed = it } } }
            compose.onNodeWithContentDescription("查看图片附件").performClick()
            compose.onNodeWithContentDescription("关闭图片预览").performClick()
            compose.onNodeWithContentDescription("移除图片附件").performClick()
            compose.runOnIdle { assertEquals(imported, removed) }
        } finally {
            id?.let { ChatImages.file(it).delete() }
            source.delete()
        }
    }
}