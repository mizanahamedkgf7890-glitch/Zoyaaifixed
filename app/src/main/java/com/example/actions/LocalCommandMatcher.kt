package com.example.actions

import com.example.model.ContactCandidate
import com.example.model.MediaControlAction

sealed class LocalIntentMatch {
    data object WakeGreeting : LocalIntentMatch()
    data class OpenApp(val appName: String) : LocalIntentMatch()
    data class PlayMusic(val query: String, val appPreference: String? = null) : LocalIntentMatch()
    data class ControlMusic(val action: MediaControlAction) : LocalIntentMatch()
    data class CallContact(val contactQuery: String) : LocalIntentMatch()
    data class SendSms(val recipientQuery: String, val messageText: String?) : LocalIntentMatch()
    data class QuickReply(
        val replyText: String,
        val expectsFollowUpMic: Boolean = false,
        val isCaringMood: Boolean = false
    ) : LocalIntentMatch()
}

object LocalCommandMatcher {

    private val WAKE_PREFIXES = listOf(
        "hello zoya", "helo zoya", "halo zoya",
        "hey zoya", "hay zoya",
        "zoya zoya",
        "hello joya", "hey joya", "joya joya",
        "हेलो ज़ोया", "हेलो जोया", "हे ज़ोया", "हे जोया", "ज़ोया ज़ोया", "जोया जोया"
    )

    fun isWakePhrasePresent(rawTranscript: String): Boolean {
        val norm = normalize(rawTranscript)
        return WAKE_PREFIXES.any { norm.contains(it) }
    }

    fun stripWakePhrase(rawTranscript: String): String {
        var working = rawTranscript.trim()
        for (prefix in WAKE_PREFIXES) {
            val regex = Regex("\\b${Regex.escape(prefix)}\\b[,!.?\\s]*", RegexOption.IGNORE_CASE)
            working = working.replace(regex, " ").trim()
        }
        working = working.replace(Regex("^(zoya|joya|ज़ोया|जोया)[,!.?\\s]+", RegexOption.IGNORE_CASE), "").trim()
        return working
    }

    fun matchConfirmation(rawInput: String): Boolean? {
        val norm = normalize(rawInput)
        val yesTokens = listOf(
            "haan", "han", "ha", "haa", "yes", "yeah", "yep", "ji", "ji haan",
            "ok", "okay", "sure", "confirm", "kar do", "kardo", "bhej do", "bhejdo",
            "call kar do", "send kar do", "lagao", "laga do", "bilkul", "theek hai", "thik hai",
            "हाँ", "हां", "जी", "जी हाँ", "कर दो", "भेज दो", "ठीक है"
        )
        val noTokens = listOf(
            "nahi", "nahin", "na", "no", "nope", "cancel", "mat karo", "mat bhejo",
            "ruko", "rehne do", "chod do", "band karo", "stop", "don't", "dont",
            "नहीं", "ना", "मत करो", "रुक", "कैंसल"
        )
        if (noTokens.any { norm == it || norm.startsWith("$it ") || norm.endsWith(" $it") }) {
            return false
        }
        if (yesTokens.any { norm == it || norm.startsWith("$it ") || norm.endsWith(" $it") }) {
            return true
        }
        return null
    }

    fun matchContactChoiceIndex(rawInput: String, candidates: List<ContactCandidate>): Int? {
        val norm = normalize(rawInput)
        val ordinalMap = listOf(
            listOf("1", "one", "first", "pehla", "pehle", "number 1", "पहला") to 0,
            listOf("2", "two", "second", "doosra", "dusra", "number 2", "दूसरा") to 1,
            listOf("3", "three", "third", "teesra", "tisra", "number 3", "तीसरा") to 2,
            listOf("4", "four", "fourth", "chautha", "number 4") to 3,
            listOf("5", "five", "fifth", "panchwa", "number 5") to 4
        )
        for ((keys, idx) in ordinalMap) {
            if (idx < candidates.size && keys.any { norm == it || norm.contains(it) }) {
                return idx
            }
        }
        candidates.forEachIndexed { idx, candidate ->
            val candidateLower = normalize(candidate.name)
            if (candidateLower.isNotBlank() && (norm.contains(candidateLower) || candidateLower.contains(norm) && norm.length >= 3)) {
                return idx
            }
        }
        return null
    }

    fun matchDirectCommand(rawInput: String): LocalIntentMatch? {
        val trimmed = rawInput.trim()
        val norm = normalize(trimmed)

        // Exact wake greeting like "Hello Zoya", "Hey Zoya", "Zoya Zoya"
        if (WAKE_PREFIXES.any { norm == it || norm == "$it ji" }) {
            return LocalIntentMatch.WakeGreeting
        }

        val commandBody = stripWakePhrase(trimmed)
        if (commandBody.isBlank()) {
            return if (isWakePhrasePresent(trimmed)) LocalIntentMatch.WakeGreeting else null
        }
        val cmdNorm = normalize(commandBody)

        // 0. Caring sweet conversational replies (instant, zero-latency)
        matchCaringQuickReply(cmdNorm)?.let { return it }

        // 1. SMS Messaging commands
        // e.g. "Nehal Bhai ko message kar do: Hello" / "Send message to Nehal Bhai: Hello" / "Nehal Bhai ko SMS bhejo Hello"
        matchSmsCommand(commandBody)?.let { return it }

        // 2. Phone Calling commands
        // e.g. "Abbu ko call kar do" / "Call Abbu" / "Abbu ko phone lagao"
        matchCallCommand(commandBody)?.let { return it }

        // 3. App launching in Hinglish / English
        val openTriggers = listOf("kholo", "khol do", "open", "launch", "start", "chalao app")
        if (openTriggers.any { cmdNorm.contains(it) }) {
            when {
                cmdNorm.contains("youtube music") || cmdNorm.contains("yt music") ->
                    return LocalIntentMatch.OpenApp("youtube music")
                cmdNorm.contains("youtube") && !cmdNorm.contains("gana") && !cmdNorm.contains("gaana") && !cmdNorm.contains("song") && !cmdNorm.contains("search") ->
                    return LocalIntentMatch.OpenApp("youtube")
                cmdNorm.contains("chrome") ->
                    return LocalIntentMatch.OpenApp("chrome")
                cmdNorm.contains("whatsapp") || cmdNorm.contains("whats app") ->
                    return LocalIntentMatch.OpenApp("whatsapp")
                cmdNorm.contains("gmail") || cmdNorm.contains("email") ->
                    return LocalIntentMatch.OpenApp("gmail")
                cmdNorm.contains("setting") || cmdNorm.contains("सेटिंग") ->
                    return LocalIntentMatch.OpenApp("settings")
                cmdNorm.contains("spotify") ->
                    return LocalIntentMatch.OpenApp("spotify")
            }
        }

        // 4. Media playback controls
        val mentionsMusic = cmdNorm.contains("music") || cmdNorm.contains("gana") ||
            cmdNorm.contains("gaana") || cmdNorm.contains("song") || cmdNorm.contains("audio")

        if (cmdNorm.contains("pause") || (mentionsMusic && (cmdNorm.contains("roko") || cmdNorm.contains("band")))) {
            return LocalIntentMatch.ControlMusic(MediaControlAction.PAUSE)
        }
        if (cmdNorm.contains("resume") || cmdNorm == "play music" || cmdNorm == "gaana resume karo" || cmdNorm == "music resume karo") {
            return LocalIntentMatch.ControlMusic(MediaControlAction.RESUME)
        }
        if (cmdNorm.contains("next song") || cmdNorm.contains("agla gana") || cmdNorm.contains("agla gaana") || cmdNorm.contains("next track")) {
            return LocalIntentMatch.ControlMusic(MediaControlAction.NEXT)
        }
        if (cmdNorm.contains("previous song") || cmdNorm.contains("pichla gana") || cmdNorm.contains("pichhla gaana")) {
            return LocalIntentMatch.ControlMusic(MediaControlAction.PREVIOUS)
        }

        // 5. Song search & play: e.g., "Arijit Singh ka gana chalao", "Search for Arijit Singh songs on YouTube"
        val playMusicIndicators = listOf(
            "ka gana", "ka gaana", "ke gane", "ke gaane", "gana chalao", "gaana chalao",
            "song play", "songs play", "chalao", "bajao", "play ", "search for", "search "
        )
        val isYouTubeMusicSearch = playMusicIndicators.any { cmdNorm.contains(it) } &&
            (!cmdNorm.contains("search ") || cmdNorm.contains("youtube") || cmdNorm.contains("song") || cmdNorm.contains("gana") || cmdNorm.contains("gaana"))

        if (isYouTubeMusicSearch) {
            val appPref = when {
                cmdNorm.contains("youtube music") || cmdNorm.contains("yt music") -> "youtube_music"
                cmdNorm.contains("spotify") -> "spotify"
                cmdNorm.contains("youtube") -> "youtube"
                else -> null
            }
            val cleanedQuery = commandBody
                .replace(Regex("\\b(on youtube music|on youtube|on spotify|youtube music par|youtube par|spotify par)\\b", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\b(ka gana|ka gaana|ke gane|ke gaane|gana|gaana|song|songs|chalao|bajao|play|search for|search|please|zara|ek)\\b", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("\\s+"), " ")
                .trim(' ', '.', ',', '!', '?')
            if (cleanedQuery.length >= 2) {
                return LocalIntentMatch.PlayMusic(query = cleanedQuery, appPreference = appPref)
            }
        }

        return null
    }

    private fun matchCaringQuickReply(cmdNorm: String): LocalIntentMatch.QuickReply? {
        val nothingPatterns = listOf(
            "kuch nahi", "kuch nahin", "kuch nhi", "kuchh nahi", "bas kuch nahi",
            "कुछ नहीं", "nothing much", "nothing"
        )
        if (nothingPatterns.any { cmdNorm == it || cmdNorm == "$it yaar" || cmdNorm == "$it zoya" }) {
            return LocalIntentMatch.QuickReply(
                replyText = "अच्छा! फिर आज इतना खाली समय कैसे मिल गया?",
                expectsFollowUpMic = true
            )
        }

        val whatDoingPatterns = listOf(
            "kya kar rahi ho", "kya kar rahi hai", "kya kr rhi ho",
            "tum kya kar rahi ho", "क्या कर रही हो", "क्या कर रही हैं", "what are you doing"
        )
        if (whatDoingPatterns.any { cmdNorm.contains(it) }) {
            return LocalIntentMatch.QuickReply(
                replyText = "मैं तो यहीं हूँ Rehan Boss, आपकी बातें सुनने और मदद करने के लिए तैयार!",
                expectsFollowUpMic = true
            )
        }

        val badMoodPatterns = listOf(
            "mood achha nahi", "mood acha nahi", "mood accha nahi", "mood kharab",
            "mood off", "mera din achha nahi gaya", "mera din acha nahi gaya",
            "mera din accha nahi gaya", "mera din bura gaya", "mera din kharab gaya",
            "din achha nahi gaya", "din acha nahi gaya", "aaj din acha nahi tha",
            "aaj din achha nahi tha", "मूड अच्छा नहीं", "मूड खराब", "मेरा दिन अच्छा नहीं गया",
            "मेरा दिन खराब गया", "today was not good", "bad day", "sad hu", "sad hoon"
        )
        if (badMoodPatterns.any { cmdNorm.contains(it) }) {
            return LocalIntentMatch.QuickReply(
                replyText = "अरे Rehan Boss, क्या हुआ? आज कुछ परेशानी हुई है क्या? बताना चाहोगे?",
                expectsFollowUpMic = true,
                isCaringMood = true
            )
        }

        val openMusicAskPatterns = listOf(
            "ek gana sunao", "ek gaana sunao", "koi gana sunao", "koi gaana sunao",
            "gana sunao", "gaana sunao", "ek song sunao", "गाना सुनाओ", "एक गाना सुनाओ"
        )
        if (openMusicAskPatterns.any { cmdNorm == it || cmdNorm.startsWith("$it ") || cmdNorm.endsWith(" $it") }) {
            return LocalIntentMatch.QuickReply(
                replyText = "अरे वाह! आज गाने सुनने का मन है? कौन-सा गाना चलाऊँ?",
                expectsFollowUpMic = true
            )
        }

        return null
    }

    private fun matchCallCommand(commandBody: String): LocalIntentMatch.CallContact? {
        // Hindi/Hinglish: "<Name> ko call kar do" / "<Name> ko phone lagao"
        val hindiCallRegex = Regex(
            "^(.+?)\\s+(?:ko|pe|par)\\s+(?:call|phone)\\s*(?:kar\\s*do|kardo|karo|lagao|laga\\s*do|mila\\s*do|karna\\s*hai)?[.!\\s]*$",
            RegexOption.IGNORE_CASE
        )
        hindiCallRegex.find(commandBody)?.let { match ->
            val target = cleanEntityName(match.groupValues[1])
            if (target.isNotBlank()) return LocalIntentMatch.CallContact(target)
        }

        // English: "Call <Name>" / "Phone <Name>" / "Dial <Name>"
        val engCallRegex = Regex(
            "^(?:please\\s+)?(?:call|phone|dial)\\s+(.+?)[.!\\s]*$",
            RegexOption.IGNORE_CASE
        )
        engCallRegex.find(commandBody)?.let { match ->
            val target = cleanEntityName(match.groupValues[1])
            if (target.isNotBlank() && !target.contains("history", true)) {
                return LocalIntentMatch.CallContact(target)
            }
        }
        return null
    }

    private fun matchSmsCommand(commandBody: String): LocalIntentMatch.SendSms? {
        // Hinglish with colon or body: "Nehal Bhai ko message kar do: Hello" / "Nehal Bhai ko SMS bhejo Hello"
        val hindiSmsRegex = Regex(
            "^(.+?)\\s+(?:ko|to)\\s+(?:message|msg|sms|text)\\s*(?:kar\\s*do|kardo|karo|bhej\\s*do|bhejdo|bhejo|likho|send\\s*karo|send\\s*kar\\s*do)?(?:\\s*[:\\-,]\\s*|\\s+(?:ki|that|saying)\\s+|\\s+)(.+?)?$",
            RegexOption.IGNORE_CASE
        )
        hindiSmsRegex.find(commandBody)?.let { match ->
            val recipient = cleanEntityName(match.groupValues[1])
            val rawMsg = match.groupValues.getOrNull(2)?.trim()?.trimEnd('.', '!')
            val cleanMsg = rawMsg?.takeIf {
                it.isNotBlank() && !it.equals("kar do", true) && !it.equals("bhej do", true) && !it.equals("karo", true)
            }
            if (recipient.isNotBlank()) {
                return LocalIntentMatch.SendSms(recipientQuery = recipient, messageText = cleanMsg)
            }
        }

        // Bare Hinglish without body: "Nehal Bhai ko message kar do"
        val hindiBareSmsRegex = Regex(
            "^(.+?)\\s+(?:ko)\\s+(?:message|msg|sms|text)\\s*(?:kar\\s*do|kardo|karo|bhej\\s*do|bhejdo|bhejo)[.!\\s]*$",
            RegexOption.IGNORE_CASE
        )
        hindiBareSmsRegex.find(commandBody)?.let { match ->
            val recipient = cleanEntityName(match.groupValues[1])
            if (recipient.isNotBlank()) {
                return LocalIntentMatch.SendSms(recipientQuery = recipient, messageText = null)
            }
        }

        // English: "Send message to Nehal Bhai: Hello" / "Message Nehal Bhai saying Hello" / "Text Nehal Bhai Hello"
        val engSmsRegex = Regex(
            "^(?:send\\s+(?:an?\\s+)?(?:sms|message|text)\\s+to|message|sms|text)\\s+(.+?)(?:\\s*[:\\-,]\\s*|\\s+(?:saying|that)\\s+)(.+)$",
            RegexOption.IGNORE_CASE
        )
        engSmsRegex.find(commandBody)?.let { match ->
            val recipient = cleanEntityName(match.groupValues[1])
            val body = match.groupValues[2].trim().trimEnd('.')
            if (recipient.isNotBlank() && body.isNotBlank()) {
                return LocalIntentMatch.SendSms(recipientQuery = recipient, messageText = body)
            }
        }

        return null
    }

    private fun cleanEntityName(raw: String): String {
        return raw
            .replace(Regex("\\b(please|zara|mera|mere|ko)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', ',', '.', ':')
    }

    private fun normalize(text: String): String {
        return text.lowercase()
            .replace(Regex("[^a-z0-9\\u0900-\\u097F\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
