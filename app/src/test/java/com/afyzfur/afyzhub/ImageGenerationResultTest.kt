package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.image.imageGenerationError
import com.afyzfur.afyzhub.data.image.parseGeneratedImages
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ImageGenerationResultTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun parsesOpenAiBase64AndUrlAndRemovesImageMarkdownFromText() {
        val result = parseGeneratedImages(json.parseToJsonElement("""
            {"data":[{"b64_json":"YWJj"},{"url":"https://cdn.example.test/a.png"}],"choices":[{"message":{"content":"Done ![image](https://cdn.example.test/a.png)"}}]}
        """).jsonObject)
        assertEquals(2, result.images.size)
        assertTrue(result.images.any { it.data == "YWJj" })
        assertTrue(result.images.any { it.url == "https://cdn.example.test/a.png" })
        assertEquals("Done", result.text)
    }

    @Test fun parsesGeminiInlineDataAndResponsesImageCall() {
        val result = parseGeneratedImages(json.parseToJsonElement("""
            {"candidates":[{"content":{"parts":[{"text":"ready"},{"inlineData":{"mimeType":"image/png","data":"cG5n"}}]}}],"output":[{"type":"image_generation_call","result":"aW1n"}]}
        """).jsonObject)
        assertEquals(2, result.images.size)
        assertEquals("ready", result.text)
    }

    @Test fun channelFailureExplainsThatClientCannotRestoreUpstreamCapacity() {
        val message = imageGenerationError("HTTP 503 model_not_found No available channel for model gpt-image-2.6")
        assertTrue(message.contains("分组"))
        assertTrue(message.contains("无法恢复"))
    }
}