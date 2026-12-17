package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.image.*
import com.afyzfur.afyzhub.domain.model.AiProvider
import kotlinx.serialization.json.int
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class ImageGenerationRequestTest {
    @Test fun autoModeRecognizesOnlyKnownImageModels() {
        val options = ImageGenerationOptions()
        assertEquals(ImageGenerationMode.IMAGES, options.resolved(AiProvider.OPENAI, "gpt-image-1"))
        assertEquals(ImageGenerationMode.IMAGES, options.resolved(AiProvider.OPENAI, "dall-e-3"))
        assertEquals(ImageGenerationMode.GEMINI, options.resolved(AiProvider.GEMINI, "gemini-2.5-flash-image"))
        assertNull(options.resolved(AiProvider.OPENAI, "gpt-4.1"))
    }

    @Test fun openAiRequestKeepsSupportedParametersAndLimits() {
        val request = imageGenerationFields(
            "gpt-image-1", "a red lantern", ImageGenerationOptions(
                aspect = "3:2", resolution = "1K", quality = "high", count = 2
            )
        )
        assertEquals("gpt-image-1", request["model"]?.jsonPrimitive?.content)
        assertEquals("1536x1024", request["size"]?.jsonPrimitive?.content)
        assertEquals(2, request["n"]?.jsonPrimitive?.int)
        assertEquals("high", request["quality"]?.jsonPrimitive?.content)
    }

    @Test fun responsesRequestUsesSingleImageToolAndDoesNotStore() {
        val request = buildImageGenerationRequest(
            ImageGenerationMode.RESPONSES, "gpt-4.1", "draw a cat", emptyList(), ImageGenerationOptions()
        )
        assertEquals(false, request["store"]?.jsonPrimitive?.boolean)
        assertEquals("image_generation", request["tools"]?.jsonArray?.single()?.jsonObject?.get("type")?.jsonPrimitive?.content)
        assertEquals("image_generation", request["tool_choice"]?.jsonObject?.get("type")?.jsonPrimitive?.content)
    }

    @Test fun unsupportedCombinationFailsBeforeNetwork() {
        assertThrows(IllegalArgumentException::class.java) {
            imageGenerationFields("dall-e-3", "cat", ImageGenerationOptions(count = 2))
        }
        assertThrows(IllegalArgumentException::class.java) {
            buildImageGenerationRequest(ImageGenerationMode.GEMINI, "gemini-image", "cat", emptyList(), ImageGenerationOptions(count = 2))
        }
    }

    @Test fun geminiReferenceRequestIncludesMimeAndImageOutputSettings() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
        val request = buildImageGenerationRequest(ImageGenerationMode.GEMINI, "gemini-image", "edit", listOf(png),
            ImageGenerationOptions(aspect = "16:9", resolution = "2K"))
        val config = request.getValue("generationConfig").jsonObject
        assertTrue(config.getValue("responseModalities").jsonArray.any { it.jsonPrimitive.content == "IMAGE" })
        assertEquals("2K", config.getValue("imageConfig").jsonObject.getValue("imageSize").jsonPrimitive.content)
        val parts = request.getValue("contents").jsonArray.single().jsonObject.getValue("parts").jsonArray
        assertEquals("image/png", parts.last().jsonObject.getValue("inlineData").jsonObject.getValue("mimeType").jsonPrimitive.content)
    }

    @Test fun endpointDoesNotDuplicateV1Path() {
        assertEquals("https://example.test/v1/images/generations", imageEndpoint("https://example.test/v1/", "v1/images/generations").toString())
        assertEquals("https://example.test/v1/images/generations", imageEndpoint("https://example.test/", "v1/images/generations").toString())
    }
}