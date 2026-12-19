package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.model.VoiceOption
import com.example.model.VoiceStylePreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Maintains ONE strictly locked sweet, caring Indian female TTS voice across
 * greetings, AI replies, wake-word responses, and system prompts.
 *
 * IMPORTANT: Never silently switches to another voice if the locked voice is unavailable.
 * Instead, reports the issue explicitly via [isVoiceLockBroken] and [ttsError].
 */
class ZoyaVoiceEngine(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var tts: TextToSpeech? = null
    private var triedDefaultEngineFallback = false

    private var lockedVoice: Voice? = null
    private var preferredVoiceName: String? = null
    private var preferencesLoaded: Boolean = false
    private var pitch: Float = VoiceStylePreset.SWEET_CARING.pitch
    private var speechRate: Float = VoiceStylePreset.SWEET_CARING.rate

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _lockedVoiceOption = MutableStateFlow<VoiceOption?>(null)
    val lockedVoiceOption: StateFlow<VoiceOption?> = _lockedVoiceOption.asStateFlow()

    private val _isVoiceLockBroken = MutableStateFlow(false)
    val isVoiceLockBroken: StateFlow<Boolean> = _isVoiceLockBroken.asStateFlow()

    private val _missingLockedVoiceName = MutableStateFlow<String?>(null)
    val missingLockedVoiceName: StateFlow<String?> = _missingLockedVoiceName.asStateFlow()

    private val _availableIndianVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableIndianVoices: StateFlow<List<VoiceOption>> = _availableIndianVoices.asStateFlow()

    private val _ttsError = MutableStateFlow<String?>(null)
    val ttsError: StateFlow<String?> = _ttsError.asStateFlow()

    private val _engineLabel = MutableStateFlow("Google TTS (Checking...)")
    val engineLabel: StateFlow<String> = _engineLabel.asStateFlow()

    /** Invoked once when Zoya auto-locks a voice on first run so it persists immediately. */
    var onVoiceAutoLocked: ((String) -> Unit)? = null

    @Volatile
    private var activeUtteranceId: String? = null
    @Volatile
    private var onSpeechFinishedCallback: (() -> Unit)? = null

    private val assistantAudioAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }

    init {
        initializeTts(preferGoogleEngine = true)
    }

    private fun initializeTts(preferGoogleEngine: Boolean) {
        val googleTtsPackage = "com.google.android.tts"
        val listener = TextToSpeech.OnInitListener { status ->
            if (status == TextToSpeech.SUCCESS) {
                configureEngineAudioAndListener()
                _engineLabel.value = if (preferGoogleEngine && isGoogleEngineActive()) {
                    "Google Neural TTS"
                } else {
                    resolveCurrentEngineLabel()
                }
                _isReady.value = true
                if (preferencesLoaded) {
                    setupVoiceSelection()
                }
            } else if (preferGoogleEngine && !triedDefaultEngineFallback) {
                // Retry once with system default engine if Google TTS wasn't available
                triedDefaultEngineFallback = true
                runCatching { tts?.shutdown() }
                tts = null
                initializeTts(preferGoogleEngine = false)
            } else {
                _isReady.value = false
                _engineLabel.value = "TTS Unavailable"
                _ttsError.value = "Rehan Boss, phone ka TTS engine start nahi ho paya. Kripya System TTS Settings check karein."
            }
        }

        tts = try {
            if (preferGoogleEngine) {
                TextToSpeech(context.applicationContext, listener, googleTtsPackage)
            } else {
                TextToSpeech(context.applicationContext, listener)
            }
        } catch (_: Exception) {
            if (preferGoogleEngine && !triedDefaultEngineFallback) {
                triedDefaultEngineFallback = true
                TextToSpeech(context.applicationContext, listener)
            } else {
                _isReady.value = false
                _ttsError.value = "TTS initialize nahi ho paya. System TTS Settings check karein."
                null
            }
        }
    }

    private fun configureEngineAudioAndListener() {
        val engine = tts ?: return
        runCatching { engine.setAudioAttributes(assistantAudioAttributes) }

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId == activeUtteranceId) {
                    _isSpeaking.value = true
                }
            }

            override fun onDone(utteranceId: String?) {
                handleUtteranceComplete(utteranceId)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                handleUtteranceComplete(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId == activeUtteranceId) {
                    _ttsError.value = "Voice playback error ($errorCode). Selected voice data check karein."
                }
                handleUtteranceComplete(utteranceId)
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (utteranceId == activeUtteranceId) {
                    abandonAudioFocus()
                    _isSpeaking.value = false
                    activeUtteranceId = null
                    onSpeechFinishedCallback = null
                }
            }
        })
    }

    private fun handleUtteranceComplete(utteranceId: String?) {
        if (utteranceId != null && activeUtteranceId != null && utteranceId != activeUtteranceId) {
            // An older flushed utterance finished — do not clobber the active utterance!
            return
        }
        abandonAudioFocus()
        _isSpeaking.value = false
        val cb = onSpeechFinishedCallback
        activeUtteranceId = null
        onSpeechFinishedCallback = null
        cb?.invoke()
    }

    fun applyInitialPreferences(savedVoiceName: String?, pitch: Float, rate: Float) {
        this.preferredVoiceName = savedVoiceName?.takeIf { it.isNotBlank() }
        this.pitch = pitch.coerceIn(0.80f, 1.30f)
        this.speechRate = rate.coerceIn(0.75f, 1.25f)
        this.preferencesLoaded = true
        if (_isReady.value) {
            setupVoiceSelection()
        }
    }

    fun applyPreferences(savedVoiceName: String?, pitch: Float, rate: Float) {
        if (savedVoiceName != null) {
            this.preferredVoiceName = savedVoiceName.takeIf { it.isNotBlank() }
        }
        this.pitch = pitch.coerceIn(0.80f, 1.30f)
        this.speechRate = rate.coerceIn(0.75f, 1.25f)
        if (_isReady.value && preferencesLoaded) {
            setupVoiceSelection()
        }
    }

    fun refreshVoiceLock() {
        preferencesLoaded = true
        if (_isReady.value) {
            setupVoiceSelection()
        } else {
            initializeTts(preferGoogleEngine = true)
        }
    }

    fun resetToBestIndianFemaleVoice(): String? {
        preferredVoiceName = null
        _isVoiceLockBroken.value = false
        _missingLockedVoiceName.value = null
        _ttsError.value = null
        if (_isReady.value) {
            setupVoiceSelection()
        }
        return lockedVoice?.name
    }

    private fun setupVoiceSelection() {
        val engine = tts ?: return
        val allVoices = runCatching { engine.voices?.toList().orEmpty() }.getOrElse { emptyList() }

        val indianVoices = allVoices.filter { voice ->
            val lang = voice.locale.language.lowercase(Locale.ROOT)
            val country = voice.locale.country.uppercase(Locale.ROOT)
            (lang == "hi" && (country == "IN" || country.isEmpty())) ||
                (lang == "en" && country == "IN")
        }.sortedWith(compareByDescending<Voice> { scoreIndianFemaleVoice(it) }.thenBy { it.name })

        _availableIndianVoices.value = indianVoices.map { it.toVoiceOption() }

        val savedName = preferredVoiceName
        if (!savedName.isNullOrBlank()) {
            // STRICT VOICE LOCK: Never silently switch to another voice if the locked voice is unavailable!
            val exactMatch = allVoices.firstOrNull { it.name == savedName }
            if (exactMatch != null) {
                lockedVoice = exactMatch
                engine.voice = exactMatch
                engine.language = exactMatch.locale
                _lockedVoiceOption.value = exactMatch.toVoiceOption()
                _isVoiceLockBroken.value = false
                _missingLockedVoiceName.value = null
                _ttsError.value = null
            } else {
                lockedVoice = null
                _lockedVoiceOption.value = null
                _isVoiceLockBroken.value = true
                _missingLockedVoiceName.value = savedName
                _ttsError.value =
                    "Locked voice '$savedName' is unavailable on this device. Voice change nahi ki gayi hai — Settings se voice re-select ya Google TTS data download karein."
                return
            }
        } else {
            // First launch (no voice locked yet): pick the highest-quality Indian female neural voice and lock it!
            val bestFemale = indianVoices.firstOrNull { scoreIndianFemaleVoice(it) > 0 }
                ?: indianVoices.firstOrNull()

            if (bestFemale != null) {
                lockedVoice = bestFemale
                preferredVoiceName = bestFemale.name
                engine.voice = bestFemale
                engine.language = bestFemale.locale
                _lockedVoiceOption.value = bestFemale.toVoiceOption()
                _isVoiceLockBroken.value = false
                _missingLockedVoiceName.value = null
                _ttsError.value = null
                onVoiceAutoLocked?.invoke(bestFemale.name)
            } else {
                // No Indian voices listed on device — report clearly and check hi-IN availability
                val hiIn = Locale("hi", "IN")
                val hiStatus = engine.isLanguageAvailable(hiIn)
                if (hiStatus >= TextToSpeech.LANG_AVAILABLE) {
                    engine.language = hiIn
                    val active = runCatching { engine.voice }.getOrNull()
                    lockedVoice = active
                    _lockedVoiceOption.value = active?.toVoiceOption() ?: VoiceOption(
                        name = "default_hi_in",
                        localeTag = "hi-IN",
                        displayLabel = "Default Hindi (India)",
                        isNetwork = false,
                        isFemale = true,
                        isNeural = false,
                        qualityLabel = "System"
                    )
                    _isVoiceLockBroken.value = false
                    _missingLockedVoiceName.value = null
                    _ttsError.value = "Specific Indian female neural voices nahi mile. Google Speech Services se Hindi (India) voice download karein for best quality."
                } else {
                    lockedVoice = null
                    _lockedVoiceOption.value = null
                    _isVoiceLockBroken.value = true
                    _missingLockedVoiceName.value = "hi-IN Indian Female"
                    _ttsError.value = "Rehan Boss, phone mein Indian Hindi (hi-IN) voice pack installed nahi hai. Settings → System TTS mein Hindi (India) install karein."
                }
            }
        }

        engine.setPitch(pitch)
        engine.setSpeechRate(speechRate)
    }

    fun lockSpecificVoice(voiceName: String): Boolean {
        preferredVoiceName = voiceName
        val engine = tts ?: return false
        val match = runCatching { engine.voices?.firstOrNull { it.name == voiceName } }.getOrNull()
        return if (match != null) {
            lockedVoice = match
            engine.voice = match
            engine.language = match.locale
            engine.setPitch(pitch)
            engine.setSpeechRate(speechRate)
            _lockedVoiceOption.value = match.toVoiceOption()
            _isVoiceLockBroken.value = false
            _missingLockedVoiceName.value = null
            _ttsError.value = null
            true
        } else {
            lockedVoice = null
            _lockedVoiceOption.value = null
            _isVoiceLockBroken.value = true
            _missingLockedVoiceName.value = voiceName
            _ttsError.value = "Selected voice '$voiceName' ab available nahi hai. Kripya koi aur Indian female voice choose karein."
            false
        }
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        val engine = tts ?: run {
            _ttsError.value = "TTS engine ready nahi hai."
            onDone?.invoke()
            return
        }
        if (!_isReady.value) {
            onDone?.invoke()
            return
        }
        // Strict voice lock enforcement: never speak in a silently substituted voice!
        if (_isVoiceLockBroken.value) {
            val missing = _missingLockedVoiceName.value ?: "locked voice"
            _ttsError.value = "Locked voice '$missing' unavailable hai. Silent voice switch block kar diya gaya hai — Settings mein voice check karein."
            onDone?.invoke()
            return
        }

        val cleanText = sanitizeForNaturalSpeech(text)
        if (cleanText.isBlank()) {
            onDone?.invoke()
            return
        }

        // Re-assert exact locked voice & smooth modulation before every utterance
        val targetVoice = lockedVoice
        if (targetVoice != null) {
            val currentName = runCatching { engine.voice?.name }.getOrNull()
            if (currentName != targetVoice.name) {
                val stillPresent = runCatching { engine.voices?.firstOrNull { it.name == targetVoice.name } }.getOrNull()
                if (stillPresent == null) {
                    lockedVoice = null
                    _lockedVoiceOption.value = null
                    _isVoiceLockBroken.value = true
                    _missingLockedVoiceName.value = targetVoice.name
                    _ttsError.value = "Locked voice '${targetVoice.name}' unavailable ho gayi hai. Voice change nahi ki gayi."
                    onDone?.invoke()
                    return
                }
                engine.voice = stillPresent
                engine.language = stillPresent.locale
            }
        }

        engine.setPitch(pitch)
        engine.setSpeechRate(speechRate)
        runCatching { engine.setAudioAttributes(assistantAudioAttributes) }

        requestAudioFocus()
        val utteranceId = UUID.randomUUID().toString()
        activeUtteranceId = utteranceId
        onSpeechFinishedCallback = onDone

        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 0.92f) // Soft, clear, never harsh/loud
        }

        val result = engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        if (result == TextToSpeech.ERROR) {
            abandonAudioFocus()
            activeUtteranceId = null
            onSpeechFinishedCallback = null
            _isSpeaking.value = false
            _ttsError.value = "Voice bolne mein TTS error aaya. System TTS Settings check karein."
            onDone?.invoke()
        }
    }

    fun stopSpeaking() {
        activeUtteranceId = null
        onSpeechFinishedCallback = null
        tts?.stop()
        abandonAudioFocus()
        _isSpeaking.value = false
    }

    fun openSystemTtsSettings() {
        val intent = Intent("com.android.settings.TTS_SETTINGS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun shutdown() {
        stopSpeaking()
        tts?.shutdown()
        tts = null
        _isReady.value = false
    }

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(assistantAudioAttributes)
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                focusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        }
    }

    private fun isGoogleEngineActive(): Boolean {
        val pkg = runCatching { tts?.defaultEngine }.getOrNull().orEmpty()
        return pkg.contains("google", ignoreCase = true)
    }

    private fun resolveCurrentEngineLabel(): String {
        val enginePkg = runCatching { tts?.defaultEngine }.getOrNull().orEmpty()
        return when {
            enginePkg.contains("google", true) -> "Google Neural TTS"
            enginePkg.contains("samsung", true) -> "Samsung TTS"
            enginePkg.isNotBlank() -> enginePkg.substringAfterLast('.')
            else -> "Android TTS"
        }
    }

    private fun scoreIndianFemaleVoice(voice: Voice): Int {
        var score = 0
        val name = voice.name.lowercase(Locale.ROOT)
        val localeTag = voice.locale.toLanguageTag().lowercase(Locale.ROOT)

        // Prioritize natural Hindi (India) first, then Indian English
        if (localeTag.startsWith("hi-in")) score += 60
        else if (localeTag.startsWith("en-in")) score += 40

        // Known Google & system Indian female voice markers
        val femaleTokens = listOf("hia", "hie", "hic", "ena", "enc", "ene", "female", "woman", "sangeeta", "lekha", "aditi", "raveena", "kajal")
        val maleTokens = listOf("hid", "hib", "hif", "end", "enb", "male", "man", "rishi", "prabhat", "dev")

        if (femaleTokens.any { name.contains(it) }) score += 140
        if (maleTokens.any { name.contains(it) }) score -= 220

        // Prefer natural / neural / high-quality voices
        val neuralTokens = listOf("neural", "wavenet", "studio", "natural", "hq", "hd", "-x-")
        if (neuralTokens.any { name.contains(it) }) score += 35

        when {
            voice.quality >= Voice.QUALITY_VERY_HIGH -> score += 35
            voice.quality >= Voice.QUALITY_HIGH -> score += 25
            voice.quality >= Voice.QUALITY_NORMAL -> score += 10
        }

        // Slight edge to local offline high-quality voices for zero-latency wake responses
        if (!voice.isNetworkConnectionRequired) score += 18

        return score
    }

    private fun Voice.toVoiceOption(): VoiceOption {
        val lower = name.lowercase(Locale.ROOT)
        val isFemale = listOf("hia", "hie", "hic", "ena", "enc", "ene", "female", "woman", "sangeeta", "lekha", "aditi", "raveena", "kajal")
            .any { lower.contains(it) }
        val isMale = listOf("hid", "hib", "hif", "end", "enb", "male", "man", "rishi", "prabhat", "dev")
            .any { lower.contains(it) }
        val isNeural = listOf("neural", "wavenet", "studio", "natural", "hq", "hd", "-x-")
            .any { lower.contains(it) } || quality >= Voice.QUALITY_HIGH

        val genderHint = when {
            isFemale -> "Female"
            isMale -> "Male"
            else -> "Voice"
        }
        val langLabel = when (locale.language.lowercase(Locale.ROOT)) {
            "hi" -> "Hindi (India)"
            "en" -> "English (India)"
            else -> locale.displayName
        }
        val qualityLabel = when {
            isNeural && !isNetworkConnectionRequired -> "Neural • Local"
            isNeural && isNetworkConnectionRequired -> "Neural • HD"
            !isNetworkConnectionRequired -> "Local • Fast"
            else -> "Network"
        }
        return VoiceOption(
            name = name,
            localeTag = locale.toLanguageTag(),
            displayLabel = "$langLabel • $genderHint",
            isNetwork = isNetworkConnectionRequired,
            isFemale = isFemale,
            isNeural = isNeural,
            qualityLabel = qualityLabel
        )
    }

    /**
     * Shapes text for soft, sweet, natural Hindi/Hinglish speech:
     * - Strips emojis & markdown so TTS never reads "sparkling heart" or "asterisk".
     * - Keeps natural conversational pauses using commas & periods.
     * - Smooths Devanagari danda (।), em-dashes, and ellipses.
     */
    private fun sanitizeForNaturalSpeech(input: String): String {
        val withoutMarkdown = input
            .replace("*", "")
            .replace("#", "")
            .replace("`", "")
            .replace("_", " ")

        val withoutEmojis = withoutMarkdown.filter { ch ->
            val type = Character.getType(ch)
            type != Character.SURROGATE.toInt() &&
                type != Character.OTHER_SYMBOL.toInt() &&
                type != Character.NON_SPACING_MARK.toInt() || ch.code in 0x0900..0x097F
        }

        return withoutEmojis
            .replace("।", ". ")
            .replace("—", ", ")
            .replace("–", ", ")
            .replace("...", ", ")
            .replace("…", ", ")
            .replace(" : ", ", ")
            .replace(Regex("\\bZOYA\\b"), "Zoya")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
