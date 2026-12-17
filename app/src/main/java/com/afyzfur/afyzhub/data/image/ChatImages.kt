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
    private val marker = Regex("!\\[图片附件\\]\\(afyzhub-image:([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\\)")
    fun initialize(context: Context) { directory = File(context.filesDir, "chat_images") }
    fun ids(content: String): List<String> = marker.findAll(content).map { it.groupValues[1] }.distinct().toList()
    fun editableText(content: String): String {
        val first = marker.find(content) ?: return content
        val tail = content.substring(first.range.first)
        return if (marker.replace(tail, "").all { it == '\n' }) {
            content.substring(0, first.range.first).removeSuffix("\n")
        } else marker.replace(content, "")
    }
    fun text(content: String): String = marker.replace(content, "").trim()
    fun reference(id: String) = "![图片附件](afyzhub-image:$id)"
    fun file(id: String): File {
        require(Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}").matches(id))
        return File(directory, "$id.jpg")
    }
    fun remove(content: String, id: String): String {
        val remaining = ids(content).filterNot { it == id }
        val plain = editableText(content)
        return if (remaining.isEmpty()) plain else plain + "\n" + remaining.joinToString("\n") { reference(it) }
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
