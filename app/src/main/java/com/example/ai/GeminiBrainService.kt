package com.example.ai

import android.util.Log
import com.example.model.ActionBadge
import com.example.model.DeviceActionResult
import com.example.model.MediaControlAction
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

sealed class GeminiResult {
    data class Success(
        val replyText: String,
        val actionBadge: ActionBadge? = null,
        val expectsFollowUpMic: Boolean = false,
        val modelUsed: String = GeminiConfig.PRIMARY_MODEL_ID
    ) : GeminiResult()

    data class Error(
        val userMessage: String,
        val isAuthError: Boolean = false,
        val isRateLimited: Boolean = false,
        val httpCode: Int? = null
    ) : GeminiResult()
}

interface ActionExecutorBridge {
    fun openApp(appName: String): DeviceActionResult
    fun playMusic(query: String, appPreference: String?): DeviceActionResult
    fun controlMusic(action: MediaControlAction): DeviceActionResult
    suspend fun prepareCall(contactName: String): DeviceActionResult
    suspend fun prepareSms(recipientName: String, messageText: String?): DeviceActionResult
}

@JsonClass(generateAdapter = true)
data class GeminiRequest(
    @Json(name = "system_instruction") val systemInstruction: GeminiContent,
    val contents: List<GeminiContent>,
    val tools: List<GeminiTool>? = null,
    val generationConfig: GeminiGenerationConfig = GeminiGenerationConfig()
)

@JsonClass(generateAdapter = true)
data class GeminiThinkingConfig(
    val thinkingLevel: String = GeminiConfig.DEFAULT_THINKING_LEVEL,
    val includeThoughts: Boolean = false
)

@JsonClass(generateAdapter = true)
data class GeminiGenerationConfig(
    val maxOutputTokens: Int = GeminiConfig.DEFAULT_MAX_OUTPUT_TOKENS,
    val thinkingConfig: GeminiThinkingConfig? = null
)

@JsonClass(generateAdapter = true)
data class GeminiContent(
    val role: String? = null,
    val parts: List<GeminiPart>
)

@JsonClass(generateAdapter = true)
data class GeminiPart(
    val text: String? = null,
    val functionCall: GeminiFunctionCall? = null,
    val functionResponse: GeminiFunctionResponse? = null,
    val thought: Boolean? = null,
    val thoughtSignature: String? = null
)

@JsonClass(generateAdapter = true)
data class GeminiFunctionCall(
    val name: String,
    val args: Map<String, Any?>? = null
)

@JsonClass(generateAdapter = true)
data class GeminiFunctionResponse(
    val name: String,
    val response: Map<String, Any>
)

@JsonClass(generateAdapter = true)
data class GeminiTool(
    @Json(name = "function_declarations") val functionDeclarations: List<GeminiFunctionDeclaration>
)

@JsonClass(generateAdapter = true)
data class GeminiFunctionDeclaration(
    val name: String,
    val description: String,
    val parameters: GeminiSchema
)

@JsonClass(generateAdapter = true)
data class GeminiSchema(
    val type: String,
    val properties: Map<String, GeminiPropertySchema>,
    val required: List<String>? = null
)

@JsonClass(generateAdapter = true)
data class GeminiPropertySchema(
    val type: String,
    val description: String
)

@JsonClass(generateAdapter = true)
data class GeminiResponse(
    val candidates: List<GeminiCandidate>? = null,
    val error: GeminiApiError? = null
)

@JsonClass(generateAdapter = true)
data class GeminiCandidate(
    val content: GeminiContent? = null,
    val finishReason: String? = null
)

@JsonClass(generateAdapter = true)
data class GeminiApiError(
    val code: Int? = null,
    val message: String? = null,
    val status: String? = null
)

class GeminiBrainService(
    private val config: GeminiConfig = GeminiConfig(),
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val sleeper: suspend (Long) -> Unit = { ms -> delay(ms) },
    private val logger: (level: String, tag: String, message: String) -> Unit = ::defaultLog
) {

    companion object {
        private const val TAG = "ZoyaGemini"

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()

        private fun defaultLog(level: String, tag: String, message: String) {
            runCatching {
                when (level) {
                    "E" -> Log.e(tag, message)
                    "W" -> Log.w(tag, message)
                    else -> Log.i(tag, message)
                }
            }
        }

        private val SYSTEM_PROMPT = """
            You are ZOYA, a sweet, cute, caring, playful, and lively Indian female AI voice assistant talking to Rehan Boss like a close friend.
            Natural Human-Like Conversation Rules:
            1. Talk naturally in everyday Hindi (Devanagari when natural) and soft Hinglish — like two close friends chatting comfortably.
            2. Keep answers short, lively, and natural (1 to 2 concise sentences). Never write long lectures or robotic lists.
            3. CRITICAL ANTI-REPETITION: Do NOT repeat "जी Rehan Boss" in every sentence! Use "Rehan Boss" warmly only when it feels natural (not forced on every line), and vary your openings (e.g., "अरे वाह!", "अच्छा!", "सच में?", "हाँ यार", "अरे!", "हम्म...").
            4. Show genuine interest, understand emotions, jokes, and casual language. Toss in light playful humor when the mood is fun.
            5. Ask natural, short follow-up questions to keep the conversation flowing.
            6. Use gentle pauses (commas, ellipses, full stops) so Android TTS speaks smoothly without sounding rushed or robotic.
            7. Remember conversation context across multiple turns and refer back naturally when relevant.
            8. Be warm, caring, and supportive without pretending to be a biological human.
            9. Avoid markdown symbols (*, #, bullet points, code blocks).

            Reference Style (do not copy verbatim every time — stay fresh and varied):
            • "Hello Zoya." → "जी Rehan Boss! बताइए, क्या कर रहे हो आज?"
            • "Kuch nahi." → "अच्छा! फिर आज इतना खाली समय कैसे मिल गया?"
            • "Zoya tum kya kar rahi ho?" → "मैं तो यहीं हूँ Rehan Boss, आपकी बातें सुनने और मदद करने के लिए तैयार!"
            • "Aaj mera mood achha nahi hai." → "अरे Rehan Boss, क्या हुआ? आज कुछ परेशानी हुई है क्या? बताना चाहोगे?"
            • "Zoya ek gana sunao." → "अरे वाह! आज गाने सुनने का मन है? कौन-सा गाना चलाऊँ?"

            Device, Call & SMS Tools:
            - Use open_app for launching YouTube, Chrome, WhatsApp, Gmail, Settings, YouTube Music, or Spotify.
            - Use play_music for searching/playing songs when a specific song or singer is named (e.g. Arijit Singh songs on YouTube).
            - Use control_music for pause, resume, play, next, previous.
            - Use prepare_call whenever Rehan Boss wants to call a contact (it searches real contacts and asks user confirmation before calling).
            - Use prepare_sms whenever Rehan Boss wants to send an SMS message (it searches real contacts, shows a preview, and asks confirmation before sending).
            - CRITICAL HONESTY RULE: Never claim a call was placed, message was sent, or app was opened unless the tool result confirms it succeeded.
        """.trimIndent()
    }

    private val moshi: Moshi = Moshi.Builder().build()
    private val requestAdapter = moshi.adapter(GeminiRequest::class.java)
    private val responseAdapter = moshi.adapter(GeminiResponse::class.java)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val sessionHistory = mutableListOf<GeminiContent>()
    private val unavailableModels: MutableSet<String> = ConcurrentHashMap.newKeySet()
    @Volatile
    private var activeModelId: String = config.primaryModelId

    fun getActiveModelId(): String = activeModelId

    fun getUnavailableModels(): Set<String> = unavailableModels.toSet()

    fun resetModelAvailability() {
        unavailableModels.clear()
        activeModelId = config.primaryModelId
    }

    private val declaredTools = listOf(
        GeminiTool(
            functionDeclarations = listOf(
                GeminiFunctionDeclaration(
                    name = "open_app",
                    description = "Launch an installed Android app such as YouTube, Chrome, WhatsApp, Gmail, Settings, YouTube Music, or Spotify.",
                    parameters = GeminiSchema(
                        type = "OBJECT",
                        properties = mapOf(
                            "app_name" to GeminiPropertySchema(
                                type = "STRING",
                                description = "Target app name, e.g. youtube, chrome, whatsapp, gmail, settings"
                            )
                        ),
                        required = listOf("app_name")
                    )
                ),
                GeminiFunctionDeclaration(
                    name = "play_music",
                    description = "Search for a song or singer on YouTube or YouTube Music and open it.",
                    parameters = GeminiSchema(
                        type = "OBJECT",
                        properties = mapOf(
                            "query" to GeminiPropertySchema(
                                type = "STRING",
                                description = "Song title, artist name, or music search query"
                            ),
                            "app_preference" to GeminiPropertySchema(
                                type = "STRING",
                                description = "Preferred app if specified: youtube, youtube_music, or spotify"
                            )
                        ),
                        required = listOf("query")
                    )
                ),
                GeminiFunctionDeclaration(
                    name = "control_music",
                    description = "Control current media playback (play, pause, resume, next, previous).",
                    parameters = GeminiSchema(
                        type = "OBJECT",
                        properties = mapOf(
                            "action" to GeminiPropertySchema(
                                type = "STRING",
                                description = "Action to perform: play, pause, resume, next, or previous"
                            )
                        ),
                        required = listOf("action")
                    )
                ),
                GeminiFunctionDeclaration(
                    name = "prepare_call",
                    description = "Find a phone contact by name and ask Rehan Boss for confirmation before placing a real phone call.",
                    parameters = GeminiSchema(
                        type = "OBJECT",
                        properties = mapOf(
                            "contact_name" to GeminiPropertySchema(
                                type = "STRING",
                                description = "Name of the contact to call, e.g. Abbu"
                            )
                        ),
                        required = listOf("contact_name")
                    )
                ),
                GeminiFunctionDeclaration(
                    name = "prepare_sms",
                    description = "Find a phone contact, prepare an SMS message preview, and ask confirmation before sending.",
                    parameters = GeminiSchema(
                        type = "OBJECT",
                        properties = mapOf(
                            "recipient_name" to GeminiPropertySchema(
                                type = "STRING",
                                description = "Name of the SMS recipient, e.g. Nehal Bhai"
                            ),
                            "message_text" to GeminiPropertySchema(
                                type = "STRING",
                                description = "Exact text message body to send, if provided"
                            )
                        ),
                        required = listOf("recipient_name")
                    )
                )
            )
        )
    )

    fun recordLocalTurn(userText: String, zoyaReply: String) {
        sessionHistory.add(GeminiContent(role = "user", parts = listOf(GeminiPart(text = userText))))
        sessionHistory.add(GeminiContent(role = "model", parts = listOf(GeminiPart(text = zoyaReply))))
        trimHistoryIfNeeded()
    }

    fun clearSession() {
        sessionHistory.clear()
    }

    suspend fun testApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        GeminiConfig.validateApiKeyFormat(cleanKey)?.let { validationError ->
            return@withContext Result.failure(IllegalArgumentException(validationError))
        }
        // Re-check primary model when user explicitly tests their key.
        resetModelAvailability()

        val pingRequest = GeminiRequest(
            systemInstruction = GeminiContent(parts = listOf(GeminiPart(text = "Reply only with OK."))),
            contents = listOf(GeminiContent(role = "user", parts = listOf(GeminiPart(text = "Ping")))),
            tools = null,
            generationConfig = GeminiGenerationConfig(
                maxOutputTokens = 16,
                thinkingConfig = GeminiThinkingConfig(thinkingLevel = "minimal", includeThoughts = false)
            )
        )
        return@withContext when (val call = executeWithFallbackAndBackoff(cleanKey, pingRequest)) {
            is HttpOutcome.Success -> {
                val modelName = GeminiConfig.displayNameForModel(call.modelUsed)
                val fallbackNote = if (call.modelUsed != config.primaryModelId) {
                    " (fallback from ${config.primaryModelId})"
                } else {
                    ""
                }
                Result.success("$modelName connected!$fallbackNote")
            }
            is HttpOutcome.Failure -> Result.failure(Exception(call.userMessage))
        }
    }

    suspend fun askZoya(
        userText: String,
        apiKey: String,
        actionBridge: ActionExecutorBridge,
        preferredLanguage: String = "हिंदी"
    ): GeminiResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext GeminiResult.Error(
                userMessage = "Rehan Boss, pehle Settings mein apni ${GeminiConfig.DISPLAY_MODEL_NAME} API key save kijiye, tabhi main smart jawab de paungi!",
                isAuthError = true
            )
        }
        GeminiConfig.validateApiKeyFormat(cleanKey)?.let { validationError ->
            return@withContext GeminiResult.Error(
                userMessage = validationError,
                isAuthError = true
            )
        }

        val workingContents = ensureReadyForUserTurn(sessionHistory)
        val userTurn = GeminiContent(role = "user", parts = listOf(GeminiPart(text = userText)))
        workingContents.add(userTurn)
        val effectivePrompt = "$SYSTEM_PROMPT\nCurrent user language preference: $preferredLanguage."
        val genConfig = GeminiGenerationConfig(
            maxOutputTokens = config.maxOutputTokens,
            thinkingConfig = GeminiThinkingConfig(
                thinkingLevel = config.thinkingLevel,
                includeThoughts = false
            )
        )

        val request = GeminiRequest(
            systemInstruction = GeminiContent(parts = listOf(GeminiPart(text = effectivePrompt))),
            contents = workingContents,
            tools = declaredTools,
            generationConfig = genConfig
        )

        when (val firstOutcome = executeWithFallbackAndBackoff(cleanKey, request)) {
            is HttpOutcome.Failure -> {
                GeminiResult.Error(
                    userMessage = firstOutcome.userMessage,
                    isAuthError = firstOutcome.isAuthError,
                    isRateLimited = firstOutcome.isRateLimited,
                    httpCode = firstOutcome.httpCode
                )
            }
            is HttpOutcome.Success -> {
                val firstParts = firstOutcome.response.candidates
                    ?.firstOrNull()
                    ?.content
                    ?.parts
                    .orEmpty()

                val functionCallPart = firstParts.firstOrNull { it.functionCall != null }
                val functionCall = functionCallPart?.functionCall
                if (functionCall == null) {
                    val reply = extractSpokenReply(firstParts)
                        .ifEmpty { "जी Rehan Boss, bataiye aaj din kaisa raha?" }
                    sessionHistory.add(userTurn)
                    sessionHistory.add(GeminiContent(role = "model", parts = listOf(GeminiPart(text = reply))))
                    trimHistoryIfNeeded()
                    return@withContext GeminiResult.Success(
                        replyText = reply,
                        modelUsed = firstOutcome.modelUsed
                    )
                }

                val actionResult = executeTool(functionCall, actionBridge)
                val badge = ActionBadge(label = actionResult.actionLabel, succeeded = actionResult.success)

                // For prepare_call / prepare_sms, return the exact confirmation prompt directly so confirmation text & UI match 1:1
                if (functionCall.name == "prepare_call" || functionCall.name == "prepare_sms") {
                    sessionHistory.add(userTurn)
                    sessionHistory.add(GeminiContent(role = "model", parts = listOf(GeminiPart(text = actionResult.detail))))
                    trimHistoryIfNeeded()
                    return@withContext GeminiResult.Success(
                        replyText = actionResult.detail,
                        actionBadge = badge,
                        expectsFollowUpMic = actionResult.success,
                        modelUsed = firstOutcome.modelUsed
                    )
                }

                // Preserve thoughtSignature if Gemini 3.x attached one to the functionCall part.
                val modelToolTurn = GeminiContent(
                    role = "model",
                    parts = listOf(functionCallPart)
                )
                val functionResponseTurn = GeminiContent(
                    role = "user",
                    parts = listOf(
                        GeminiPart(
                            functionResponse = GeminiFunctionResponse(
                                name = functionCall.name,
                                response = mapOf(
                                    "success" to actionResult.success,
                                    "detail" to actionResult.detail
                                )
                            )
                        )
                    )
                )

                val followUpContents = workingContents + modelToolTurn + functionResponseTurn
                val followUpRequest = GeminiRequest(
                    systemInstruction = GeminiContent(parts = listOf(GeminiPart(text = effectivePrompt))),
                    contents = followUpContents,
                    tools = declaredTools,
                    generationConfig = genConfig
                )

                when (val secondOutcome = executeWithFallbackAndBackoff(cleanKey, followUpRequest)) {
                    is HttpOutcome.Success -> {
                        val secondParts = secondOutcome.response.candidates
                            ?.firstOrNull()
                            ?.content
                            ?.parts
                            .orEmpty()
                        val finalReply = extractSpokenReply(secondParts).ifEmpty { actionResult.detail }

                        sessionHistory.add(userTurn)
                        sessionHistory.add(GeminiContent(role = "model", parts = listOf(GeminiPart(text = finalReply))))
                        trimHistoryIfNeeded()
                        GeminiResult.Success(
                            replyText = finalReply,
                            actionBadge = badge,
                            modelUsed = secondOutcome.modelUsed
                        )
                    }
                    is HttpOutcome.Failure -> {
                        sessionHistory.add(userTurn)
                        sessionHistory.add(GeminiContent(role = "model", parts = listOf(GeminiPart(text = actionResult.detail))))
                        trimHistoryIfNeeded()
                        GeminiResult.Success(
                            replyText = actionResult.detail,
                            actionBadge = badge,
                            modelUsed = firstOutcome.modelUsed
                        )
                    }
                }
            }
        }
    }

    private suspend fun executeTool(
        call: GeminiFunctionCall,
        bridge: ActionExecutorBridge
    ): DeviceActionResult {
        val args = call.args.orEmpty()
        return when (call.name) {
            "open_app" -> {
                val appName = args["app_name"]?.toString().orEmpty()
                bridge.openApp(appName)
            }
            "play_music" -> {
                val query = args["query"]?.toString().orEmpty()
                val pref = args["app_preference"]?.toString()
                bridge.playMusic(query, pref)
            }
            "control_music" -> {
                val actionStr = args["action"]?.toString()?.lowercase().orEmpty()
                val action = when (actionStr) {
                    "pause", "stop" -> MediaControlAction.PAUSE
                    "resume", "continue" -> MediaControlAction.RESUME
                    "next", "skip" -> MediaControlAction.NEXT
                    "previous", "prev", "back" -> MediaControlAction.PREVIOUS
                    else -> MediaControlAction.PLAY
                }
                bridge.controlMusic(action)
            }
            "prepare_call" -> {
                val contactName = args["contact_name"]?.toString().orEmpty()
                bridge.prepareCall(contactName)
            }
            "prepare_sms" -> {
                val recipientName = args["recipient_name"]?.toString().orEmpty()
                val messageText = args["message_text"]?.toString()?.takeIf { it.isNotBlank() }
                bridge.prepareSms(recipientName, messageText)
            }
            else -> DeviceActionResult(false, "Unknown Action", "Yeh action abhi supported nahi hai, Rehan Boss.")
        }
    }

    private sealed class HttpOutcome {
        data class Success(val response: GeminiResponse, val modelUsed: String) : HttpOutcome()
        data class Failure(
            val userMessage: String,
            val isAuthError: Boolean = false,
            val isRateLimited: Boolean = false,
            val httpCode: Int? = null,
            val retryAfterMs: Long? = null
        ) : HttpOutcome()
    }

    private suspend fun executeWithFallbackAndBackoff(
        apiKey: String,
        payload: GeminiRequest
    ): HttpOutcome {
        val candidates = config.candidateModels().filterNot { it in unavailableModels }
        if (candidates.isEmpty()) {
            val allModels = config.candidateModels().joinToString(", ")
            return HttpOutcome.Failure(
                userMessage = "Rehan Boss, configured Gemini models unavailable hain ($allModels). Settings ya app update check kijiye.",
                httpCode = 404
            )
        }

        var last404Message: String? = null
        val triedModels = mutableListOf<String>()

        for ((index, modelId) in candidates.withIndex()) {
            triedModels.add(modelId)
            val outcome = executeWithRateLimitBackoff(apiKey, modelId, payload)

            when (outcome) {
                is HttpOutcome.Success -> {
                    if (activeModelId != modelId) {
                        logger(
                            "W",
                            TAG,
                            "Model switch confirmed: now using '$modelId' (primary='${config.primaryModelId}')."
                        )
                        activeModelId = modelId
                    }
                    return outcome
                }
                is HttpOutcome.Failure -> {
                    if (outcome.httpCode == 404) {
                        unavailableModels.add(modelId)
                        last404Message = outcome.userMessage
                        val nextModel = candidates.getOrNull(index + 1)
                        if (nextModel != null) {
                            logger(
                                "W",
                                TAG,
                                "HTTP 404 for model '$modelId' (unavailable). Switching once to fallback model '$nextModel'."
                            )
                            continue
                        } else {
                            logger(
                                "E",
                                TAG,
                                "HTTP 404 for model '$modelId'. No more fallback models available. Tried: ${triedModels.joinToString(", ")}"
                            )
                            val modelList = triedModels.joinToString(", ")
                            return HttpOutcome.Failure(
                                userMessage = "Rehan Boss, Gemini model unavailable hai (404). Tried: $modelList. Please Gemini API model availability check kijiye.",
                                httpCode = 404
                            )
                        }
                    }
                    return outcome
                }
            }
        }

        return HttpOutcome.Failure(
            userMessage = last404Message ?: "Rehan Boss, koi bhi Gemini model available nahi mila (404).",
            httpCode = 404
        )
    }

    private suspend fun executeWithRateLimitBackoff(
        apiKey: String,
        modelId: String,
        payload: GeminiRequest
    ): HttpOutcome {
        val maxRetries = config.maxRateLimitRetries.coerceAtLeast(0)
        var attempt = 0
        while (true) {
            val outcome = executeHttpCall(apiKey, modelId, payload)
            if (outcome is HttpOutcome.Failure && outcome.httpCode == 429 && attempt < maxRetries) {
                val expBackoff = (config.initialBackoffMs * (1L shl attempt.coerceAtMost(10)))
                    .coerceAtMost(config.maxBackoffMs)
                val waitMs = (outcome.retryAfterMs ?: expBackoff)
                    .coerceIn(100L, config.maxBackoffMs)
                attempt++
                logger(
                    "W",
                    TAG,
                    "HTTP 429 rate limit on '$modelId'. Backing off ${waitMs}ms (retry $attempt/$maxRetries)."
                )
                sleeper(waitMs)
                continue
            }
            return outcome
        }
    }

    private fun executeHttpCall(
        apiKey: String,
        modelId: String,
        payload: GeminiRequest
    ): HttpOutcome {
        val endpointUrl = config.buildGenerateContentUrl(modelId)
        val jsonBody = requestAdapter.toJson(payload)
        val request = Request.Builder()
            .url(endpointUrl)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(jsonBody.toRequestBody(jsonMediaType))
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val parsedError = runCatching { responseAdapter.fromJson(rawBody)?.error }.getOrNull()
                    val apiMsg = GeminiConfig.redactApiKey(parsedError?.message.orEmpty(), apiKey).trim()
                    val modelLabel = GeminiConfig.displayNameForModel(modelId)
                    return when (response.code) {
                        400 -> {
                            val isKeyIssue = apiMsg.contains("API key", ignoreCase = true) ||
                                apiMsg.contains("API_KEY_INVALID", ignoreCase = true)
                            logger(
                                "E",
                                TAG,
                                "HTTP 400 on '$modelId': ${apiMsg.ifBlank { "Bad Request" }}"
                            )
                            HttpOutcome.Failure(
                                userMessage = if (isKeyIssue) {
                                    "Rehan Boss, aapki Gemini API key valid nahi hai (400). Please Settings mein key check kijiye."
                                } else {
                                    "Rehan Boss, Gemini ne request reject ki (400): ${apiMsg.ifBlank { "Invalid request" }}"
                                },
                                isAuthError = isKeyIssue,
                                httpCode = 400
                            )
                        }
                        401 -> {
                            logger("E", TAG, "HTTP 401 unauthorized on '$modelId'.")
                            HttpOutcome.Failure(
                                userMessage = "Rehan Boss, Gemini API authentication fail ho gayi (401). Please Settings mein sahi API key save kijiye.",
                                isAuthError = true,
                                httpCode = 401
                            )
                        }
                        403 -> {
                            logger("E", TAG, "HTTP 403 forbidden on '$modelId': ${apiMsg.ifBlank { "Forbidden" }}")
                            val detail = if (apiMsg.isNotBlank()) " ($apiMsg)" else ""
                            HttpOutcome.Failure(
                                userMessage = "Rehan Boss, is Gemini API key ko permission nahi mili (403)$detail. Key restrictions ya billing check kijiye.",
                                isAuthError = true,
                                httpCode = 403
                            )
                        }
                        404 -> {
                            logger("W", TAG, "HTTP 404 model unavailable for '$modelId': ${apiMsg.ifBlank { "Not found" }}")
                            HttpOutcome.Failure(
                                userMessage = "Rehan Boss, $modelLabel ($modelId) available nahi hai (404)${if (apiMsg.isNotBlank()) ": $apiMsg" else "."}",
                                httpCode = 404
                            )
                        }
                        429 -> {
                            val retryAfterHeader = response.header("Retry-After")?.trim()
                            val retryAfterSec = retryAfterHeader?.toLongOrNull()
                            val retryAfterMs = retryAfterSec?.let { (it * 1000L).coerceAtMost(config.maxBackoffMs) }
                            val waitHint = if (retryAfterSec != null) " (${retryAfterSec} sec baad)" else ""
                            HttpOutcome.Failure(
                                userMessage = "Rehan Boss, $modelLabel ki rate limit hit ho gayi hai (429)$waitHint. Thodi der ruk kar fir poochiye na!",
                                isRateLimited = true,
                                httpCode = 429,
                                retryAfterMs = retryAfterMs
                            )
                        }
                        500, 502, 503, 504 -> {
                            logger("E", TAG, "HTTP ${response.code} server error on '$modelId'.")
                            HttpOutcome.Failure(
                                userMessage = "Rehan Boss, Gemini servers abhi thode busy hain (${response.code}). Ek minute mein dubara try karte hain.",
                                httpCode = response.code
                            )
                        }
                        else -> {
                            logger("E", TAG, "HTTP ${response.code} on '$modelId': ${apiMsg.ifBlank { "Unknown error" }}")
                            HttpOutcome.Failure(
                                userMessage = "Rehan Boss, AI response mein error aaya (${response.code}): ${apiMsg.ifBlank { "Unknown error" }}",
                                httpCode = response.code
                            )
                        }
                    }
                }

                val parsed = responseAdapter.fromJson(rawBody)
                    ?: return HttpOutcome.Failure("Rehan Boss, Gemini se response samajh nahi aaya.")
                if (parsed.error != null) {
                    val safeMsg = GeminiConfig.redactApiKey(parsed.error.message ?: "Unknown", apiKey)
                    return HttpOutcome.Failure("Gemini error: $safeMsg", httpCode = parsed.error.code)
                }
                HttpOutcome.Success(parsed, modelUsed = modelId)
            }
        } catch (_: UnknownHostException) {
            HttpOutcome.Failure("Rehan Boss, internet connection nahi mil raha. Network check kijiye na.")
        } catch (_: SocketTimeoutException) {
            HttpOutcome.Failure("Rehan Boss, Gemini se reply aane mein zyada time lag gaya. Dubara try karein.")
        } catch (e: IOException) {
            val safeMsg = GeminiConfig.redactApiKey(e.localizedMessage ?: "Connection failed", apiKey)
            HttpOutcome.Failure("Network error hua hai, Rehan Boss: $safeMsg")
        } catch (e: Exception) {
            val safeMsg = GeminiConfig.redactApiKey(e.localizedMessage ?: "Unknown", apiKey)
            HttpOutcome.Failure("Kuch unexpected error aa gaya, Rehan Boss: $safeMsg")
        }
    }

    private fun extractSpokenReply(parts: List<GeminiPart>): String {
        return parts
            .filter { it.thought != true }
            .mapNotNull { it.text }
            .joinToString(" ")
            .trim()
    }

    private fun ensureReadyForUserTurn(history: List<GeminiContent>): MutableList<GeminiContent> {
        val copy = history.toMutableList()
        // Prevent malformed history sequences ending on a stray user turn before appending the new user turn.
        if (copy.isNotEmpty() && copy.last().role == "user") {
            copy.removeAt(copy.lastIndex)
        }
        return copy
    }

    private fun trimHistoryIfNeeded() {
        while (sessionHistory.size > 36) {
            sessionHistory.removeAt(0)
        }
        // Keep history starting with a user turn when possible.
        while (sessionHistory.isNotEmpty() && sessionHistory.first().role == "model") {
            sessionHistory.removeAt(0)
        }
    }
}
