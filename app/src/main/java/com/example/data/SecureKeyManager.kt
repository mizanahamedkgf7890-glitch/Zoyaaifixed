package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.zoyaDataStore: DataStore<Preferences> by preferencesDataStore(name = "zoya_secure_prefs")

class SecureKeyManager(private val context: Context) {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "zoya_gemini_api_key_aes"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128

        private val ENCRYPTED_API_KEY = stringPreferencesKey("encrypted_gemini_api_key")
        private val ENCRYPTED_API_KEY_IV = stringPreferencesKey("encrypted_gemini_api_key_iv")
        private val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        private val SELECTED_VOICE_NAME = stringPreferencesKey("selected_voice_name")
        private val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        private val VOICE_RATE = floatPreferencesKey("voice_rate")
        private val VOICE_STYLE_PRESET = stringPreferencesKey("voice_style_preset")
        private val SELECTED_LANGUAGE = stringPreferencesKey("selected_language")
        private val DARK_THEME_ENABLED = booleanPreferencesKey("dark_theme_enabled")
        private val GITHUB_REPO = stringPreferencesKey("github_repo")
        private val ENCRYPTED_GH_TOKEN = stringPreferencesKey("encrypted_gh_token")
        private val ENCRYPTED_GH_TOKEN_IV = stringPreferencesKey("encrypted_gh_token_iv")
    }

    val hasApiKeyFlow: Flow<Boolean> = context.zoyaDataStore.data.map { prefs ->
        !prefs[ENCRYPTED_API_KEY].isNullOrBlank() && !prefs[ENCRYPTED_API_KEY_IV].isNullOrBlank()
    }

    val wakeWordEnabledFlow: Flow<Boolean> = context.zoyaDataStore.data.map { prefs ->
        prefs[WAKE_WORD_ENABLED] ?: false
    }

    val selectedVoiceNameFlow: Flow<String?> = context.zoyaDataStore.data.map { prefs ->
        prefs[SELECTED_VOICE_NAME]
    }

    val voicePitchFlow: Flow<Float> = context.zoyaDataStore.data.map { prefs ->
        prefs[VOICE_PITCH] ?: 1.08f
    }

    val voiceRateFlow: Flow<Float> = context.zoyaDataStore.data.map { prefs ->
        prefs[VOICE_RATE] ?: 0.95f
    }

    val voiceStylePresetFlow: Flow<String> = context.zoyaDataStore.data.map { prefs ->
        prefs[VOICE_STYLE_PRESET] ?: "sweet_caring"
    }

    val selectedLanguageFlow: Flow<String> = context.zoyaDataStore.data.map { prefs ->
        prefs[SELECTED_LANGUAGE] ?: "hi"
    }

    val darkThemeEnabledFlow: Flow<Boolean> = context.zoyaDataStore.data.map { prefs ->
        prefs[DARK_THEME_ENABLED] ?: true
    }

    val githubRepoFlow: Flow<String> = context.zoyaDataStore.data.map { prefs ->
        prefs[GITHUB_REPO] ?: ""
    }

    val hasGithubTokenFlow: Flow<Boolean> = context.zoyaDataStore.data.map { prefs ->
        !prefs[ENCRYPTED_GH_TOKEN].isNullOrBlank() && !prefs[ENCRYPTED_GH_TOKEN_IV].isNullOrBlank()
    }

    suspend fun saveApiKey(rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            clearApiKey()
            return
        }
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(trimmed.toByteArray(StandardCharsets.UTF_8))

        context.zoyaDataStore.edit { prefs ->
            prefs[ENCRYPTED_API_KEY] = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
            prefs[ENCRYPTED_API_KEY_IV] = Base64.encodeToString(iv, Base64.NO_WRAP)
        }
    }

    suspend fun getApiKey(): String? {
        val prefs = context.zoyaDataStore.data.first()
        val encodedCiphertext = prefs[ENCRYPTED_API_KEY] ?: return null
        val encodedIv = prefs[ENCRYPTED_API_KEY_IV] ?: return null
        return try {
            val secretKey = getOrCreateSecretKey()
            val iv = Base64.decode(encodedIv, Base64.NO_WRAP)
            val ciphertext = Base64.decode(encodedCiphertext, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH, iv))
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getMaskedApiKey(): String {
        val key = getApiKey() ?: return ""
        return if (key.length <= 8) {
            "••••${key.takeLast(2)}"
        } else {
            "${key.take(4)}••••••••${key.takeLast(4)}"
        }
    }

    suspend fun clearApiKey() {
        context.zoyaDataStore.edit { prefs ->
            prefs.remove(ENCRYPTED_API_KEY)
            prefs.remove(ENCRYPTED_API_KEY_IV)
        }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.zoyaDataStore.edit { prefs ->
            prefs[WAKE_WORD_ENABLED] = enabled
        }
    }

    suspend fun setSelectedVoiceName(voiceName: String) {
        context.zoyaDataStore.edit { prefs ->
            prefs[SELECTED_VOICE_NAME] = voiceName
        }
    }

    suspend fun clearSelectedVoiceName() {
        context.zoyaDataStore.edit { prefs ->
            prefs.remove(SELECTED_VOICE_NAME)
        }
    }

    suspend fun setVoicePitch(pitch: Float) {
        context.zoyaDataStore.edit { prefs ->
            prefs[VOICE_PITCH] = pitch.coerceIn(0.80f, 1.30f)
        }
    }

    suspend fun setVoiceRate(rate: Float) {
        context.zoyaDataStore.edit { prefs ->
            prefs[VOICE_RATE] = rate.coerceIn(0.75f, 1.25f)
        }
    }

    suspend fun setVoiceStylePreset(presetId: String) {
        context.zoyaDataStore.edit { prefs ->
            prefs[VOICE_STYLE_PRESET] = presetId
        }
    }

    suspend fun setSelectedLanguage(languageCode: String) {
        context.zoyaDataStore.edit { prefs ->
            prefs[SELECTED_LANGUAGE] = languageCode
        }
    }

    suspend fun setDarkThemeEnabled(enabled: Boolean) {
        context.zoyaDataStore.edit { prefs ->
            prefs[DARK_THEME_ENABLED] = enabled
        }
    }

    suspend fun setGithubRepo(repo: String) {
        context.zoyaDataStore.edit { prefs ->
            prefs[GITHUB_REPO] = repo.trim()
        }
    }

    suspend fun saveGithubToken(rawToken: String) {
        val trimmed = rawToken.trim()
        if (trimmed.isEmpty()) {
            clearGithubToken()
            return
        }
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(trimmed.toByteArray(StandardCharsets.UTF_8))

        context.zoyaDataStore.edit { prefs ->
            prefs[ENCRYPTED_GH_TOKEN] = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
            prefs[ENCRYPTED_GH_TOKEN_IV] = Base64.encodeToString(iv, Base64.NO_WRAP)
        }
    }

    suspend fun getGithubToken(): String? {
        val prefs = context.zoyaDataStore.data.first()
        val encodedCiphertext = prefs[ENCRYPTED_GH_TOKEN] ?: return null
        val encodedIv = prefs[ENCRYPTED_GH_TOKEN_IV] ?: return null
        return try {
            val secretKey = getOrCreateSecretKey()
            val iv = Base64.decode(encodedIv, Base64.NO_WRAP)
            val ciphertext = Base64.decode(encodedCiphertext, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH, iv))
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun clearGithubToken() {
        context.zoyaDataStore.edit { prefs ->
            prefs.remove(ENCRYPTED_GH_TOKEN)
            prefs.remove(ENCRYPTED_GH_TOKEN_IV)
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_PROVIDER
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
