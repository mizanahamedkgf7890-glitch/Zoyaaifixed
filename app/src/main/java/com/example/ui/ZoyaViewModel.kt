package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.ZoyaApplication
import com.example.model.ContactCandidate
import com.example.model.MediaControlAction
import com.example.model.VoiceStylePreset
import com.example.model.ZoyaLanguage
import com.example.model.ZoyaUiState
import kotlinx.coroutines.flow.StateFlow

class ZoyaViewModel(application: Application) : AndroidViewModel(application) {

    private val coordinator = (application as ZoyaApplication).coordinator
    val uiState: StateFlow<ZoyaUiState> = coordinator.uiState

    fun refreshPermissionsAndApps() = coordinator.refreshPermissionsAndApps()

    fun toggleManualMic() = coordinator.toggleManualMic()

    fun stopManualListening() = coordinator.stopManualListening()

    fun toggleContinuousListeningMode() = coordinator.toggleContinuousListeningMode()

    fun startWakeWordService() = coordinator.startWakeWordService()

    fun pauseWakeWordService() = coordinator.pauseWakeWordService()

    fun resumeWakeWordService() = coordinator.resumeWakeWordService()

    fun stopWakeWordService() = coordinator.stopWakeWordService()

    fun sendTextCommand(text: String) = coordinator.processUserUtterance(text, fromWakeWord = false)

    fun confirmPendingAction() = coordinator.confirmPendingAction()

    fun cancelPendingAction() = coordinator.cancelPendingAction()

    fun selectPendingContact(contact: ContactCandidate) = coordinator.selectPendingContact(contact)

    fun dismissContactsPrompt() = coordinator.dismissContactsPrompt()

    fun saveApiKey(rawKey: String) = coordinator.saveApiKey(rawKey)

    fun clearApiKey() = coordinator.clearApiKey()

    fun testApiKey(candidateKey: String? = null) = coordinator.testApiKey(candidateKey)

    fun selectVoice(voiceName: String) = coordinator.selectVoice(voiceName)

    fun applyVoicePreset(preset: VoiceStylePreset) = coordinator.applyVoicePreset(preset)

    fun refreshVoiceLock() = coordinator.refreshVoiceLock()

    fun resetVoiceLockToBestFemale() = coordinator.resetVoiceLockToBestFemale()

    fun updateVoicePitch(pitch: Float) = coordinator.updateVoicePitch(pitch)

    fun updateVoiceRate(rate: Float) = coordinator.updateVoiceRate(rate)

    fun testZoyaVoice() = coordinator.testZoyaVoice()

    fun speakSamplePhrase(phrase: String) = coordinator.voiceEngine.engine.speak(phrase)

    fun openSystemTtsSettings() = coordinator.openSystemTtsSettings()

    fun selectLanguage(language: ZoyaLanguage) = coordinator.selectLanguage(language)

    fun setDarkThemeEnabled(enabled: Boolean) = coordinator.setDarkThemeEnabled(enabled)

    fun openAppDirectly(appName: String) = coordinator.openAppDirectly(appName)

    fun openYouTubeOrSearch(query: String? = null) = coordinator.openYouTubeOrSearch(query)

    fun searchMusic(query: String, appPreference: String? = null) = coordinator.searchMusic(query, appPreference)

    fun controlMedia(action: MediaControlAction) = coordinator.controlMedia(action)

    fun searchContactsForSource(query: String) = coordinator.searchContactsForSource(query)

    fun promptCallForContact(contact: ContactCandidate) = coordinator.promptCallForContact(contact)

    fun promptSmsForContact(contact: ContactCandidate, message: String) = coordinator.promptSmsForContact(contact, message)

    fun saveAndCheckGithubCicd(repoPath: String, optionalToken: String?) =
        coordinator.saveAndCheckGithubCicd(repoPath, optionalToken)

    fun clearGithubToken() = coordinator.clearGithubToken()

    fun refreshGithubCicd() = coordinator.refreshGithubCicd()

    fun clearChatSession() = coordinator.clearChatSession()

    fun dismissBannerError() = coordinator.dismissBannerError()
}
