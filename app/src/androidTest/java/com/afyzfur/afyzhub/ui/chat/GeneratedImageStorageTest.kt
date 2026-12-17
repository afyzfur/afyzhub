package com.afyzfur.afyzhub.ui.chat

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.afyzfur.afyzhub.data.image.ChatImages
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class GeneratedImageStorageTest {
    @get:Rule val compose = createComposeRule()
    @Test fun generatedPngKeepsOriginalBytesAndPreviewExposesSaveAndShare() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ChatImages.initialize(context)
        val bitmap = Bitmap.createBitmap(32, 64, Bitmap.Config.ARGB_8888)
        val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        bitmap.recycle()
        val id = ChatImages.saveGenerated(bytes)
        try {
            assertArrayEquals(bytes, ChatImages.file(id).readBytes())
            compose.setContent { MaterialTheme { ChatImageStrip(ChatImages.reference(id), large = true) } }
            compose.onNodeWithContentDescription("查看图片附件").performClick()
            compose.onNodeWithText("保存图片").assertExists()
            compose.onNodeWithText("分享图片").assertExists()
            compose.onNodeWithContentDescription("关闭图片预览").performClick()
            val dir = File(context.cacheDir, "shared_images").apply { mkdirs() }
            val shared = File(dir, "$id.png")
            try {
                ChatImages.file(id).copyTo(shared, overwrite = true)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.images", shared)
                context.contentResolver.openInputStream(uri).use { input -> assertArrayEquals(bytes, input?.readBytes()) }
            } finally { shared.delete() }
        } finally { ChatImages.file(id).delete() }
    }
    @Test fun nonImageResponseIsRejected() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ChatImages.initialize(context)
        try {
            ChatImages.saveGenerated("not an image".toByteArray())
            fail("non-image body must not be persisted")
        } catch (_: IllegalArgumentException) { }
    }
}