package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.image.*
import com.afyzfur.afyzhub.domain.model.AiProvider
import kotlinx.serialization.json.*
import com.afyzfur.afyzhub.data.remote.provider.ChatTurn
import com.afyzfur.afyzhub.data.settings.AppSettings
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class ImageGenerationServiceTest {
    @Test fun channelErrorDoesNotAutomaticallyRepeatPaidRequest() = runBlocking {
        val calls = AtomicInteger()
        val service = ImageGenerationService(OkHttpClient.Builder().addInterceptor { chain ->
            calls.incrementAndGet()
            assertEquals("/v1/images/generations", chain.request().url.encodedPath)
            assertEquals("POST", chain.request().method)
            assertTrue(chain.request().body?.isOneShot() == true)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(503).message("Unavailable")
                .body("""{"error":{"code":"model_not_found","message":"No available channel for model"}}""".toResponseBody()).build()
        }.build())
        try {
            service.generate(listOf(ChatTurn("user", "cat")), AppSettings(model = "gpt-image-1", apiKey = "test", baseUrl = "https://example.test/v1/"))
            fail("503 must be reported")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().contains("渠道"))
        }
        assertEquals(1, calls.get())
    }
    @Test fun transportFailureIsNotRetriedByApplication() = runBlocking {
        val calls = AtomicInteger()
        val service = ImageGenerationService(OkHttpClient.Builder().addInterceptor {
            calls.incrementAndGet()
            throw IOException("disconnected")
        }.build())
        try {
            service.generate(listOf(ChatTurn("user", "cat")), AppSettings(model = "gpt-image-1", apiKey = "test"))
            fail("failure must propagate")
        } catch (_: IOException) { }
        assertEquals(1, calls.get())
    }
    @Test fun additionalModesUseTheirEndpointsAndAuthenticationWithoutRetry() = runBlocking {
        val paths = mapOf(
            ImageGenerationMode.COMPAT to "/v1/images/generations",
            ImageGenerationMode.SILICONFLOW to "/v1/images/generations",
            ImageGenerationMode.TOGETHER to "/v1/images/generations",
            ImageGenerationMode.SEEDREAM to "/api/v3/images/generations",
            ImageGenerationMode.OPENROUTER to "/api/v1/chat/completions",
            ImageGenerationMode.OPENROUTER_IMAGES to "/api/v1/images",
            ImageGenerationMode.IMAGEN to "/v1beta/models/test-image:predict",
            ImageGenerationMode.WEBUI to "/sdapi/v1/txt2img",
            ImageGenerationMode.CUSTOM to "/custom/generate")
        for ((mode, path) in paths) {
            val requests = java.util.concurrent.CopyOnWriteArrayList<okhttp3.Request>()
            val bodies = java.util.concurrent.CopyOnWriteArrayList<String>()
            val service = ImageGenerationService(OkHttpClient.Builder().addInterceptor { chain ->
                requests += chain.request()
                val buffer = okio.Buffer(); chain.request().body!!.writeTo(buffer); bodies += buffer.readUtf8()
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(503).message("Unavailable")
                    .header("Retry-After", "0").body("{}".toResponseBody()).build()
            }.build())
            val key = if (mode == ImageGenerationMode.WEBUI) "" else "test-key"
            try {
                service.generate(listOf(ChatTurn("user", "cat")), AppSettings(
                    model = "test-image", apiKey = key, baseUrl = "https://example.test/",
                    imageGeneration = ImageGenerationOptions(mode = mode, customPath = "custom/generate")))
                fail("503 must propagate")
            } catch (_: IOException) { }
            val request = requests.single()
            assertEquals(path, request.url.encodedPath)
            assertTrue(request.body!!.isOneShot())
            if (mode == ImageGenerationMode.WEBUI) assertNull(request.header("Authorization"))
            else if (mode == ImageGenerationMode.IMAGEN) assertEquals(key, request.header("x-goog-api-key"))
            else assertEquals("Bearer $key", request.header("Authorization"))
            val body = Json.parseToJsonElement(bodies.single()).jsonObject
            if (mode == ImageGenerationMode.SILICONFLOW) assertEquals("cat", body["prompt"]!!.jsonPrimitive.content)
            if (mode == ImageGenerationMode.SEEDREAM) assertEquals("2048x2048", body["size"]!!.jsonPrimitive.content)
        }
    }

    @Test fun wanPollsSameTaskAndReportsFailureWithoutASecondPaidPost() = runBlocking {
        val methods = java.util.concurrent.CopyOnWriteArrayList<String>()
        val service = ImageGenerationService(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request(); methods += request.method
            val response = if (request.method == "POST") {
                assertEquals("enable", request.header("X-DashScope-Async"))
                assertEquals("/api/v1/services/aigc/text2image/image-synthesis", request.url.encodedPath)
                """{"output":{"task_id":"task-123","task_status":"PENDING"}}"""
            } else {
                assertEquals("/api/v1/tasks/task-123", request.url.encodedPath)
                """{"output":{"task_id":"task-123","task_status":"FAILED","message":"moderation"}}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(response.toResponseBody()).build()
        }.build())
        try {
            service.generate(listOf(ChatTurn("user", "cat")), AppSettings(model = "wanx2.1-t2i-turbo", apiKey = "test",
                baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1/", imageGeneration = ImageGenerationOptions(mode = ImageGenerationMode.WAN)))
            fail("failed task must be reported")
        } catch (e: IllegalStateException) { assertTrue(e.message.orEmpty().contains("task-123")) }
        assertEquals(listOf("POST", "GET"), methods.toList())
    }

    @Test fun customInvalidTemplateFailsBeforeAnyNetworkCall() = runBlocking {
        val calls = AtomicInteger()
        val service = ImageGenerationService(OkHttpClient.Builder().addInterceptor { calls.incrementAndGet(); throw IOException("should not call") }.build())
        try {
            service.generate(listOf(ChatTurn("user", "cat")), AppSettings(apiKey = "test", imageGeneration =
                ImageGenerationOptions(mode = ImageGenerationMode.CUSTOM, customBody = "{}")))
            fail("missing prompt must fail locally")
        } catch (_: IllegalArgumentException) { }
        assertEquals(0, calls.get())
    }
}