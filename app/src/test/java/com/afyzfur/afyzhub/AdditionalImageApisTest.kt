package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.image.*
import com.afyzfur.afyzhub.domain.model.AiProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class AdditionalImageApisTest {
    @Test fun autoModeUsesKnownModelAndHostPairs() {
        val options = ImageGenerationOptions()
        assertEquals(ImageGenerationMode.OPENROUTER_IMAGES, options.resolved(AiProvider.OPENAI, "google/gemini-2.5-flash-image", "https://openrouter.ai/api/v1/"))
        assertEquals(ImageGenerationMode.SILICONFLOW, options.resolved(AiProvider.OPENAI, "Qwen/Qwen-Image", "https://api.siliconflow.com/v1/"))
        assertNull(options.resolved(AiProvider.OPENAI, "mystery-draw-9000", "https://relay.example/v1/"))
    }

    @Test fun minimalCompatOmitsOptionalVendorSpecificFields() {
        val body = additionalImageBody(ImageGenerationMode.COMPAT, "provider/image-model", "draw a fox", emptyList(), ImageGenerationOptions())
        assertEquals(setOf("model", "prompt"), body.keys)
    }

    @Test fun customTemplateJsonEscapesPromptAndExtractsImageUrlOrBase64() {
        val options = ImageGenerationOptions(mode = ImageGenerationMode.CUSTOM, customPath = "images/create",
            customBody = """{"input":"{{prompt}}","model":"{{model}}","w":"{{width}}"}""", resultPath = "output.results.*.url")
        val request = options.renderTemplate("cold/model", "a \"quoted\" prompt", emptyList())
        assertEquals("a \"quoted\" prompt", request["input"]?.jsonPrimitive?.content)
        assertEquals(1024, request["w"]?.jsonPrimitive?.int)
        val result = options.extractResult(Json.parseToJsonElement("""{"output":{"results":[{"url":"https://cdn.example/image.png"}]}}""").jsonObject)
        assertEquals("https://cdn.example/image.png", result.images.single().url)
    }

    @Test fun customPathRejectsTraversalAndTemplateRequiresPromptPlaceholder() {
        assertThrows(IllegalArgumentException::class.java) {
            imageApiPath(ImageGenerationMode.CUSTOM, "alias", false, ImageGenerationOptions(customPath = "../../other"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ImageGenerationOptions(mode = ImageGenerationMode.CUSTOM, customBody = """{"model":"{{model}}"}""").renderTemplate("m", "p", emptyList())
        }
    }

    @Test fun providerResponsesUseNativeResultShapes() {
        val imagen = parseGeneratedImages(Json.parseToJsonElement("""{"predictions":[{"bytesBase64Encoded":"cG5n","mimeType":"image/png"}]}""").jsonObject, ImageGenerationMode.IMAGEN)
        assertEquals("cG5n", imagen.images.single().data)
        val wan = parseGeneratedImages(Json.parseToJsonElement("""{"output":{"task_status":"SUCCEEDED","results":[{"url":"https://cdn.example/wan.png"}]}}""").jsonObject, ImageGenerationMode.WAN)
        assertEquals("https://cdn.example/wan.png", wan.images.single().url)
        val webui = parseGeneratedImages(Json.parseToJsonElement("""{"images":["cG5n"]}""").jsonObject, ImageGenerationMode.WEBUI)
        assertEquals("cG5n", webui.images.single().data)
    }

    @Test fun customPathKeepsTheUserConfiguredSubpath() {
        assertEquals("https://relay.example/v1/custom/images", imageEndpoint("https://relay.example/v1/", "custom/images", custom = true).toString())
    }
    @Test fun openRouterImagesUsesNestedReferenceObjectsAndSeedreamUsesPixelSize() {
        val o = ImageGenerationOptions()
        val body = buildImageGenerationRequest(ImageGenerationMode.OPENROUTER_IMAGES, "vendor/model", "edit", listOf(byteArrayOf(1, 2)), o)
        val ref = (body["input_references"] as kotlinx.serialization.json.JsonArray).single().jsonObject
        assertTrue(ref["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content.startsWith("data:image/"))
        val seed = buildImageGenerationRequest(ImageGenerationMode.SEEDREAM, "seedream-4", "landscape", emptyList(), o.copy(aspect = "16:9", resolution = "2K"))
        assertEquals("2560x1440", seed["size"]!!.jsonPrimitive.content)
    }

    @Test fun templateRejectsDeepNestingAndMissingReferenceBeforeSubmission() {
        assertThrows(IllegalArgumentException::class.java) {
            ImageGenerationOptions(customBody = """{"prompt":"{{prompt}}","nested":""" + "[".repeat(20) + "0" + "]".repeat(20) + "}").renderTemplate("m", "p", emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            ImageGenerationOptions(customBody = """{"prompt":"{{prompt}}","image":"{{image}}"}""").renderTemplate("m", "p", emptyList())
        }
    }
}
