package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.image.ImageGenerationService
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
}