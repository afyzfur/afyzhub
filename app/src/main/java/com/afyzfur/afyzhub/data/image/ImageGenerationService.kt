package com.afyzfur.afyzhub.data.image

import com.afyzfur.afyzhub.data.remote.provider.*
import com.afyzfur.afyzhub.data.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** One user action creates exactly one POST. A timeout/cancellation never triggers a paid retry. */
class ImageGenerationService(client: OkHttpClient) {
    private val client = client.newBuilder().retryOnConnectionFailure(false)
        .followRedirects(false).followSslRedirects(false)
        .readTimeout(10, TimeUnit.MINUTES).writeTimeout(2, TimeUnit.MINUTES).callTimeout(12, TimeUnit.MINUTES).build()
    private val downloads = this.client.newBuilder().followRedirects(true).build()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun generate(turns: List<ChatTurn>, settings: AppSettings): CompletionResult = withContext(Dispatchers.IO) {
        val options = settings.imageGeneration
        options.validate()
        val mode = options.resolved(settings.provider, settings.model) ?: error("尚未选择生图方式")
        val user = turns.lastOrNull { it.role == "user" } ?: error("没有生图提示词")
        val prompt = ChatImages.text(user.content).ifBlank { "请根据参考图片生成图片" }
        val refs = ChatImages.ids(user.content)
        require(refs.size <= 4) { "最多使用 4 张参考图片" }
        val images = refs.map { id ->
            val file = ChatImages.file(id)
            require(file.isFile) { "参考图片已丢失，请重新添加" }
            require(file.length() <= MAX_IMAGE_BYTES) { "参考图片超过 20MB" }
            file.readBytes()
        }
        val path = when (mode) {
            ImageGenerationMode.IMAGES -> if (images.isEmpty()) "v1/images/generations" else "v1/images/edits"
            ImageGenerationMode.GEMINI -> "v1beta/models/${settings.model.removePrefix("models/")}:generateContent"
            ImageGenerationMode.RESPONSES -> "v1/responses"
            ImageGenerationMode.CHAT -> "v1/chat/completions"
            else -> error("无效的生图方式")
        }
        val body = if (mode == ImageGenerationMode.IMAGES && images.isNotEmpty()) {
            require(!settings.model.lowercase().contains("dall-e-3")) { "DALL·E 3 不支持图片编辑，请移除参考图" }
            require(!settings.model.contains("dall-e-2", true)) { "DALL·E 2 编辑要求 PNG 蒙版；请使用 GPT Image 参考图编辑" }
            val fields = imageGenerationFields(settings.model, prompt, options)
            MultipartBody.Builder().setType(MultipartBody.FORM).apply {
                fields.forEach { (key, value) -> addFormDataPart(key, value.jsonPrimitive.content) }
                images.forEachIndexed { index, bytes ->
                    addFormDataPart(if (images.size == 1) "image" else "image[]", "reference-$index.${imageExtension(bytes)}",
                        bytes.toRequestBody(imageMime(bytes).toMediaType()))
                }
            }.build()
        } else {
            buildImageGenerationRequest(mode, settings.model, prompt, images, options).toString()
                .toRequestBody("application/json".toMediaType())
        }
        // OkHttp may follow Retry-After: 0 on HTTP 503 even with connection retries disabled.
        // Mark the paid body one-shot so no automatic follow-up can resend it.
        val paidBody = object : RequestBody() {
            override fun contentType() = body.contentType()
            override fun contentLength() = body.contentLength()
            override fun isOneShot() = true
            override fun writeTo(sink: okio.BufferedSink) = body.writeTo(sink)
        }
        val request = Request.Builder().url(imageEndpoint(settings.baseUrl, path)).post(paidBody).apply {
            if (mode == ImageGenerationMode.GEMINI) header("x-goog-api-key", settings.apiKey)
            else header("Authorization", "Bearer ${settings.apiKey}")
        }.build()
        val response = try {
            execute(request, MAX_RESPONSE_BYTES)
        } catch (e: java.io.InterruptedIOException) {
            throw IOException("生图等待超时。服务端可能仍在生成，请先查看服务端记录，勿连续重试。", e)
        }
        val root = try { json.parseToJsonElement(response.decodeToString()).jsonObject }
        catch (e: Exception) { throw IOException("生图服务未返回有效 JSON，请核对生图方式和接口地址", e) }
        val failure = root["error"] as? JsonObject
        if (failure != null) error(imageGenerationError(failure.toString()))
        val status = (root["status"] as? JsonPrimitive)?.contentOrNull
        check(status !in listOf("failed", "incomplete", "cancelled", "queued", "in_progress")) {
            "服务端返回 $status；当前只支持同步生图，请在服务端查看该任务，勿重复提交"
        }
        val result = parseGeneratedImages(root)
        check(result.images.size <= 4) { "服务返回超过 4 张图片，请在服务端查看结果" }
        if (result.images.isEmpty()) {
            val detail = result.text.take(300)
            error("未收到图片。${if (detail.isNotBlank()) detail else "请确认模型支持所选生图方式，并检查服务端内容审核或任务记录"}")
        }
        val saved = mutableListOf<String>()
        try {
            result.images.forEach { image ->
                val bytes = if (image.data != null) {
                    require(image.data.length <= MAX_IMAGE_BYTES * 4 / 3 + 1024) { "生成图片超过 20MB" }
                    Base64.getMimeDecoder().decode(image.data)
                } else {
                    val url = checkNotNull(image.url).toHttpUrlOrNull() ?: error("无效的图片地址")
                    // Never forward API credentials to a generated image's host.
                    execute(Request.Builder().url(url).get().build(), MAX_IMAGE_BYTES, true)
                }
                saved += ChatImages.saveGenerated(bytes)
            }
            CompletionResult(
                result.text + "\n" + saved.joinToString("\n") { ChatImages.reference(it) },
                parseTokenUsage(JsonObject(root.filterKeys { it in listOf("usage", "usage_metadata", "usageMetadata") }).toString(), json)
            )
        } catch (e: Exception) {
            saved.forEach { ChatImages.file(it).delete() }
            throw e
        }
    }

    private suspend fun execute(request: Request, limit: Int, download: Boolean = false): ByteArray =
        suspendCancellableCoroutine { continuation ->
            val call = (if (download) downloads else client).newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }
                override fun onResponse(call: Call, response: Response) {
                    try {
                        val bytes = response.use {
                            if (!it.isSuccessful) {
                                val detail = it.body?.byteStream()?.use { stream ->
                                    val buffer = ByteArray(4096); val count = stream.read(buffer)
                                    if (count > 0) String(buffer, 0, count) else ""
                                }.orEmpty()
                                throw IOException("HTTP ${it.code}：" + imageGenerationError(detail))
                            }
                            val body = it.body ?: throw IOException("服务返回空内容")
                            require(body.contentLength() <= limit) { "服务返回的数据过大" }
                            body.byteStream().use { stream ->
                                val output = ByteArrayOutputStream()
                                val buffer = ByteArray(8192)
                                while (true) {
                                    val count = stream.read(buffer)
                                    if (count < 0) break
                                    require(output.size() + count <= limit) { "服务返回的数据过大" }
                                    output.write(buffer, 0, count)
                                }
                                output.toByteArray()
                            }
                        }
                        if (continuation.isActive) continuation.resume(bytes)
                    } catch (e: Exception) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                    }
                }
            })
        }
    private companion object {
        const val MAX_IMAGE_BYTES = 20 * 1024 * 1024
        const val MAX_RESPONSE_BYTES = 112 * 1024 * 1024
    }
}

internal fun imageEndpoint(baseUrl: String, path: String): HttpUrl {
    val base = baseUrl.toHttpUrlOrNull() ?: error("API 地址无效")
    val existing = base.pathSegments.filter { it.isNotEmpty() }.toMutableList()
    val requested = path.split('/')
    if (existing.lastOrNull() in listOf("v1", "v1beta") && existing.lastOrNull() != requested.firstOrNull()) existing.removeAt(existing.lastIndex)
    val overlap = (minOf(existing.size, requested.size) downTo 1).firstOrNull {
        existing.takeLast(it) == requested.take(it)
    } ?: 0
    return base.newBuilder().encodedPath("/").apply {
        (existing + requested.drop(overlap)).forEach { addPathSegment(it) }
    }.build()
}

internal fun imageGenerationError(detail: String): String = when {
    detail.contains("No available channel", true) || detail.contains("model_not_found", true) ->
        "当前 API Key 的分组没有可用的模型渠道。请核对模型名、Key 分组与生图方式，或联系中转站；切换客户端协议无法恢复不可用渠道。"
    else -> detail.take(500).ifBlank { "生图请求失败，请检查服务端记录" }
}

internal fun imageMime(bytes: ByteArray): String = when {
    bytes.size >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() -> "image/png"
    bytes.size >= 12 && String(bytes, 0, 4) == "RIFF" -> "image/webp"
    else -> "image/jpeg"
}
internal fun imageExtension(bytes: ByteArray): String = imageMime(bytes).substringAfter('/')
