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
        val mode = options.resolved(settings.provider, settings.model, settings.baseUrl) ?: error("尚未选择生图方式")
        val user = turns.lastOrNull { it.role == "user" } ?: error("没有生图提示词")
        require(ChatImages.attachments(user.content).all { it.isImage }) { "生图模式只能使用图片附件，请移除文件或视频" }
        val prompt = ChatImages.text(user.content).ifBlank { "请根据参考图片生成图片" }
        val refs = ChatImages.ids(user.content)
        require(refs.size <= 4) { "最多使用 4 张参考图片" }
        val images = refs.map { id ->
            val file = ChatImages.file(id)
            require(file.isFile) { "参考图片已丢失，请重新添加" }
            require(file.length() <= MAX_IMAGE_BYTES) { "参考图片超过 20MB" }
            file.readBytes()
        }
        val path = imageApiPath(mode, settings.model, images.isNotEmpty(), options)
        val body = if (mode == ImageGenerationMode.IMAGES && images.isNotEmpty()) {
            require(!settings.model.contains("dall-e-3", true)) { "DALL·E 3 不支持图片编辑，请移除参考图" }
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
        val request = Request.Builder().url(imageEndpoint(settings.baseUrl, path, mode == ImageGenerationMode.CUSTOM)).post(paidBody).apply {
            val key = settings.apiKey.trim()
            when {
                mode in setOf(ImageGenerationMode.GEMINI, ImageGenerationMode.IMAGEN) && key.isNotBlank() -> header("x-goog-api-key", key)
                mode == ImageGenerationMode.WEBUI && key.contains(":") -> header("Authorization", okhttp3.Credentials.basic(key.substringBefore(":"), key.substringAfter(":")))
                key.isNotBlank() -> header("Authorization", "Bearer $key")
            }
            if (mode == ImageGenerationMode.WAN) header("X-DashScope-Async", "enable")
        }.build()
        if (mode != ImageGenerationMode.WEBUI) require(settings.apiKey.isNotBlank()) { "请先配置 API Key" }
        val response = try {
            execute(request, MAX_RESPONSE_BYTES)
        } catch (e: java.io.InterruptedIOException) {
            throw IOException("生图等待超时。服务端可能仍在生成，请先查看服务端记录，勿连续重试。", e)
        }
        val submitted = try { json.parseToJsonElement(response.decodeToString()).jsonObject }
        catch (e: Exception) { throw IOException("生图服务未返回有效 JSON，请核对生图方式和接口地址", e) }
        val root = when (mode) {
            ImageGenerationMode.WAN -> awaitWan(submitted, settings)
            else -> submitted
        }
        val failure = root["error"]
        if (failure != null && failure != JsonNull) error(imageGenerationError(failure.toString()))
        val status = (root["status"] as? JsonPrimitive)?.contentOrNull
        check(status !in listOf("failed", "incomplete", "cancelled", "queued", "in_progress")) {
            "服务端返回 $status；当前只支持同步生图，请在服务端查看该任务，勿重复提交"
        }
        val result = if (mode == ImageGenerationMode.CUSTOM) options.extractResult(root) else parseGeneratedImages(root, mode)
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

    private suspend fun awaitWan(initial: JsonObject, settings: AppSettings): JsonObject {
        fun field(obj: JsonObject, key: String) = (obj[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val output = initial["output"] as? JsonObject ?: error(imageGenerationError(field(initial, "message")))
        if (field(output, "task_status") == "SUCCEEDED") return initial
        val id = field(output, "task_id")
        check(field(output, "task_status") in listOf("PENDING", "RUNNING")) {
            "百炼任务 $id：${field(output, "task_status")} ${field(output, "message").take(200)}"
        }
        require(id.matches(Regex("[a-zA-Z0-9_-]{1,128}"))) { "百炼未返回有效任务 ID，请检查服务端记录" }
        val poll = Request.Builder().url(imageEndpoint(settings.baseUrl, "api/v1/tasks/$id"))
            .header("Authorization", "Bearer ${settings.apiKey.trim()}").get().build()
        return kotlinx.coroutines.withTimeoutOrNull(600_000L) {
            repeat(120) { step ->
                kotlinx.coroutines.delay(if (step < 4) 2000L else 5000L)
                val current = try {
                    json.parseToJsonElement(execute(poll, 1024 * 1024).decodeToString()).jsonObject
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { throw IOException("百炼任务 $id 查询失败，请先查服务端记录，勿重新提交：${e.message?.take(200)}", e) }
                val state = current["output"] as? JsonObject ?: error("百炼任务 $id 查询格式异常")
                when (val status = field(state, "task_status")) {
                    "PENDING", "RUNNING" -> Unit
                    "SUCCEEDED" -> return@withTimeoutOrNull current
                    else -> error("百炼任务 $id：$status ${field(state, "message").take(200)}")
                }
            }
            null
        } ?: error("等待百炼任务 $id 超时；服务端可能仍在计费，请查任务记录后再决定是否重试")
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

internal fun imageEndpoint(baseUrl: String, path: String, custom: Boolean = false): HttpUrl {
    val base = baseUrl.toHttpUrlOrNull() ?: error("API 地址无效")
    val existing = base.pathSegments.filter { it.isNotEmpty() }.toMutableList()
    val requested = path.split('/')
    if (!custom && existing.lastOrNull() in listOf("v1", "v1beta") && existing.lastOrNull() != requested.firstOrNull()) existing.removeAt(existing.lastIndex)
    if (!custom && requested.take(2) == listOf("api", "v1") && existing.lastOrNull() == "compatible-mode") existing.removeAt(existing.lastIndex)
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
