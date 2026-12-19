package com.example

import com.example.ai.ActionExecutorBridge
import com.example.ai.GeminiBrainService
import com.example.ai.GeminiConfig
import com.example.ai.GeminiResult
import com.example.model.DeviceActionResult
import com.example.model.MediaControlAction
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiBrainServiceTest {

    private val testApiKey = "AIzaSyTestFakeKeyForUnitTest_123456"

    private val noOpBridge = object : ActionExecutorBridge {
        override fun openApp(appName: String) = DeviceActionResult(false, "Open App", "stub")
        override fun playMusic(query: String, appPreference: String?) = DeviceActionResult(false, "Music", "stub")
        override fun controlMusic(action: MediaControlAction) = DeviceActionResult(false, "Media", "stub")
        override suspend fun prepareCall(contactName: String) = DeviceActionResult(false, "Call", "stub")
        override suspend fun prepareSms(recipientName: String, messageText: String?) = DeviceActionResult(false, "SMS", "stub")
    }

    private data class RecordedRequest(
        val url: String,
        val apiKeyHeader: String?,
        val body: String
    )

    private fun buildClient(
        recorded: MutableList<RecordedRequest>,
        handler: (index: Int, request: okhttp3.Request) -> Response
    ): OkHttpClient {
        var counter = 0
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val bodyBuf = Buffer()
            req.body?.writeTo(bodyBuf)
            recorded.add(
                RecordedRequest(
                    url = req.url.toString(),
                    apiKeyHeader = req.header("x-goog-api-key"),
                    body = bodyBuf.readUtf8()
                )
            )
            val idx = counter++
            handler(idx, req)
        }
        return OkHttpClient.Builder().addInterceptor(interceptor).build()
    }

    private fun jsonResponse(req: okhttp3.Request, code: Int, body: String, retryAfter: String? = null): Response {
        val builder = Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(body.toResponseBody("application/json; charset=utf-8".toMediaType()))
        if (retryAfter != null) {
            builder.header("Retry-After", retryAfter)
        }
        return builder.build()
    }

    private fun okReplyJson(text: String, includeThought: Boolean = false): String {
        val thoughtPart = if (includeThought) {
            """{"text":"internal reasoning should not be spoken","thought":true},"""
        } else {
            ""
        }
        return """{"candidates":[{"content":{"role":"model","parts":[$thoughtPart{"text":"$text"}]}}]}"""
    }

    @Test
    fun primaryRequestUsesGemini35FlashLiteHeaderAndOmitsTemperature() = runTest {
        val recorded = mutableListOf<RecordedRequest>()
        val client = buildClient(recorded) { _, req ->
            jsonResponse(req, 200, okReplyJson("जी Rehan Boss! आज क्या प्लान है?"))
        }
        val service = GeminiBrainService(
            config = GeminiConfig(),
            httpClient = client,
            sleeper = {},
            logger = { _, _, _ -> }
        )

        val result = service.askZoya("Hello Zoya", testApiKey, noOpBridge)

        assertTrue(result is GeminiResult.Success)
        val success = result as GeminiResult.Success
        assertEquals("gemini-3.5-flash-lite", success.modelUsed)
        assertEquals("जी Rehan Boss! आज क्या प्लान है?", success.replyText)
        assertEquals(1, recorded.size)
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent",
            recorded[0].url
        )
        assertFalse(recorded[0].url.contains("key="))
        assertEquals(testApiKey, recorded[0].apiKeyHeader)
        assertFalse("Must not send unsupported temperature parameter", recorded[0].body.contains("\"temperature\""))
        assertTrue(recorded[0].body.contains("\"thinkingConfig\""))
        assertTrue(recorded[0].body.contains("\"thinkingLevel\""))
    }

    @Test
    fun thoughtPartsAreExcludedFromSpokenReply() = runTest {
        val recorded = mutableListOf<RecordedRequest>()
        val client = buildClient(recorded) { _, req ->
            jsonResponse(req, 200, okReplyJson("अच्छा! फिर आज इतना खाली समय कैसे मिल गया?", includeThought = true))
        }
        val service = GeminiBrainService(httpClient = client, sleeper = {}, logger = { _, _, _ -> })

        val result = service.askZoya("Kuch nahi.", testApiKey, noOpBridge)
        assertTrue(result is GeminiResult.Success)
        assertEquals("अच्छा! फिर आज इतना खाली समय कैसे मिल गया?", (result as GeminiResult.Success).replyText)
    }

    @Test
    fun http404LogsAndFallsBackOnceWithoutRetryingUnavailableModel() = runTest {
        val recorded = mutableListOf<RecordedRequest>()
        val logs = mutableListOf<String>()
        val client = buildClient(recorded) { _, req ->
            if (req.url.toString().contains("gemini-3.5-flash-lite")) {
                jsonResponse(req, 404, """{"error":{"code":404,"message":"Model not found"}}""")
            } else {
                jsonResponse(req, 200, okReplyJson("अरे वाह! कौन-सा गाना सुनना चाहोगे?"))
            }
        }
        val service = GeminiBrainService(
            config = GeminiConfig(),
            httpClient = client,
            sleeper = {},
            logger = { level, tag, msg -> logs.add("[$level][$tag] $msg") }
        )

        val first = service.askZoya("Ek gana sunao", testApiKey, noOpBridge)
        assertTrue(first is GeminiResult.Success)
        assertEquals("gemini-3.1-flash-lite", (first as GeminiResult.Success).modelUsed)
        assertEquals(2, recorded.size)
        assertTrue(logs.any { it.contains("gemini-3.5-flash-lite") && it.contains("gemini-3.1-flash-lite") })

        // Second call should skip the already-unavailable primary model instead of retrying 404.
        val second = service.askZoya("Arijit Singh chalao", testApiKey, noOpBridge)
        assertTrue(second is GeminiResult.Success)
        assertEquals(3, recorded.size)
        assertTrue(recorded[2].url.contains("gemini-3.1-flash-lite"))
        assertTrue("gemini-3.5-flash-lite" in service.getUnavailableModels())
    }

    @Test
    fun allModelsReturning404StopsCleanlyWithoutLooping() = runTest {
        val recorded = mutableListOf<RecordedRequest>()
        val client = buildClient(recorded) { _, req ->
            jsonResponse(req, 404, """{"error":{"code":404,"message":"Unavailable"}}""")
        }
        val config = GeminiConfig(
            primaryModelId = "gemini-3.5-flash-lite",
            fallbackModelIds = listOf("gemini-3.1-flash-lite", "gemini-3.5-flash")
        )
        val service = GeminiBrainService(config = config, httpClient = client, sleeper = {}, logger = { _, _, _ -> })

        val result = service.askZoya("Hello", testApiKey, noOpBridge)

        assertTrue(result is GeminiResult.Error)
        val err = result as GeminiResult.Error
        assertEquals(404, err.httpCode)
        assertEquals("Each configured model must be tried exactly once on 404", 3, recorded.size)
        assertTrue(err.userMessage.contains("404"))
        assertTrue(err.userMessage.contains("gemini-3.5-flash-lite"))
    }

    @Test
    fun http429AppliesExponentialBackoffAndSucceedsOnRetry() = runTest {
        val recorded = mutableListOf<RecordedRequest>()
        val delays = mutableListOf<Long>()
        val client = buildClient(recorded) { idx, req ->
            when (idx) {
                0, 1 -> jsonResponse(req, 429, """{"error":{"code":429,"message":"Resource exhausted"}}""")
                else -> jsonResponse(req, 200, okReplyJson("अब ठीक है Rehan Boss!"))
            }
        }
        val config = GeminiConfig(
            maxRateLimitRetries = 3,
            initialBackoffMs = 500L,
            maxBackoffMs = 4000L
        )
        val service = GeminiBrainService(
            config = config,
            httpClient = client,
            sleeper = { delays.add(it) },
            logger = { _, _, _ -> }
        )

        val result = service.askZoya("Hello", testApiKey, noOpBridge)

        assertTrue(result is GeminiResult.Success)
        assertEquals(3, recorded.size)
        assertEquals(listOf(500L, 1000L), delays)
    }

    @Test
    fun http429ExhaustedReturnsRateLimitedErrorAndRespectsRetryAfter() = runTest {
        val recorded = mutableListOf<RecordedRequest>()
        val delays = mutableListOf<Long>()
        val client = buildClient(recorded) { _, req ->
            jsonResponse(req, 429, """{"error":{"code":429,"message":"Quota exceeded"}}""", retryAfter = "2")
        }
        val config = GeminiConfig(maxRateLimitRetries = 2, initialBackoffMs = 500L, maxBackoffMs = 5000L)
        val service = GeminiBrainService(
            config = config,
            httpClient = client,
            sleeper = { delays.add(it) },
            logger = { _, _, _ -> }
        )

        val result = service.askZoya("Hello", testApiKey, noOpBridge)

        assertTrue(result is GeminiResult.Error)
        val err = result as GeminiResult.Error
        assertTrue(err.isRateLimited)
        assertEquals(429, err.httpCode)
        assertEquals(3, recorded.size)
        assertEquals(listOf(2000L, 2000L), delays)
    }

    @Test
    fun http400_401_403_500AreHandledDistinctlyAndApiKeyIsRedacted() = runTest {
        val cases = listOf(400, 401, 403, 500)
        for (code in cases) {
            val recorded = mutableListOf<RecordedRequest>()
            val logs = mutableListOf<String>()
            val client = buildClient(recorded) { _, req ->
                jsonResponse(
                    req,
                    code,
                    """{"error":{"code":$code,"message":"Failure referencing key=$testApiKey"}}"""
                )
            }
            val service = GeminiBrainService(
                httpClient = client,
                sleeper = {},
                logger = { level, tag, msg -> logs.add("[$level][$tag] $msg") }
            )

            val result = service.askZoya("Hi", testApiKey, noOpBridge)
            assertTrue("Expected Error for HTTP $code", result is GeminiResult.Error)
            val err = result as GeminiResult.Error
            assertEquals(code, err.httpCode)
            assertTrue("Error message must include code $code", err.userMessage.contains("$code"))
            assertFalse("Raw API key leaked in error for $code", err.userMessage.contains(testApiKey))
            assertTrue("Raw API key leaked in logs for $code", logs.none { it.contains(testApiKey) })
            assertEquals("No retries expected for HTTP $code", 1, recorded.size)
            if (code == 401 || code == 403) {
                assertTrue(err.isAuthError)
            }
        }
    }

    @Test
    fun apiKeyValidationRejectsBlankSpacesAndShortValues() {
        assertTrue(GeminiConfig.validateApiKeyFormat("") != null)
        assertTrue(GeminiConfig.validateApiKeyFormat("AIza bad key with spaces") != null)
        assertTrue(GeminiConfig.validateApiKeyFormat("short") != null)
        assertEquals(null, GeminiConfig.validateApiKeyFormat(testApiKey))
    }
}
