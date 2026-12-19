package com.example.model

enum class AssistantStatus {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

enum class MessageSender {
    USER,
    ZOYA
}

enum class ZoyaMood(val label: String) {
    HAPPY("Happy Mood"),
    CARING("Caring Mood"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking")
}

enum class ZoyaLanguage(
    val code: String,
    val displayLabel: String,
    val speechLocaleTag: String
) {
    HINDI(code = "hi", displayLabel = "हिंदी", speechLocaleTag = "hi-IN"),
    HINGLISH(code = "hinglish", displayLabel = "Hinglish", speechLocaleTag = "en-IN"),
    ENGLISH_IN(code = "en-IN", displayLabel = "English", speechLocaleTag = "en-IN");

    companion object {
        fun fromCode(code: String?): ZoyaLanguage =
            entries.firstOrNull { it.code == code } ?: HINDI
    }
}

enum class ConnectionState(val label: String) {
    READY("Connected"),
    NO_API_KEY("API Key Needed"),
    OFFLINE("Offline"),
    RATE_LIMITED("Rate Limited"),
    AUTH_ERROR("Key Error"),
    ERROR("Connection Issue")
}

data class ActionBadge(
    val label: String,
    val succeeded: Boolean
)

data class ChatMessage(
    val id: String,
    val sender: MessageSender,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val actionBadge: ActionBadge? = null,
    val isError: Boolean = false
)

data class DeviceActionResult(
    val success: Boolean,
    val actionLabel: String,
    val detail: String
)

enum class MediaControlAction {
    PLAY,
    PAUSE,
    RESUME,
    NEXT,
    PREVIOUS
}

data class ContactCandidate(
    val name: String,
    val phoneNumber: String,
    val typeLabel: String = ""
)

sealed class PendingInteraction {
    data class ConfirmCall(val contact: ContactCandidate) : PendingInteraction()
    data class ConfirmSms(val contact: ContactCandidate, val messageText: String) : PendingInteraction()
    data class AwaitingSmsBody(val contact: ContactCandidate) : PendingInteraction()
    data class PickContactForCall(
        val query: String,
        val candidates: List<ContactCandidate>
    ) : PendingInteraction()
    data class PickContactForSms(
        val query: String,
        val messageText: String?,
        val candidates: List<ContactCandidate>
    ) : PendingInteraction()
}

enum class VoiceStylePreset(
    val id: String,
    val label: String,
    val pitch: Float,
    val rate: Float
) {
    SWEET_CARING(
        id = "sweet_caring",
        label = "Sweet & Caring",
        pitch = 1.08f,
        rate = 0.95f
    ),
    SOFT_GENTLE(
        id = "soft_gentle",
        label = "Soft & Gentle",
        pitch = 1.03f,
        rate = 0.90f
    ),
    PLAYFUL_CHEERFUL(
        id = "playful_cheerful",
        label = "Playful & Cheerful",
        pitch = 1.13f,
        rate = 1.00f
    );

    companion object {
        fun fromId(id: String?): VoiceStylePreset =
            entries.firstOrNull { it.id == id } ?: SWEET_CARING
    }
}

data class VoiceOption(
    val name: String,
    val localeTag: String,
    val displayLabel: String,
    val isNetwork: Boolean,
    val isFemale: Boolean = false,
    val isNeural: Boolean = false,
    val qualityLabel: String = "Standard"
)

data class InstalledAppStatus(
    val appName: String,
    val packageName: String,
    val isInstalled: Boolean
)

data class CicdWorkflowRun(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String?,
    val branch: String,
    val htmlUrl: String,
    val updatedAt: String,
    val artifactDownloadUrl: String? = null,
    val artifactName: String? = null
)

data class ApkBuildInfo(
    val appName: String,
    val applicationId: String,
    val versionName: String,
    val versionCode: Int,
    val buildType: String,
    val isDebuggable: Boolean,
    val minSdk: Int,
    val targetSdk: Int
)

data class ZoyaUiState(
    val status: AssistantStatus = AssistantStatus.IDLE,
    val mood: ZoyaMood = ZoyaMood.HAPPY,
    val selectedLanguage: ZoyaLanguage = ZoyaLanguage.HINDI,
    val darkThemeEnabled: Boolean = true,
    val isNetworkConnected: Boolean = true,
    val connectionState: ConnectionState = ConnectionState.READY,
    val lastConnectionError: String? = null,
    val continuousListeningMode: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val wakeWordServiceRunning: Boolean = false,
    val wakeWordPaused: Boolean = false,
    val wakeWordStateText: String = "Off",
    val partialTranscript: String = "",
    val latestZoyaReply: String = "जी Rehan Boss! 💗 बस आपकी मदद के लिए तैयार हूँ!",
    val messages: List<ChatMessage> = emptyList(),
    val hasApiKey: Boolean = false,
    val maskedApiKey: String = "",
    val keyTestResult: KeyTestResult? = null,
    val isTestingKey: Boolean = false,
    val lockedVoice: VoiceOption? = null,
    val isVoiceLockBroken: Boolean = false,
    val missingLockedVoiceName: String? = null,
    val activeVoicePreset: VoiceStylePreset = VoiceStylePreset.SWEET_CARING,
    val availableIndianVoices: List<VoiceOption> = emptyList(),
    val ttsReady: Boolean = false,
    val ttsError: String? = null,
    val ttsEngineLabel: String = "Android TTS",
    val voicePitch: Float = VoiceStylePreset.SWEET_CARING.pitch,
    val voiceRate: Float = VoiceStylePreset.SWEET_CARING.rate,
    val micPermissionGranted: Boolean = false,
    val notificationPermissionGranted: Boolean = true,
    val contactsPermissionGranted: Boolean = false,
    val callPermissionGranted: Boolean = false,
    val smsPermissionGranted: Boolean = false,
    val installedApps: List<InstalledAppStatus> = emptyList(),
    val pendingInteraction: PendingInteraction? = null,
    val needsContactsPermissionPrompt: Boolean = false,
    val contactSearchResults: List<ContactCandidate> = emptyList(),
    val contactSearchMessage: String? = null,
    val statusBannerError: String? = null,
    val lastMusicStatus: String? = null,
    val githubRepo: String = "",
    val hasGithubToken: Boolean = false,
    val isCheckingCicd: Boolean = false,
    val cicdError: String? = null,
    val cicdRuns: List<CicdWorkflowRun> = emptyList(),
    val apkBuildInfo: ApkBuildInfo? = null
)

sealed class KeyTestResult {
    data class Success(val message: String) : KeyTestResult()
    data class Failure(val message: String) : KeyTestResult()
}
