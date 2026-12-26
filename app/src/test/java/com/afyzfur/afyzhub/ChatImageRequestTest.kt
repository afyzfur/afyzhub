package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.image.ChatImages
import com.afyzfur.afyzhub.data.remote.provider.expandChatImages
import com.afyzfur.afyzhub.data.log.redactRequestBody
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ChatImageRequestTest {
    private val id = "12345678-1234-1234-1234-123456789abc"
    private val json = Json
    private fun body(protocol: String, text: String, role: String = "user") = buildJsonObject {
        putJsonArray(if (protocol == "gemini") "contents" else "messages") {
            add(buildJsonObject {
                put("role", role)
                if (protocol == "gemini") putJsonArray("parts") { add(buildJsonObject { put("text", text) }) }
                else put("content", text)
            })
        }
    }.toString()

    @Test fun expandsEachProtocolWithoutLeakingLocalReference() {
        for (protocol in listOf("openai", "anthropic", "gemini")) {
            val input = body(protocol, "看看这张图\n" + ChatImages.reference(id))
            val expanded = expandChatImages(input, protocol, json) { assertEquals(id, it); "BASE64_IMAGE" }
            assertFalse(expanded.contains("afyzhub-image"))
            assertTrue(expanded.contains("看看这张图"))
            assertTrue(expanded.contains(when (protocol) {
                "openai" -> "image_url"
                "anthropic" -> "media_type"
                else -> "inlineData"
            }))
            assertFalse(redactRequestBody(expanded).orEmpty().contains("BASE64_IMAGE"))
        }
    }
    @Test fun plainTextAndAssistantReferencesAreUntouched() {
        for (protocol in listOf("openai", "anthropic", "gemini")) {
            val plain = body(protocol, "普通文字")
            assertEquals(plain, expandChatImages(plain, protocol, json) { error("unexpected read") })
            val assistant = body(protocol, ChatImages.reference(id), "assistant")
            assertEquals(assistant, expandChatImages(assistant, protocol, json) { error("unexpected read") })
        }
    }
    @Test fun pdfAndTextUseProtocolBlocksAndAreRedacted() {
        val pdf = ChatImages.Attachment(id, "pdf", "参考.pdf")
        val txt = ChatImages.Attachment("12345678-1234-1234-1234-123456789abd", "txt", "notes.txt")
        val draft = ChatImages.draft("问题\n", listOf(pdf, txt))
        assertEquals("问题\n", ChatImages.editableText(draft))
        assertEquals(listOf(txt), ChatImages.attachments(ChatImages.remove(draft, id)))
        for (protocol in listOf("openai", "anthropic", "gemini")) {
            val result = expandChatImages(body(protocol, draft), protocol, json, loadFile = {
                if (it == pdf) "PDF_DATA" else "TEXT_DATA"
            }) { error("unexpected image") }
            assertFalse(result.contains("afyzhub-file:"))
            assertTrue(result.contains(when (protocol) {
                "openai" -> "file_data"
                "anthropic" -> "document"
                else -> "inlineData"
            }))
            for (payload in listOf("TEXT_DATA", "PDF_DATA")) {
                assertTrue(result.contains(payload))
                assertFalse(redactRequestBody(result).orEmpty().contains(payload))
            }
        }
    }

    @Test fun videosAndArbitraryFilesRoundTripAndReachEveryChatProtocol() {
        val video = ChatImages.Attachment(id, "mp4", "clip.mp4")
        val file = ChatImages.Attachment("12345678-1234-1234-1234-123456789abd", "bin", "资料.zip", "application/zip")
        val draft = ChatImages.draft("问题", listOf(video, file))
        assertEquals(listOf(video, file), ChatImages.attachments(draft))
        assertEquals("问题", ChatImages.editableText(ChatImages.remove(draft, video.id)))
        for (protocol in listOf("openai", "openai_responses", "anthropic", "gemini")) {
            val result = expandChatImages(body(protocol, draft), protocol, json, loadFile = {
                if (it == video) "VIDEO_DATA" else "ARCHIVE_DATA"
            }) { error("unexpected image") }
            assertFalse(result.contains("afyzhub-file"))
            assertTrue(result.contains("video/mp4"))
            assertTrue(result.contains("application/zip"))
            assertTrue(result.contains(when (protocol) {
                "openai" -> "video_url"
                "openai_responses" -> "file_data"
                "anthropic" -> "document"
                else -> "inlineData"
            }))
            val log = redactRequestBody(result).orEmpty()
            for (payload in listOf("VIDEO_DATA", "ARCHIVE_DATA")) {
                assertTrue(result.contains(payload))
                assertFalse(log.contains(payload))
            }
        }
    }

    @Test fun imageOnlyAndMultipleImagesRemainValid() {
        val second = "12345678-1234-1234-1234-123456789abd"
        val expanded = expandChatImages(body("openai", ChatImages.reference(id) + "\n" + ChatImages.reference(second)), "openai", json) { "IMAGE" }
        val blocks = json.parseToJsonElement(expanded).jsonObject.getValue("messages").jsonArray[0].jsonObject.getValue("content").jsonArray
        assertEquals(2, blocks.size)
        val draft = "  保留输入空格  \n\n" + ChatImages.reference(id)
        assertEquals("  保留输入空格  \n", ChatImages.editableText(draft))
        assertEquals(listOf(second), ChatImages.ids(ChatImages.remove(draft + "\n" + ChatImages.reference(second), id)))
    }
}
