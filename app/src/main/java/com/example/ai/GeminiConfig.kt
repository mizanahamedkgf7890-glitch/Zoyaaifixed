package com.example.ai

/**
 * Centralized Gemini Developer API configuration.
 *
 * This project uses the Gemini Developer API REST endpoint (NOT Vertex AI)
 * with the user's API key stored encrypted in Android Keystore via SecureKeyManager.
 * All model identifiers, endpoint URLs, retry/backoff settings, and key redaction
 * rules live in this single source of truth.
 */
data class GeminiConfig(
    val baseUrl: String = DEVELOPER_API_BASE_URL,
    val primaryModelId: String = PRIMARY_MODEL_ID,
    val fallbackModelIds: List<String> = DEFAULT_FALLBACK_MODEL_IDS,
    val thinkingLevel: String = DEFAULT_THINKING_LEVEL,
    val maxOutputTokens: Int = DEFAULT_MAX_OUTPUT_TOKENS,
    val maxRateLimitRetries: Int = DEFAULT_MAX_RATE_LIMIT_RETRIES,
    val initialBackoffMs: Long = DEFAULT_INITIAL_BACKOFF_MS,
    val maxBackoffMs: Long = DEFAULT_MAX_BACKOFF_MS,
    val enableFallback: Boolean = true
) {
    /**
     * Ordered, deduplicated list of models to try for generateContent requests.
     * Primary model is always first; fallback models are only used when enabled
     * and after logging the switch explicitly.
     */
    fun candidateModels(): List<String> {
        val raw = if (enableFallback) {
            listOf(primaryModelId) + fallbackModelIds
        } else {
            listOf(primaryModelId)
        }
        return raw.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    fun buildGenerateContentUrl(modelId: String): String {
        val cleanBase = baseUrl.trimEnd('/')
        val cleanModel = modelId.trim().removePrefix("models/")
        return "$cleanBase/models/$cleanModel:generateContent"
    }

    companion object {
        const val DEVELOPER_API_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        const val PRIMARY_MODEL_ID = "gemini-3.5-flash-lite"
        const val DISPLAY_MODEL_NAME = "Gemini 3.5 Flash-Lite"

        val DEFAULT_FALLBACK_MODEL_IDS = listOf(
            "gemini-3.1-flash-lite",
            "gemini-3.5-flash"
        )

        const val DEFAULT_THINKING_LEVEL = "low"
        const val DEFAULT_MAX_OUTPUT_TOKENS = 320
        const val DEFAULT_MAX_RATE_LIMIT_RETRIES = 3
        const val DEFAULT_INITIAL_BACKOFF_MS = 800L
        const val DEFAULT_MAX_BACKOFF_MS = 6000L

        private val API_KEY_PATTERN = Regex("AIza[0-9A-Za-z_\\-]{10,}")
        private val KEY_QUERY_PARAM_PATTERN = Regex("([?&]key=)[^&\\s]+", RegexOption.IGNORE_CASE)

        fun displayNameForModel(modelId: String): String = when (modelId.trim()) {
            "gemini-3.5-flash-lite" -> "Gemini 3.5 Flash-Lite"
            "gemini-3.1-flash-lite" -> "Gemini 3.1 Flash-Lite"
            "gemini-3.5-flash" -> "Gemini 3.5 Flash"
            else -> modelId.trim()
        }

        /**
         * Safely validates a user-entered API key format without logging or echoing it.
         * Returns null when valid, or a user-facing Hinglish error message when invalid.
         */
        fun validateApiKeyFormat(rawKey: String): String? {
            val clean = rawKey.trim()
            if (clean.isEmpty()) {
                return "API key khaali hai, Rehan Boss."
            }
            if (clean.any { it.isWhitespace() }) {
                return "API key mein spaces nahi hone chahiye, Rehan Boss. Please Settings mein key check kijiye."
            }
            if (clean.length < 16) {
                return "Yeh API key bahut chhoti lag rahi hai, Rehan Boss. Poori Gemini API key paste kijiye."
            }
            return null
        }

        /**
         * Strips the raw API key and any Gemini-style key literals/query params from
         * logs and user-facing error messages.
         */
        fun redactApiKey(text: String, apiKey: String): String {
            if (text.isEmpty()) return text
            var sanitized = text
            val cleanKey = apiKey.trim()
            if (cleanKey.isNotEmpty()) {
                sanitized = sanitized.replace(cleanKey, "[REDACTED_KEY]")
            }
            sanitized = API_KEY_PATTERN.replace(sanitized, "[REDACTED_KEY]")
            sanitized = KEY_QUERY_PARAM_PATTERN.replace(sanitized, "$1[REDACTED_KEY]")
            return sanitized
        }
    }
}
