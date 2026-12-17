package com.afyzfur.afyzhub.data.remote.provider

import com.afyzfur.afyzhub.data.image.ChatImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.util.Base64

/** Expand durable local references only in user turns, immediately before the request. */
internal suspend fun withChatImages(body: String, protocol: String, json: Json): String =
    withContext(Dispatchers.IO) {
        var total = 0L
        expandChatImages(body, protocol, json) { id ->
            val file = ChatImages.file(id)
            require(file.isFile) { "历史图片附件已丢失，请重新添加图片或新建对话" }
            total += file.length()
            require(file.length() <= 2 * 1024 * 1024 && total <= 16 * 1024 * 1024) {
                "当前上下文图片过多，请缩短上下文或新建对话"
            }
            file.readBytes().let { "data:${com.afyzfur.afyzhub.data.image.imageMime(it)};base64," + Base64.getEncoder().encodeToString(it) }
        }
    }

internal fun expandChatImages(
    body: String, protocol: String, json: Json, load: (String) -> String
): String {
    val root = json.parseToJsonElement(body).jsonObject
    val key = if (protocol == "gemini") "contents" else "messages"
    val items = root[key] as? JsonArray ?: return body
    var changed = false
    val replaced = items.map { element ->
        val item = element.jsonObject
        if (item["role"]?.jsonPrimitive?.content != "user") return@map element
        val text = if (protocol == "gemini") {
            (item["parts"] as? JsonArray)?.joinToString("\n") {
                it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty()
            }.orEmpty()
        } else (item["content"] as? JsonPrimitive)?.content ?: return@map element
        val ids = ChatImages.ids(text)
        if (ids.isEmpty()) return@map element
        require(ids.size <= 4) { "每条消息最多添加 4 张图片" }
        changed = true
        val blocks = buildJsonArray {
            val plain = ChatImages.text(text)
            if (plain.isNotBlank()) add(buildJsonObject {
                if (protocol != "gemini") put("type", "text")
                put("text", plain)
            })
            ids.forEach { id ->
                val loaded = load(id)
                val mime = if (loaded.startsWith("data:image/")) loaded.substringAfter("data:").substringBefore(';') else "image/jpeg"
                val data = if (loaded.startsWith("data:image/")) loaded.substringAfter(";base64,") else loaded
                add(buildJsonObject {
                    when (protocol) {
                        "gemini" -> putJsonObject("inlineData") {
                            put("mimeType", mime); put("data", data)
                        }
                        "anthropic" -> {
                            put("type", "image")
                            putJsonObject("source") {
                                put("type", "base64"); put("media_type", mime); put("data", data)
                            }
                        }
                        else -> {
                            put("type", "image_url")
                            putJsonObject("image_url") { put("url", "data:$mime;base64,$data") }
                        }
                    }
                })
            }
        }
        JsonObject(item + ((if (protocol == "gemini") "parts" else "content") to blocks))
    }
    return if (changed) JsonObject(root + (key to JsonArray(replaced))).toString() else body
}
