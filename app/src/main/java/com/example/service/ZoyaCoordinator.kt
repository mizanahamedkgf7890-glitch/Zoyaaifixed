package com.example.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.actions.ContactRepository
import com.example.actions.ContactSearchResult
import com.example.actions.DeviceActionController
import com.example.actions.LocalCommandMatcher
import com.example.actions.LocalIntentMatch
import com.example.ai.ActionExecutorBridge
import com.example.ai.GeminiBrainService
import com.example.ai.GeminiResult
import com.example.data.GitHubCicdRepository
import com.example.data.SecureKeyManager
import com.example.model.ActionBadge
import com.example.model.ApkBuildInfo
import com.example.model.AssistantStatus
import com.example.model.ChatMessage
import com.example.model.ConnectionState
import com.example.model.ContactCandidate
import com.example.model.DeviceActionResult
import com.example.model.KeyTestResult
import com.example.model.MediaControlAction
import com.example.model.MessageSender
import com.example.model.PendingInteraction
import com.example.model.VoiceStylePreset
import com.example.model.ZoyaLanguage
import com.example.model.ZoyaMood
import com.example.model.ZoyaUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class ZoyaCoordinator(private val appContext: Context) {

    val keyManager = SecureKeyManager(appContext)
    val voiceEngine = ZoyaVoiceEngineBridge(appContext)
    val actionController = DeviceActionController(appContext)
    val contactRepository = ContactRepository(appContext)
    val geminiBrain = GeminiBrainService()
    val cicdRepository = GitHubCicdRepository()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private var activeSpeechRecognizer: SpeechRecognizer? = null
    private var isManualListening = false
    private var onPauseWakeWordListener: (() -> Unit)? = null
    private var onResumeWakeWordListener: (() -> Unit)? = null

    private val _uiState = MutableStateFlow(ZoyaUiState())
    val uiState: StateFlow<ZoyaUiState> = _uiState.asStateFlow()

    private val brainBridge = object : ActionExecutorBridge {
        override fun openApp(appName: String): DeviceActionResult = actionController.openApp(appName)
        override fun playMusic(query: String, appPreference: String?): DeviceActionResult =
            actionController.playMusic(query, appPreference)
        override fun controlMusic(action: MediaControlAction): DeviceActionResult =
            actionController.controlMusic(action)
        override suspend fun prepareCall(contactName: String): DeviceActionResult =
            resolveCallPreparation(contactName)
        override suspend fun prepareSms(recipientName: String, messageText: String?): DeviceActionResult =
            resolveSmsPreparation(recipientName, messageText)
    }

    init {
        voiceEngine.engine.onVoiceAutoLocked = { voiceName ->
            scope.launch { keyManager.setSelectedVoiceName(voiceName) }
        }
        registerNetworkMonitor()
        loadApkBuildInfo()
        refreshPermissionsAndApps()
        observeSettings()
        observeVoiceEngine()
        seedWelcomeMessage()
    }

    private fun registerNetworkMonitor() {
        val cm = connectivityManager ?: return
        val currentlyConnected = checkNetworkAvailable(cm)
        updateNetworkState(currentlyConnected)
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    mainHandler.post { updateNetworkState(true) }
                }

                override fun onLost(network: Network) {
                    mainHandler.post { updateNetworkState(checkNetworkAvailable(cm)) }
                }
            })
        }
    }

    private fun checkNetworkAvailable(cm: ConnectivityManager): Boolean {
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun updateNetworkState(connected: Boolean) {
        _uiState.update { state ->
            val nextConnection = when {
                !connected -> ConnectionState.OFFLINE
                !state.hasApiKey -> ConnectionState.NO_API_KEY
                state.connectionState == ConnectionState.OFFLINE -> ConnectionState.READY
                else -> state.connectionState
            }
            state.copy(
                isNetworkConnected = connected,
                connectionState = nextConnection,
                lastConnectionError = if (connected && state.connectionState == ConnectionState.OFFLINE) null else state.lastConnectionError
            )
        }
    }

    private fun loadApkBuildInfo() {
        val info = runCatching {
            val pkgInfo = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            val appInfo = appContext.applicationInfo
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode
            }
            val minSdkVal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) appInfo.minSdkVersion else 24
            ApkBuildInfo(
                appName = appContext.getString(com.example.R.string.app_name),
                applicationId = BuildConfig.APPLICATION_ID,
                versionName = pkgInfo.versionName ?: BuildConfig.VERSION_NAME,
                versionCode = vCode,
                buildType = BuildConfig.BUILD_TYPE,
                isDebuggable = BuildConfig.DEBUG,
                minSdk = minSdkVal,
                targetSdk = appInfo.targetSdkVersion
            )
        }.getOrElse {
            ApkBuildInfo(
                appName = "Zoya AI",
                applicationId = BuildConfig.APPLICATION_ID,
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE,
                buildType = BuildConfig.BUILD_TYPE,
                isDebuggable = BuildConfig.DEBUG,
                minSdk = 24,
                targetSdk = 37
            )
        }
        _uiState.update { it.copy(apkBuildInfo = info) }
    }

    private fun seedWelcomeMessage() {
        val welcome = "जी Rehan Boss! 💗 बस आपकी मदद के लिए तैयार हूँ!"
        _uiState.update {
            it.copy(
                latestZoyaReply = welcome,
                messages = listOf(
                    ChatMessage(
                        id = UUID.randomUUID().toString(),
                        sender = MessageSender.ZOYA,
                        text = welcome
                    )
                )
            )
        }
    }

    private fun observeSettings() {
        scope.launch {
            keyManager.hasApiKeyFlow.collect { hasKey ->
                val masked = if (hasKey) keyManager.getMaskedApiKey() else ""
                _uiState.update { state ->
                    val nextConn = when {
                        !state.isNetworkConnected -> ConnectionState.OFFLINE
                        !hasKey -> ConnectionState.NO_API_KEY
                        state.connectionState == ConnectionState.NO_API_KEY ||
                            state.connectionState == ConnectionState.AUTH_ERROR -> ConnectionState.READY
                        else -> state.connectionState
                    }
                    state.copy(
                        hasApiKey = hasKey,
                        maskedApiKey = masked,
                        connectionState = nextConn,
                        lastConnectionError = if (hasKey && state.connectionState == ConnectionState.NO_API_KEY) null else state.lastConnectionError
                    )
                }
            }
        }
        scope.launch {
            keyManager.selectedLanguageFlow.collect { code ->
                _uiState.update { it.copy(selectedLanguage = ZoyaLanguage.fromCode(code)) }
            }
        }
        scope.launch {
            keyManager.darkThemeEnabledFlow.collect { isDark ->
                _uiState.update { it.copy(darkThemeEnabled = isDark) }
            }
        }
        scope.launch {
            keyManager.githubRepoFlow.collect { repo ->
                _uiState.update { it.copy(githubRepo = repo) }
            }
        }
        scope.launch {
            keyManager.hasGithubTokenFlow.collect { hasToken ->
                _uiState.update { it.copy(hasGithubToken = hasToken) }
            }
        }
        scope.launch {
            keyManager.wakeWordEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(wakeWordEnabled = enabled) }
            }
        }
        scope.launch {
            val savedVoice = keyManager.selectedVoiceNameFlow.first()
            val savedPitch = keyManager.voicePitchFlow.first()
            val savedRate = keyManager.voiceRateFlow.first()
            val savedPreset = VoiceStylePreset.fromId(keyManager.voiceStylePresetFlow.first())
            _uiState.update {
                it.copy(
                    voicePitch = savedPitch,
                    voiceRate = savedRate,
                    activeVoicePreset = savedPreset
                )
            }
            voiceEngine.engine.applyInitialPreferences(savedVoice, savedPitch, savedRate)

            // Keep observing subsequent changes
            launch {
                keyManager.selectedVoiceNameFlow.collect { voiceName ->
                    if (!voiceName.isNullOrBlank()) {
                        voiceEngine.engine.applyPreferences(
                            voiceName,
                            _uiState.value.voicePitch,
                            _uiState.value.voiceRate
                        )
                    }
                }
            }
            launch {
                keyManager.voicePitchFlow.collect { pitch ->
                    _uiState.update { it.copy(voicePitch = pitch) }
                    voiceEngine.engine.applyPreferences(null, pitch, _uiState.value.voiceRate)
                }
            }
            launch {
                keyManager.voiceRateFlow.collect { rate ->
                    _uiState.update { it.copy(voiceRate = rate) }
                    voiceEngine.engine.applyPreferences(null, _uiState.value.voicePitch, rate)
                }
            }
            launch {
                keyManager.voiceStylePresetFlow.collect { presetId ->
                    _uiState.update { it.copy(activeVoicePreset = VoiceStylePreset.fromId(presetId)) }
                }
            }
        }
    }

    private fun observeVoiceEngine() {
        scope.launch {
            voiceEngine.engine.isReady.collect { ready ->
                _uiState.update { it.copy(ttsReady = ready) }
            }
        }
        scope.launch {
            voiceEngine.engine.lockedVoiceOption.collect { option ->
                _uiState.update { it.copy(lockedVoice = option) }
            }
        }
        scope.launch {
            voiceEngine.engine.isVoiceLockBroken.collect { broken ->
                _uiState.update { it.copy(isVoiceLockBroken = broken) }
            }
        }
        scope.launch {
            voiceEngine.engine.missingLockedVoiceName.collect { missing ->
                _uiState.update { it.copy(missingLockedVoiceName = missing) }
            }
        }
        scope.launch {
            voiceEngine.engine.engineLabel.collect { label ->
                _uiState.update { it.copy(ttsEngineLabel = label) }
            }
        }
        scope.launch {
            voiceEngine.engine.availableIndianVoices.collect { list ->
                _uiState.update { it.copy(availableIndianVoices = list) }
            }
        }
        scope.launch {
            voiceEngine.engine.ttsError.collect { err ->
                _uiState.update { it.copy(ttsError = err) }
            }
        }
        scope.launch {
            voiceEngine.engine.isSpeaking.collect { speaking ->
                _uiState.update { state ->
                    val nextStatus = when {
                        speaking -> AssistantStatus.SPEAKING
                        state.status == AssistantStatus.SPEAKING -> AssistantStatus.IDLE
                        else -> state.status
                    }
                    state.copy(status = nextStatus)
                }
            }
        }
    }

    fun refreshPermissionsAndApps() {
        val micGranted = isGranted(Manifest.permission.RECORD_AUDIO)
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
        val contactsGranted = isGranted(Manifest.permission.READ_CONTACTS)
        val callGranted = isGranted(Manifest.permission.CALL_PHONE)
        val smsGranted = isGranted(Manifest.permission.SEND_SMS)

        _uiState.update {
            it.copy(
                micPermissionGranted = micGranted,
                notificationPermissionGranted = notifGranted,
                contactsPermissionGranted = contactsGranted,
                callPermissionGranted = callGranted,
                smsPermissionGranted = smsGranted,
                needsContactsPermissionPrompt = if (contactsGranted) false else it.needsContactsPermissionPrompt,
                installedApps = actionController.getInstalledTargetAppsStatus()
            )
        }
    }

    private fun isGranted(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun registerWakeServiceHooks(
        onPauseForInteraction: () -> Unit,
        onResumeAfterInteraction: () -> Unit
    ) {
        onPauseWakeWordListener = onPauseForInteraction
        onResumeWakeWordListener = onResumeAfterInteraction
    }

    fun unregisterWakeServiceHooks() {
        onPauseWakeWordListener = null
        onResumeWakeWordListener = null
    }

    fun setWakeServiceState(running: Boolean, paused: Boolean, statusText: String) {
        _uiState.update {
            it.copy(
                wakeWordServiceRunning = running,
                wakeWordPaused = paused,
                wakeWordStateText = statusText
            )
        }
    }

    fun startWakeWordService() {
        refreshPermissionsAndApps()
        if (!_uiState.value.micPermissionGranted) {
            _uiState.update {
                it.copy(
                    statusBannerError = "Rehan Boss, Wake Word ke liye pehle Microphone permission allow kijiye."
                )
            }
            return
        }
        scope.launch { keyManager.setWakeWordEnabled(true) }
        val intent = Intent(appContext, WakeWordService::class.java).apply {
            action = WakeWordService.ACTION_START
        }
        ContextCompat.startForegroundService(appContext, intent)
    }

    fun pauseWakeWordService() {
        if (!_uiState.value.wakeWordServiceRunning) return
        val intent = Intent(appContext, WakeWordService::class.java).apply {
            action = WakeWordService.ACTION_PAUSE
        }
        runCatching { appContext.startService(intent) }
    }

    fun resumeWakeWordService() {
        if (!_uiState.value.wakeWordServiceRunning) {
            startWakeWordService()
            return
        }
        val intent = Intent(appContext, WakeWordService::class.java).apply {
            action = WakeWordService.ACTION_RESUME
        }
        runCatching { appContext.startService(intent) }
    }

    fun stopWakeWordService() {
        scope.launch { keyManager.setWakeWordEnabled(false) }
        val intent = Intent(appContext, WakeWordService::class.java).apply {
            action = WakeWordService.ACTION_STOP
        }
        runCatching { appContext.startService(intent) }
        setWakeServiceState(running = false, paused = false, statusText = "Off")
    }

    fun toggleManualMic() {
        if (isManualListening) {
            stopManualListening()
        } else {
            startManualListening()
        }
    }

    fun startManualListening() {
        refreshPermissionsAndApps()
        if (!_uiState.value.micPermissionGranted) {
            _uiState.update {
                it.copy(
                    status = AssistantStatus.ERROR,
                    statusBannerError = "Rehan Boss, baat karne ke liye Microphone permission chahiye."
                )
            }
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _uiState.update {
                it.copy(
                    status = AssistantStatus.ERROR,
                    statusBannerError = "Is device par Android Speech Recognition service available nahi hai. Aap Chat se type kar sakte hain, Rehan Boss."
                )
            }
            return
        }

        mainHandler.post {
            voiceEngine.engine.stopSpeaking()
            onPauseWakeWordListener?.invoke()
            destroyActiveRecognizer()

            isManualListening = true
            _uiState.update {
                it.copy(
                    status = AssistantStatus.LISTENING,
                    partialTranscript = "Sun rahi hoon, Rehan Boss...",
                    statusBannerError = null
                )
            }

            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            activeSpeechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        _uiState.update { it.copy(partialTranscript = partial) }
                    }
                }

                override fun onResults(results: Bundle?) {
                    val finalSpoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    isManualListening = false
                    destroyActiveRecognizer()
                    _uiState.update { it.copy(partialTranscript = "") }

                    if (finalSpoken.isNotBlank()) {
                        processUserUtterance(finalSpoken, fromWakeWord = false)
                    } else {
                        _uiState.update { it.copy(status = AssistantStatus.IDLE) }
                        onResumeWakeWordListener?.invoke()
                    }
                }

                override fun onError(error: Int) {
                    isManualListening = false
                    destroyActiveRecognizer()
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> null
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "Microphone permission missing hai, Rehan Boss."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Voice recognition ke liye network issue aaya, Rehan Boss."
                        else -> "Aawaz clear nahi aayi ($error), Rehan Boss. Ek baar aur try kijiye."
                    }
                    _uiState.update {
                        it.copy(
                            status = if (msg == null) AssistantStatus.IDLE else AssistantStatus.ERROR,
                            partialTranscript = "",
                            statusBannerError = msg
                        )
                    }
                    onResumeWakeWordListener?.invoke()
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, _uiState.value.selectedLanguage.speechLocaleTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                // Give Rehan Boss natural pause room so Zoya never interrupts mid-sentence
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1350L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1050L)
            }
            recognizer.startListening(intent)
        }
    }

    fun stopManualListening() {
        mainHandler.post {
            isManualListening = false
            destroyActiveRecognizer()
            _uiState.update {
                it.copy(
                    status = AssistantStatus.IDLE,
                    mood = ZoyaMood.HAPPY,
                    continuousListeningMode = false,
                    partialTranscript = ""
                )
            }
            onResumeWakeWordListener?.invoke()
        }
    }

    fun toggleContinuousListeningMode() {
        val next = !_uiState.value.continuousListeningMode
        _uiState.update { it.copy(continuousListeningMode = next) }
        if (next && !isManualListening && _uiState.value.micPermissionGranted) {
            startManualListening()
        }
    }

    fun onWakePhraseDetected(rawTranscript: String, trailingCommand: String?) {
        mainHandler.post {
            if (!trailingCommand.isNullOrBlank()) {
                processUserUtterance(rawTranscript, fromWakeWord = true)
            } else {
                val userMsg = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    sender = MessageSender.USER,
                    text = rawTranscript.ifBlank { "Hello Zoya" }
                )
                val reply = "जी Rehan Boss! बताइए, क्या कर रहे हो आज?"
                val zoyaMsg = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    sender = MessageSender.ZOYA,
                    text = reply
                )
                geminiBrain.recordLocalTurn(userMsg.text, reply)
                _uiState.update {
                    it.copy(
                        mood = ZoyaMood.HAPPY,
                        latestZoyaReply = reply,
                        messages = it.messages + userMsg + zoyaMsg,
                        statusBannerError = null
                    )
                }
                voiceEngine.engine.speak(reply) {
                    // Keep listening for commands right after wake word!
                    startManualListening()
                }
            }
        }
    }

    fun processUserUtterance(rawInput: String, fromWakeWord: Boolean = false) {
        val text = rawInput.trim()
        if (text.isEmpty()) return

        val userMessage = ChatMessage(
            id = UUID.randomUUID().toString(),
            sender = MessageSender.USER,
            text = text
        )
        _uiState.update {
            it.copy(
                messages = it.messages + userMessage,
                status = AssistantStatus.THINKING,
                statusBannerError = null
            )
        }

        scope.launch {
            // 0. Check if we are currently waiting for confirmation or contact disambiguation
            val pending = _uiState.value.pendingInteraction
            if (pending != null) {
                if (handlePendingVoiceOrTextResponse(text, pending)) {
                    return@launch
                }
            }

            // 1. Fast local command matching (apps, music, calls, SMS, wake greeting)
            val directMatch = LocalCommandMatcher.matchDirectCommand(text)
            if (directMatch != null) {
                when (directMatch) {
                    is LocalIntentMatch.WakeGreeting -> {
                        val reply = "जी Rehan Boss! बताइए, क्या कर रहे हो आज?"
                        _uiState.update { it.copy(mood = ZoyaMood.HAPPY) }
                        geminiBrain.recordLocalTurn(text, reply)
                        appendZoyaReply(
                            reply = reply,
                            badge = null,
                            isError = false,
                            openMicAfterReply = true,
                            resumeWakeAfter = !fromWakeWord
                        )
                        return@launch
                    }
                    is LocalIntentMatch.QuickReply -> {
                        _uiState.update {
                            it.copy(mood = if (directMatch.isCaringMood) ZoyaMood.CARING else ZoyaMood.HAPPY)
                        }
                        geminiBrain.recordLocalTurn(text, directMatch.replyText)
                        appendZoyaReply(
                            reply = directMatch.replyText,
                            badge = null,
                            isError = false,
                            openMicAfterReply = directMatch.expectsFollowUpMic,
                            resumeWakeAfter = !directMatch.expectsFollowUpMic
                        )
                        return@launch
                    }
                    is LocalIntentMatch.OpenApp -> {
                        val res = actionController.openApp(directMatch.appName)
                        val reply = if (fromWakeWord) {
                            "जी Rehan Boss! ${res.detail.removePrefix("जी Rehan Boss! ")}"
                        } else res.detail
                        geminiBrain.recordLocalTurn(text, reply)
                        appendZoyaReply(
                            reply = reply,
                            badge = ActionBadge(res.actionLabel, res.success),
                            isError = !res.success,
                            resumeWakeAfter = true
                        )
                        return@launch
                    }
                    is LocalIntentMatch.PlayMusic -> {
                        val res = actionController.playMusic(directMatch.query, directMatch.appPreference)
                        geminiBrain.recordLocalTurn(text, res.detail)
                        appendZoyaReply(
                            reply = res.detail,
                            badge = ActionBadge(res.actionLabel, res.success),
                            isError = !res.success,
                            resumeWakeAfter = true
                        )
                        return@launch
                    }
                    is LocalIntentMatch.ControlMusic -> {
                        val res = actionController.controlMusic(directMatch.action)
                        geminiBrain.recordLocalTurn(text, res.detail)
                        appendZoyaReply(
                            reply = res.detail,
                            badge = ActionBadge(res.actionLabel, res.success),
                            isError = !res.success,
                            resumeWakeAfter = true
                        )
                        return@launch
                    }
                    is LocalIntentMatch.CallContact -> {
                        val res = resolveCallPreparation(directMatch.contactQuery)
                        geminiBrain.recordLocalTurn(text, res.detail)
                        appendZoyaReply(
                            reply = res.detail,
                            badge = ActionBadge(res.actionLabel, res.success),
                            isError = !res.success,
                            openMicAfterReply = _uiState.value.pendingInteraction != null,
                            resumeWakeAfter = _uiState.value.pendingInteraction == null
                        )
                        return@launch
                    }
                    is LocalIntentMatch.SendSms -> {
                        val res = resolveSmsPreparation(directMatch.recipientQuery, directMatch.messageText)
                        geminiBrain.recordLocalTurn(text, res.detail)
                        appendZoyaReply(
                            reply = res.detail,
                            badge = ActionBadge(res.actionLabel, res.success),
                            isError = !res.success,
                            openMicAfterReply = _uiState.value.pendingInteraction != null,
                            resumeWakeAfter = _uiState.value.pendingInteraction == null
                        )
                        return@launch
                    }
                }
            }

            // 2. General conversation & nuanced tool commands via GeminiConfig (Gemini 3.5 Flash-Lite)
            val apiKey = keyManager.getApiKey().orEmpty()
            val langLabel = _uiState.value.selectedLanguage.displayLabel
            when (val aiResult = geminiBrain.askZoya(text, apiKey, brainBridge, preferredLanguage = langLabel)) {
                is GeminiResult.Success -> {
                    val lowerReply = aiResult.replyText.lowercase()
                    val replyMood = if (lowerReply.contains("कोई बात नहीं") || lowerReply.contains("samajh sakti") || lowerReply.contains("care")) {
                        ZoyaMood.CARING
                    } else ZoyaMood.HAPPY
                    _uiState.update {
                        it.copy(
                            mood = replyMood,
                            connectionState = if (it.isNetworkConnected) ConnectionState.READY else ConnectionState.OFFLINE,
                            lastConnectionError = null
                        )
                    }
                    appendZoyaReply(
                        reply = aiResult.replyText,
                        badge = aiResult.actionBadge,
                        isError = false,
                        openMicAfterReply = aiResult.expectsFollowUpMic || _uiState.value.pendingInteraction != null || _uiState.value.continuousListeningMode,
                        resumeWakeAfter = !aiResult.expectsFollowUpMic && _uiState.value.pendingInteraction == null && !_uiState.value.continuousListeningMode
                    )
                }
                is GeminiResult.Error -> {
                    val connErr = when {
                        !_uiState.value.isNetworkConnected -> ConnectionState.OFFLINE
                        aiResult.isRateLimited -> ConnectionState.RATE_LIMITED
                        aiResult.isAuthError -> if (_uiState.value.hasApiKey) ConnectionState.AUTH_ERROR else ConnectionState.NO_API_KEY
                        else -> ConnectionState.ERROR
                    }
                    _uiState.update {
                        it.copy(
                            connectionState = connErr,
                            lastConnectionError = aiResult.userMessage
                        )
                    }
                    appendZoyaReply(
                        reply = aiResult.userMessage,
                        badge = null,
                        isError = true,
                        resumeWakeAfter = true
                    )
                }
            }
        }
    }

    private suspend fun resolveCallPreparation(contactQuery: String): DeviceActionResult {
        return when (val search = contactRepository.findMatchingContacts(contactQuery)) {
            is ContactSearchResult.PermissionRequired -> {
                _uiState.update { it.copy(needsContactsPermissionPrompt = true) }
                DeviceActionResult(
                    success = false,
                    actionLabel = "Contacts Permission Needed",
                    detail = "Rehan Boss, '$contactQuery' ko contacts mein dhoondhne ke liye Contacts permission allow kijiye."
                )
            }
            is ContactSearchResult.NotFound -> {
                DeviceActionResult(
                    success = false,
                    actionLabel = "Contact Not Found",
                    detail = "Sorry Rehan Boss, aapke contacts mein '$contactQuery' naam ka koi number nahi mila."
                )
            }
            is ContactSearchResult.SingleMatch -> {
                val c = search.contact
                _uiState.update { it.copy(pendingInteraction = PendingInteraction.ConfirmCall(c)) }
                DeviceActionResult(
                    success = true,
                    actionLabel = "Confirm Call: ${c.name}",
                    detail = "Rehan Boss, ${c.name} (${c.phoneNumber}) ko call laga doon? Haan ya Cancel boliye."
                )
            }
            is ContactSearchResult.MultipleMatches -> {
                val list = search.contacts
                _uiState.update { it.copy(pendingInteraction = PendingInteraction.PickContactForCall(contactQuery, list)) }
                val spokenNames = list.take(3).mapIndexed { i, c -> "${i + 1}: ${c.name}" }.joinToString(", ")
                DeviceActionResult(
                    success = true,
                    actionLabel = "Multiple Contacts Found",
                    detail = "Rehan Boss, '$contactQuery' ke ${list.size} contacts mile hain — $spokenNames. Kis ko call karoon?"
                )
            }
        }
    }

    private suspend fun resolveSmsPreparation(recipientQuery: String, messageText: String?): DeviceActionResult {
        return when (val search = contactRepository.findMatchingContacts(recipientQuery)) {
            is ContactSearchResult.PermissionRequired -> {
                _uiState.update { it.copy(needsContactsPermissionPrompt = true) }
                DeviceActionResult(
                    success = false,
                    actionLabel = "Contacts Permission Needed",
                    detail = "Rehan Boss, '$recipientQuery' ko contacts mein dhoondhne ke liye Contacts permission allow kijiye."
                )
            }
            is ContactSearchResult.NotFound -> {
                DeviceActionResult(
                    success = false,
                    actionLabel = "Contact Not Found",
                    detail = "Sorry Rehan Boss, aapke contacts mein '$recipientQuery' naam ka koi contact nahi mila."
                )
            }
            is ContactSearchResult.SingleMatch -> {
                val c = search.contact
                if (messageText.isNullOrBlank()) {
                    _uiState.update { it.copy(pendingInteraction = PendingInteraction.AwaitingSmsBody(c)) }
                    DeviceActionResult(
                        success = true,
                        actionLabel = "SMS Recipient: ${c.name}",
                        detail = "जी Rehan Boss, ${c.name} mil gaye. Unhe kya message bhejna hai?"
                    )
                } else {
                    _uiState.update { it.copy(pendingInteraction = PendingInteraction.ConfirmSms(c, messageText)) }
                    DeviceActionResult(
                        success = true,
                        actionLabel = "Confirm SMS: ${c.name}",
                        detail = "Rehan Boss, ${c.name} ko yeh message bhej doon: \"$messageText\"? Confirm ya Cancel boliye."
                    )
                }
            }
            is ContactSearchResult.MultipleMatches -> {
                val list = search.contacts
                _uiState.update {
                    it.copy(pendingInteraction = PendingInteraction.PickContactForSms(recipientQuery, messageText, list))
                }
                val spokenNames = list.take(3).mapIndexed { i, c -> "${i + 1}: ${c.name}" }.joinToString(", ")
                DeviceActionResult(
                    success = true,
                    actionLabel = "Multiple Contacts Found",
                    detail = "Rehan Boss, '$recipientQuery' ke ${list.size} contacts mile hain — $spokenNames. Kis ko message bhejna hai?"
                )
            }
        }
    }

    private suspend fun handlePendingVoiceOrTextResponse(
        userText: String,
        pending: PendingInteraction
    ): Boolean {
        val confirm = LocalCommandMatcher.matchConfirmation(userText)
        return when (pending) {
            is PendingInteraction.ConfirmCall -> {
                when (confirm) {
                    true -> {
                        confirmPendingAction()
                        true
                    }
                    false -> {
                        cancelPendingAction()
                        true
                    }
                    null -> false // User asked something else; proceed normally
                }
            }
            is PendingInteraction.ConfirmSms -> {
                when (confirm) {
                    true -> {
                        confirmPendingAction()
                        true
                    }
                    false -> {
                        cancelPendingAction()
                        true
                    }
                    null -> false
                }
            }
            is PendingInteraction.AwaitingSmsBody -> {
                if (confirm == false) {
                    cancelPendingAction()
                } else {
                    val msgBody = userText.trim()
                    _uiState.update {
                        it.copy(pendingInteraction = PendingInteraction.ConfirmSms(pending.contact, msgBody))
                    }
                    val reply = "Rehan Boss, ${pending.contact.name} ko yeh message bhej doon: \"$msgBody\"?"
                    geminiBrain.recordLocalTurn(userText, reply)
                    appendZoyaReply(
                        reply = reply,
                        badge = ActionBadge("Preview Ready", true),
                        isError = false,
                        openMicAfterReply = true,
                        resumeWakeAfter = false
                    )
                }
                true
            }
            is PendingInteraction.PickContactForCall -> {
                if (confirm == false) {
                    cancelPendingAction()
                    return true
                }
                val idx = LocalCommandMatcher.matchContactChoiceIndex(userText, pending.candidates)
                if (idx != null) {
                    selectPendingContact(pending.candidates[idx])
                    return true
                }
                false
            }
            is PendingInteraction.PickContactForSms -> {
                if (confirm == false) {
                    cancelPendingAction()
                    return true
                }
                val idx = LocalCommandMatcher.matchContactChoiceIndex(userText, pending.candidates)
                if (idx != null) {
                    selectPendingContact(pending.candidates[idx])
                    return true
                }
                false
            }
        }
    }

    fun selectPendingContact(contact: ContactCandidate) {
        val pending = _uiState.value.pendingInteraction ?: return
        when (pending) {
            is PendingInteraction.PickContactForCall -> {
                _uiState.update { it.copy(pendingInteraction = PendingInteraction.ConfirmCall(contact)) }
                val reply = "Rehan Boss, ${contact.name} (${contact.phoneNumber}) ko call laga doon?"
                appendZoyaReply(
                    reply = reply,
                    badge = ActionBadge("Confirm Call: ${contact.name}", true),
                    isError = false,
                    openMicAfterReply = true,
                    resumeWakeAfter = false
                )
            }
            is PendingInteraction.PickContactForSms -> {
                if (pending.messageText.isNullOrBlank()) {
                    _uiState.update { it.copy(pendingInteraction = PendingInteraction.AwaitingSmsBody(contact)) }
                    val reply = "जी Rehan Boss, ${contact.name} ko kya message bhejna hai?"
                    appendZoyaReply(
                        reply = reply,
                        badge = ActionBadge("Recipient: ${contact.name}", true),
                        isError = false,
                        openMicAfterReply = true,
                        resumeWakeAfter = false
                    )
                } else {
                    _uiState.update {
                        it.copy(pendingInteraction = PendingInteraction.ConfirmSms(contact, pending.messageText))
                    }
                    val reply = "Rehan Boss, ${contact.name} ko yeh message bhej doon: \"${pending.messageText}\"?"
                    appendZoyaReply(
                        reply = reply,
                        badge = ActionBadge("Confirm SMS: ${contact.name}", true),
                        isError = false,
                        openMicAfterReply = true,
                        resumeWakeAfter = false
                    )
                }
            }
            else -> Unit
        }
    }

    fun confirmPendingAction() {
        val pending = _uiState.value.pendingInteraction ?: return
        _uiState.update { it.copy(pendingInteraction = null, status = AssistantStatus.THINKING) }

        scope.launch {
            when (pending) {
                is PendingInteraction.ConfirmCall -> {
                    val result = actionController.placePhoneCall(pending.contact)
                    geminiBrain.recordLocalTurn("Confirm call to ${pending.contact.name}", result.detail)
                    appendZoyaReply(
                        reply = result.detail,
                        badge = ActionBadge(result.actionLabel, result.success),
                        isError = !result.success,
                        resumeWakeAfter = true
                    )
                }
                is PendingInteraction.ConfirmSms -> {
                    val result = actionController.sendRealSms(pending.contact, pending.messageText)
                    geminiBrain.recordLocalTurn("Confirm SMS to ${pending.contact.name}", result.detail)
                    appendZoyaReply(
                        reply = result.detail,
                        badge = ActionBadge(result.actionLabel, result.success),
                        isError = !result.success,
                        resumeWakeAfter = true
                    )
                }
                else -> {
                    _uiState.update { it.copy(status = AssistantStatus.IDLE) }
                }
            }
        }
    }

    fun cancelPendingAction() {
        _uiState.update { it.copy(pendingInteraction = null) }
        val reply = "Theek hai Rehan Boss, cancel kar diya."
        geminiBrain.recordLocalTurn("Cancel", reply)
        appendZoyaReply(
            reply = reply,
            badge = ActionBadge("Cancelled", true),
            isError = false,
            resumeWakeAfter = true
        )
    }

    fun dismissContactsPrompt() {
        _uiState.update { it.copy(needsContactsPermissionPrompt = false) }
    }

    private fun appendZoyaReply(
        reply: String,
        badge: ActionBadge?,
        isError: Boolean,
        openMicAfterReply: Boolean = false,
        resumeWakeAfter: Boolean
    ) {
        val zoyaMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            sender = MessageSender.ZOYA,
            text = reply,
            actionBadge = badge,
            isError = isError
        )
        _uiState.update {
            it.copy(
                latestZoyaReply = reply,
                messages = it.messages + zoyaMsg,
                status = if (isError) AssistantStatus.ERROR else AssistantStatus.SPEAKING,
                statusBannerError = if (isError) reply else null
            )
        }
        voiceEngine.engine.speak(reply) {
            mainHandler.post {
                _uiState.update {
                    if (it.status == AssistantStatus.SPEAKING) it.copy(status = AssistantStatus.IDLE) else it
                }
                if (openMicAfterReply && _uiState.value.micPermissionGranted) {
                    startManualListening()
                } else if (resumeWakeAfter) {
                    onResumeWakeWordListener?.invoke()
                }
            }
        }
    }

    fun saveApiKey(rawKey: String) {
        scope.launch {
            keyManager.saveApiKey(rawKey)
            val masked = keyManager.getMaskedApiKey()
            _uiState.update {
                it.copy(
                    hasApiKey = rawKey.trim().isNotEmpty(),
                    maskedApiKey = masked,
                    keyTestResult = if (rawKey.trim().isNotEmpty()) {
                        KeyTestResult.Success("API key encrypted & saved securely!")
                    } else null,
                    statusBannerError = null
                )
            }
        }
    }

    fun clearApiKey() {
        scope.launch {
            keyManager.clearApiKey()
            _uiState.update {
                it.copy(
                    hasApiKey = false,
                    maskedApiKey = "",
                    keyTestResult = null
                )
            }
        }
    }

    fun testApiKey(candidateKey: String?) {
        scope.launch {
            _uiState.update { it.copy(isTestingKey = true, keyTestResult = null) }
            val keyToUse = candidateKey?.trim()?.takeIf { it.isNotEmpty() } ?: keyManager.getApiKey().orEmpty()
            val result = geminiBrain.testApiKey(keyToUse)
            _uiState.update {
                it.copy(
                    isTestingKey = false,
                    keyTestResult = result.fold(
                        onSuccess = { msg -> KeyTestResult.Success(msg) },
                        onFailure = { err -> KeyTestResult.Failure(err.message ?: "Verification failed") }
                    )
                )
            }
        }
    }

    fun selectVoice(voiceName: String) {
        scope.launch {
            keyManager.setSelectedVoiceName(voiceName)
            voiceEngine.engine.lockSpecificVoice(voiceName)
        }
    }

    fun applyVoicePreset(preset: VoiceStylePreset) {
        scope.launch {
            keyManager.setVoiceStylePreset(preset.id)
            keyManager.setVoicePitch(preset.pitch)
            keyManager.setVoiceRate(preset.rate)
            _uiState.update {
                it.copy(
                    activeVoicePreset = preset,
                    voicePitch = preset.pitch,
                    voiceRate = preset.rate
                )
            }
            voiceEngine.engine.applyPreferences(null, preset.pitch, preset.rate)
        }
    }

    fun refreshVoiceLock() {
        voiceEngine.engine.refreshVoiceLock()
    }

    fun resetVoiceLockToBestFemale() {
        scope.launch {
            keyManager.clearSelectedVoiceName()
            val newlyLocked = voiceEngine.engine.resetToBestIndianFemaleVoice()
            if (!newlyLocked.isNullOrBlank()) {
                keyManager.setSelectedVoiceName(newlyLocked)
            }
        }
    }

    fun updateVoicePitch(pitch: Float) {
        scope.launch { keyManager.setVoicePitch(pitch) }
    }

    fun updateVoiceRate(rate: Float) {
        scope.launch { keyManager.setVoiceRate(rate) }
    }

    fun testZoyaVoice() {
        voiceEngine.engine.speak("जी Rehan Boss! बस आपकी मदद के लिए तैयार हूँ। बताइए आज दिन कैसा रहा?")
    }

    fun openSystemTtsSettings() {
        voiceEngine.engine.openSystemTtsSettings()
    }

    fun selectLanguage(language: ZoyaLanguage) {
        scope.launch {
            keyManager.setSelectedLanguage(language.code)
            _uiState.update { it.copy(selectedLanguage = language) }
        }
    }

    fun setDarkThemeEnabled(enabled: Boolean) {
        scope.launch {
            keyManager.setDarkThemeEnabled(enabled)
            _uiState.update { it.copy(darkThemeEnabled = enabled) }
        }
    }

    fun openAppDirectly(appName: String): DeviceActionResult {
        val res = actionController.openApp(appName)
        if (!res.success) {
            _uiState.update { it.copy(statusBannerError = res.detail) }
        }
        return res
    }

    fun openYouTubeOrSearch(query: String? = null): DeviceActionResult {
        val clean = query?.trim().orEmpty()
        val res = if (clean.isBlank()) {
            actionController.openApp("youtube")
        } else {
            actionController.playMusic(clean, "youtube")
        }
        _uiState.update {
            it.copy(
                lastMusicStatus = res.detail,
                statusBannerError = if (!res.success) res.detail else null
            )
        }
        return res
    }

    fun searchMusic(query: String, appPreference: String?): DeviceActionResult {
        val res = actionController.playMusic(query, appPreference)
        _uiState.update {
            it.copy(
                lastMusicStatus = res.detail,
                statusBannerError = if (!res.success) res.detail else null
            )
        }
        return res
    }

    fun controlMedia(action: MediaControlAction): DeviceActionResult {
        val res = actionController.controlMusic(action)
        _uiState.update { it.copy(lastMusicStatus = res.detail) }
        return res
    }

    fun searchContactsForSource(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(contactSearchResults = emptyList(), contactSearchMessage = null) }
            return
        }
        scope.launch {
            when (val res = contactRepository.findMatchingContacts(trimmed)) {
                is ContactSearchResult.PermissionRequired -> {
                    _uiState.update {
                        it.copy(
                            contactSearchResults = emptyList(),
                            contactSearchMessage = "Contacts permission required.",
                            needsContactsPermissionPrompt = true
                        )
                    }
                }
                is ContactSearchResult.NotFound -> {
                    _uiState.update {
                        it.copy(
                            contactSearchResults = emptyList(),
                            contactSearchMessage = "No contact found matching '$trimmed'."
                        )
                    }
                }
                is ContactSearchResult.SingleMatch -> {
                    _uiState.update {
                        it.copy(
                            contactSearchResults = listOf(res.contact),
                            contactSearchMessage = "1 matching contact found."
                        )
                    }
                }
                is ContactSearchResult.MultipleMatches -> {
                    _uiState.update {
                        it.copy(
                            contactSearchResults = res.contacts,
                            contactSearchMessage = "${res.contacts.size} matching contacts found."
                        )
                    }
                }
            }
        }
    }

    fun promptCallForContact(contact: ContactCandidate) {
        _uiState.update { it.copy(pendingInteraction = PendingInteraction.ConfirmCall(contact)) }
    }

    fun promptSmsForContact(contact: ContactCandidate, message: String) {
        val body = message.trim()
        _uiState.update {
            it.copy(
                pendingInteraction = if (body.isBlank()) {
                    PendingInteraction.AwaitingSmsBody(contact)
                } else {
                    PendingInteraction.ConfirmSms(contact, body)
                }
            )
        }
    }

    fun saveAndCheckGithubCicd(repoPath: String, optionalToken: String?) {
        scope.launch {
            val cleanRepo = repoPath.trim()
            keyManager.setGithubRepo(cleanRepo)
            if (!optionalToken.isNullOrBlank()) {
                keyManager.saveGithubToken(optionalToken)
            }
            refreshGithubCicd()
        }
    }

    fun clearGithubToken() {
        scope.launch {
            keyManager.clearGithubToken()
            _uiState.update { it.copy(hasGithubToken = false) }
        }
    }

    fun refreshGithubCicd() {
        scope.launch {
            val repo = _uiState.value.githubRepo.ifBlank { keyManager.githubRepoFlow.first() }
            if (repo.isBlank()) {
                _uiState.update { it.copy(cicdError = "Enter your GitHub repo (owner/repo) to check real CI/CD status.") }
                return@launch
            }
            _uiState.update { it.copy(isCheckingCicd = true, cicdError = null) }
            val token = keyManager.getGithubToken()
            val result = cicdRepository.fetchWorkflowRuns(repo, token)
            _uiState.update { state ->
                result.fold(
                    onSuccess = { runs ->
                        state.copy(isCheckingCicd = false, cicdRuns = runs, cicdError = null)
                    },
                    onFailure = { err ->
                        state.copy(isCheckingCicd = false, cicdError = err.message ?: "Failed to load workflows")
                    }
                )
            }
        }
    }

    fun clearChatSession() {
        _uiState.update { it.copy(pendingInteraction = null) }
        geminiBrain.clearSession()
        seedWelcomeMessage()
    }

    fun dismissBannerError() {
        _uiState.update {
            it.copy(
                statusBannerError = null,
                lastConnectionError = null,
                connectionState = when {
                    !it.isNetworkConnected -> ConnectionState.OFFLINE
                    !it.hasApiKey -> ConnectionState.NO_API_KEY
                    else -> ConnectionState.READY
                },
                status = if (it.status == AssistantStatus.ERROR) AssistantStatus.IDLE else it.status
            )
        }
    }

    private fun destroyActiveRecognizer() {
        runCatching {
            activeSpeechRecognizer?.cancel()
            activeSpeechRecognizer?.destroy()
        }
        activeSpeechRecognizer = null
    }
}

class ZoyaVoiceEngineBridge(context: Context) {
    val engine = com.example.voice.ZoyaVoiceEngine(context)
}
