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
    private const val MIME = "[a-z0-9][a-z0-9!#&^_.+-]{0,126}/[a-z0-9][a-z0-9!#&^_.+-]{0,126}"
    private val mimePattern = Regex(MIME)
    // Keep old references readable. Generic files use a fixed storage suffix, never their display name.
    private val marker = Regex("!\\[图片附件\\]\\(afyzhub-image:($ID)\\)|!\\[([^\\[\\]\\r\\n]{1,100})\\]\\(afyzhub-file:($ID)\\.(?:(pdf|txt|mp4|webm|mov)|bin:($MIME))\\)")
    data class Attachment(val id: String, val extension: String, val name: String, val mime: String = when (extension) {
            "jpg" -> "image/jpeg"
            "txt" -> "text/plain"
            "pdf" -> "application/pdf"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            else -> "application/octet-stream"
        }
    ) {
        val isImage get() = extension == "jpg"
        val isVideo get() = mime.startsWith("video/")
        val reference get() = if (isImage) ChatImages.reference(id) else {
            val format = if (extension == "bin") "bin:$mime" else extension
            "![$name](afyzhub-file:$id.$format)"
        }
        fun file(): File = attachmentFile(id, extension)
    }
    fun initialize(context: Context) { directory = File(context.filesDir, "chat_images") }
    fun attachments(content: String): List<Attachment> = marker.findAll(content).map { match ->
        val (image, name, id, ext, mime) = match.destructured
        when {
            image.isNotEmpty() -> Attachment(image, "jpg", "图片附件")
            mime.isNotEmpty() -> Attachment(id, "bin", name, mime)
            else -> Attachment(id, ext, name)
        }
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
        require(Regex(ID).matches(id) && ext in setOf("jpg", "txt", "pdf", "mp4", "webm", "mov", "bin"))
        return File(directory, "$id.$ext")
    }
    fun file(id: String): File = attachmentFile(id, "jpg")
    fun remove(content: String, id: String): String =
        draft(editableText(content), attachments(content).filterNot { it.id == id })

    suspend fun importFile(context: Context, uri: Uri, video: Boolean): Attachment = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val column = android.provider.OpenableColumns.DISPLAY_NAME
        val name = resolver.query(uri, arrayOf(column), null, null, null)?.use {
            val index = it.getColumnIndex(column)
            if (index >= 0 && it.moveToFirst()) it.getString(index) else null
        }.orEmpty().replace(Regex("[\\[\\]\\p{Cntrl}/\\\\]"), "_").trim().take(100).ifBlank { if (video) "视频" else "附件" }
        val declared = resolver.getType(uri)?.substringBefore(';')?.trim()?.lowercase()
        val mime = declared?.takeIf { it != "application/octet-stream" && mimePattern.matches(it) }
            ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
                ?.takeIf { mimePattern.matches(it) }
            ?: if (video) "video/unknown" else "application/octet-stream"
        val item = Attachment(UUID.randomUUID().toString(), "bin", name, mime)
        val limit = 8 * 1024 * 1024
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
                        require(size <= limit) { "单个文件或视频不能超过 8 MB" }
                        output.write(buffer, 0, count)
                    }
                    require(size > 0) { "附件为空" }
                }
            }
            // Keep small UTF-8 documents readable to text-only models. Binary, non-UTF-8 and
            // larger documents use the same byte-preserving path as every other file.
            if ((mime.startsWith("text/") || mime == "application/json") && target.length() <= 256 * 1024L) {
                val text = target.readText()
                if (text.isNotBlank() && '\u0000' !in text && '\uFFFD' !in text) {
                    val plain = Attachment(item.id, "txt", name)
                    if (target.renameTo(plain.file())) return@withContext plain
                }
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
