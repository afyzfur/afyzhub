package com.afyzfur.afyzhub.data.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/** Durable private attachments. Only opaque IDs enter message text; arbitrary file paths are never read. */
object ChatImages {
    private lateinit var directory: File
    // 图片、文件及短视频共用私有目录。路径只由校验后的 UUID 构造，文件名仅作展示。
    private const val ID = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
    private val marker = Regex("!\\[图片附件\\]\\(afyzhub-image:($ID)\\)|!\\[([^\\[\\]\\r\\n]{1,100})\\]\\(afyzhub-file:($ID)\\.(pdf|txt|mp4|webm|mov)\\)")
    data class Attachment(val id: String, val extension: String, val name: String) {
        val isImage get() = extension == "jpg"
        val mime get() = when (extension) {
            "jpg" -> "image/jpeg"
            "txt" -> "text/plain"
            "pdf" -> "application/pdf"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            else -> error("不支持的附件类型")
        }
        val isVideo get() = mime.startsWith("video/")
        val reference get() = if (isImage) ChatImages.reference(id) else "![$name](afyzhub-file:$id.$extension)"
        fun file(): File = attachmentFile(id, extension)
    }
    fun initialize(context: Context) { directory = File(context.filesDir, "chat_images") }
    fun attachments(content: String): List<Attachment> = marker.findAll(content).map { match ->
        val (image, name, id, ext) = match.destructured
        if (image.isNotEmpty()) Attachment(image, "jpg", "图片附件") else Attachment(id, ext, name)
    }.distinctBy { it.id }.toList()
    fun ids(content: String): List<String> = attachments(content).filter { it.isImage }.map { it.id }
    fun draft(text: String, attachments: List<Attachment>): String = if (attachments.isEmpty()) text
        else text + "\n" + attachments.joinToString("\n") { it.reference }
    fun editableText(content: String): String {
        val first = marker.find(content) ?: return content
        val tail = content.substring(first.range.first)
        return if (marker.replace(tail, "").all { it == '\n' }) {
            content.substring(0, first.range.first).removeSuffix("\n")
        } else marker.replace(content, "")
    }
    fun text(content: String): String = marker.replace(content, "").trim()
    fun reference(id: String) = "![图片附件](afyzhub-image:$id)"
    private fun attachmentFile(id: String, ext: String): File {
        require(Regex(ID).matches(id) && ext in setOf("jpg", "txt", "pdf", "mp4", "webm", "mov"))
        return File(directory, "$id.$ext")
    }
    fun file(id: String): File = attachmentFile(id, "jpg")
    fun remove(content: String, id: String): String =
        draft(editableText(content), attachments(content).filterNot { it.id == id })

    suspend fun importFile(context: Context, uri: Uri, video: Boolean): Attachment = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val type = resolver.getType(uri)?.substringBefore(';')?.lowercase().orEmpty()
        val ext = when {
            video && type == "video/mp4" -> "mp4"
            video && type == "video/webm" -> "webm"
            video && type == "video/quicktime" -> "mov"
            video -> error("请选择 MP4、WebM 或 MOV 视频")
            type == "application/pdf" -> "pdf"
            type.startsWith("text/") || type == "application/json" -> "txt"
            else -> error("请选择 PDF 或 UTF-8 文本文件")
        }
        val column = android.provider.OpenableColumns.DISPLAY_NAME
        val name = resolver.query(uri, arrayOf(column), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }.orEmpty().replace(Regex("[\\[\\]\\p{Cntrl}/\\\\]"), "_").trim().take(100).ifBlank { "附件.$ext" }
        val item = Attachment(UUID.randomUUID().toString(), ext, name)
        val limit = if (ext == "txt") 256 * 1024 else 8 * 1024 * 1024
        directory.mkdirs()
        val target = item.file()
        try {
            checkNotNull(resolver.openInputStream(uri)) { "无法读取附件" }.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var size = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        size += count
                        require(size <= limit) { if (ext == "txt") "文本文件不能超过 256 KB" else "单个 PDF 或视频不能超过 8 MB" }
                        output.write(buffer, 0, count)
                    }
                    require(size > 0) { "附件为空" }
                }
            }
            if (ext == "txt") {
                val text = target.readText()
                require(text.isNotBlank() && '\u0000' !in text && '\uFFFD' !in text) { "请选择有效的 UTF-8 文本文件" }
            }
            item
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    fun saveGenerated(bytes: ByteArray): String {
        require(bytes.isNotEmpty() && bytes.size <= 20 * 1024 * 1024) { "生成图片为空或超过 20MB" }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outMimeType in listOf("image/jpeg", "image/png", "image/webp")) { "不支持的图片格式" }
        require(bounds.outWidth in 1..16384 && bounds.outHeight in 1..16384 &&
            bounds.outWidth.toLong() * bounds.outHeight <= 64_000_000) { "返回内容不是有效图片或图片尺寸过大" }
        directory.mkdirs()
        val id = UUID.randomUUID().toString()
        val target = file(id)
        try { target.writeBytes(bytes) } catch (e: Exception) { target.delete(); throw e }
        return id
    }
    suspend fun import(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= 20 * 1024 * 1024) { "图片超过 20MB，请选择较小的图片" }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: error("无法读取图片，请重新选择")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "无法识别此图片格式" }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }) ?: error("图片解码失败")
        val orientation = try {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (_: java.io.IOException) { ExifInterface.ORIENTATION_NORMAL }
        val matrix = Matrix().apply {
            when (orientation) {
                2 -> setScale(-1f, 1f)
                3 -> setRotate(180f)
                4 -> setScale(1f, -1f)
                5 -> { setRotate(90f); postScale(-1f, 1f) }
                6 -> setRotate(90f)
                7 -> { setRotate(-90f); postScale(-1f, 1f) }
                8 -> setRotate(-90f)
            }
        }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        val opaque = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(opaque).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(rotated, 0f, 0f, null) }
        val output = ByteArrayOutputStream()
        try {
            var quality = 85
            do {
                output.reset()
                check(opaque.compress(Bitmap.CompressFormat.JPEG, quality, output)) { "图片压缩失败" }
                quality -= 10
            } while (output.size() > 1500 * 1024 && quality >= 55)
            require(output.size() <= 2 * 1024 * 1024) { "图片过于复杂，请裁剪后再试" }
            directory.mkdirs()
            val id = UUID.randomUUID().toString()
            val target = file(id)
            try { target.writeBytes(output.toByteArray()) } catch (e: Exception) { target.delete(); throw e }
            id
        } finally {
            opaque.recycle()
            if (rotated !== decoded) rotated.recycle()
            decoded.recycle()
        }
    }
}
