package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SettingsVoice
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import com.example.R
import com.example.model.KeyTestResult
import com.example.model.VoiceStylePreset
import com.example.model.ZoyaLanguage
import com.example.model.ZoyaUiState
import com.example.ui.theme.CosmicDeep
import com.example.ui.theme.CosmicSurfaceElevated
import com.example.ui.theme.CosmicSurfaceGlass
import com.example.ui.theme.OutlineGlow
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.ZoyaCyan
import com.example.ui.theme.ZoyaRose
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ZoyaSettingsScreen(
    uiState: ZoyaUiState,
    onBack: () -> Unit,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onTestApiKey: (String?) -> Unit,
    onSelectVoice: (String) -> Unit,
    onSelectVoicePreset: (VoiceStylePreset) -> Unit,
    onRefreshVoiceLock: () -> Unit,
    onResetVoiceLock: () -> Unit,
    onSelectLanguage: (ZoyaLanguage) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onPitchChange: (Float) -> Unit,
    onRateChange: (Float) -> Unit,
    onTestVoice: () -> Unit,
    onOpenSystemTts: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onPauseResumeWakeWord: () -> Unit,
    onStopWakeWord: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRefreshApps: () -> Unit,
    modifier: Modifier = Modifier
) {
    var apiKeyInput by rememberSaveable { mutableStateOf("") }
    var showKey by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(CosmicDeep, Color(0xFF140D2B), CosmicDeep)
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                }
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // 0. Language & Theme Settings
            SettingsCard(
                title = "Language & Theme",
                icon = Icons.Default.Palette,
                accent = ZoyaRose
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Language, contentDescription = null, tint = ZoyaCyan, modifier = Modifier.size(16.dp))
                    Text("Assistant Language", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ZoyaLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = uiState.selectedLanguage == lang,
                            onClick = { onSelectLanguage(lang) },
                            modifier = Modifier.testTag("lang_chip_${lang.code}"),
                            label = { Text(lang.displayLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ZoyaCyan.copy(alpha = 0.24f),
                                selectedLabelColor = ZoyaCyan
                            )
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Neon Dark Theme", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (uiState.darkThemeEnabled) "Pink & purple neon dark mode" else "Soft light mode",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.darkThemeEnabled,
                        onCheckedChange = onToggleDarkTheme,
                        modifier = Modifier.testTag("theme_mode_switch"),
                        colors = SwitchDefaults.colors(checkedThumbColor = CosmicDeep, checkedTrackColor = ZoyaRose)
                    )
                }
            }

            // 1. Gemini Developer API Key Section
            SettingsCard(
                title = stringResource(R.string.api_key_section_title),
                icon = Icons.Default.Key,
                accent = ZoyaRose
            ) {
                Text(
                    text = "Model: ${com.example.ai.GeminiConfig.PRIMARY_MODEL_ID} (Developer API)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = if (uiState.hasApiKey) SuccessMint else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (uiState.hasApiKey) {
                            "${stringResource(R.string.api_key_saved_badge)} (${uiState.maskedApiKey})"
                        } else {
                            "No API key stored yet. Enter your Gemini API key below."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (uiState.hasApiKey) SuccessMint else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("api_key_input"),
                    label = { Text("Enter Gemini API Key") },
                    placeholder = { Text(stringResource(R.string.api_key_hint)) },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showKey) "Hide API Key" else "Show API Key"
                            )
                        }
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (apiKeyInput.isNotBlank()) {
                                onSaveApiKey(apiKeyInput)
                                apiKeyInput = ""
                            }
                        },
                        enabled = apiKeyInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_api_key_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ZoyaRose)
                    ) {
                        Text(stringResource(R.string.api_key_save))
                    }

                    OutlinedButton(
                        onClick = {
                            onTestApiKey(apiKeyInput.takeIf { it.isNotBlank() })
                        },
                        enabled = !uiState.isTestingKey && (apiKeyInput.isNotBlank() || uiState.hasApiKey),
                        modifier = Modifier.testTag("test_api_key_button")
                    ) {
                        if (uiState.isTestingKey) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Test Key")
                        }
                    }

                    if (uiState.hasApiKey) {
                        IconButton(
                            onClick = onClearApiKey,
                            modifier = Modifier.testTag("clear_api_key_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(R.string.api_key_clear),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                uiState.keyTestResult?.let { result ->
                    Spacer(modifier = Modifier.height(10.dp))
                    val isOk = result is KeyTestResult.Success
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isOk) ZoyaCyan.copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isOk) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = if (isOk) SuccessMint else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when (result) {
                                    is KeyTestResult.Success -> result.message
                                    is KeyTestResult.Failure -> result.message
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isOk) SuccessMint else MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // 2. Consistent Indian Female Voice Lock Section
            SettingsCard(
                title = stringResource(R.string.voice_section_title),
                icon = Icons.Default.VolumeUp,
                accent = ZoyaCyan
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (uiState.isVoiceLockBroken) Icons.Default.LockOpen else Icons.Default.Lock,
                            contentDescription = if (uiState.isVoiceLockBroken) "Voice Lock Broken" else "Voice Locked",
                            tint = if (uiState.isVoiceLockBroken) MaterialTheme.colorScheme.error else SuccessMint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (uiState.isVoiceLockBroken) {
                                "Voice Unavailable (Locked)"
                            } else {
                                "Strictly Locked"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (uiState.isVoiceLockBroken) MaterialTheme.colorScheme.error else SuccessMint
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ZoyaCyan.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = uiState.ttsEngineLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = ZoyaCyan,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (uiState.isVoiceLockBroken) {
                        "Missing Voice: ${uiState.missingLockedVoiceName ?: "Unknown"}"
                    } else {
                        "Active Voice: ${uiState.lockedVoice?.displayLabel ?: "Initializing TTS..."}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = if (uiState.isVoiceLockBroken) MaterialTheme.colorScheme.error else ZoyaCyan
                )
                uiState.lockedVoice?.let { voice ->
                    Text(
                        text = "${voice.name} • ${voice.qualityLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                uiState.ttsError?.let { err ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            if (uiState.isVoiceLockBroken) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onRefreshVoiceLock,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("retry_voice_lock_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Retry")
                                    }
                                    Button(
                                        onClick = onResetVoiceLock,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("reset_voice_lock_button"),
                                        colors = ButtonDefaults.buttonColors(containerColor = ZoyaRose)
                                    ) {
                                        Text("Re-lock Best")
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Voice Personality Tone:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VoiceStylePreset.entries.forEach { preset ->
                        val isSelected = uiState.activeVoicePreset == preset &&
                            kotlin.math.abs(uiState.voicePitch - preset.pitch) < 0.015f &&
                            kotlin.math.abs(uiState.voiceRate - preset.rate) < 0.015f
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectVoicePreset(preset) },
                            modifier = Modifier.testTag("voice_preset_${preset.id}"),
                            label = { Text(preset.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ZoyaRose.copy(alpha = 0.24f),
                                selectedLabelColor = ZoyaRose
                            )
                        )
                    }
                }

                if (uiState.availableIndianVoices.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Detected Indian Voices (tap to lock):",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.availableIndianVoices.forEach { voice ->
                            val selected = !uiState.isVoiceLockBroken && uiState.lockedVoice?.name == voice.name
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectVoice(voice.name) },
                                modifier = Modifier.fillMaxWidth(),
                                label = {
                                    Text("${voice.displayLabel} • ${voice.qualityLabel} (${voice.name})")
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ZoyaCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = ZoyaCyan
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Voice Pitch: ${(uiState.voicePitch * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = uiState.voicePitch,
                    onValueChange = onPitchChange,
                    valueRange = 0.8f..1.3f,
                    colors = SliderDefaults.colors(thumbColor = ZoyaRose, activeTrackColor = ZoyaRose)
                )

                Text(
                    text = "Speaking Speed: ${(uiState.voiceRate * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = uiState.voiceRate,
                    onValueChange = onRateChange,
                    valueRange = 0.75f..1.25f,
                    colors = SliderDefaults.colors(thumbColor = ZoyaCyan, activeTrackColor = ZoyaCyan)
                )

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onTestVoice,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("test_voice_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ZoyaCyan, contentColor = CosmicDeep)
                    ) {
                        Text("Test Zoya Voice")
                    }
                    OutlinedButton(
                        onClick = onOpenSystemTts,
                        modifier = Modifier.testTag("system_tts_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SettingsVoice,
                            contentDescription = "Open System TTS Settings",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // 3. Wake Word & Permissions Section
            SettingsCard(
                title = "Background Wake Word & Permissions",
                icon = Icons.Default.RecordVoiceOver,
                accent = ZoyaRose
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hands-free Wake Word Service",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.wake_word_phrases),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Status: ${uiState.wakeWordStateText}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.wakeWordServiceRunning) ZoyaCyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.wakeWordServiceRunning,
                        onCheckedChange = { onToggleWakeWord() },
                        modifier = Modifier.testTag("settings_wake_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CosmicDeep,
                            checkedTrackColor = ZoyaCyan
                        )
                    )
                }

                if (uiState.wakeWordServiceRunning) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPauseResumeWakeWord,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (uiState.wakeWordPaused) "Resume Listening" else "Pause Listening")
                        }
                        Button(
                            onClick = onStopWakeWord,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = ZoyaRose)
                        ) {
                            Text("Stop Listening")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                PermissionStatusRow(
                    label = "Microphone (RECORD_AUDIO)",
                    granted = uiState.micPermissionGranted
                )
                Spacer(modifier = Modifier.height(4.dp))
                PermissionStatusRow(
                    label = "Contacts (READ_CONTACTS)",
                    granted = uiState.contactsPermissionGranted
                )
                Spacer(modifier = Modifier.height(4.dp))
                PermissionStatusRow(
                    label = "Phone Calls (CALL_PHONE)",
                    granted = uiState.callPermissionGranted
                )
                Spacer(modifier = Modifier.height(4.dp))
                PermissionStatusRow(
                    label = "SMS Messaging (SEND_SMS)",
                    granted = uiState.smsPermissionGranted
                )
                Spacer(modifier = Modifier.height(4.dp))
                PermissionStatusRow(
                    label = "Notifications (POST_NOTIFICATIONS)",
                    granted = uiState.notificationPermissionGranted
                )

                val anyMissing = !uiState.micPermissionGranted ||
                    !uiState.contactsPermissionGranted ||
                    !uiState.callPermissionGranted ||
                    !uiState.smsPermissionGranted ||
                    !uiState.notificationPermissionGranted

                if (anyMissing) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onRequestPermissions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_request_permissions_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ZoyaRose)
                    ) {
                        Text("Grant Required Permissions")
                    }
                }
            }

            // 4. Real Installed Target Apps Diagnostics
            SettingsCard(
                title = "Installed Device App Control",
                icon = Icons.Default.Apps,
                accent = ZoyaCyan
            ) {
                uiState.installedApps.forEach { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = app.appName,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = if (app.isInstalled) "Installed" else "Not Installed",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (app.isInstalled) SuccessMint else MaterialTheme.colorScheme.error
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onRefreshApps,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Refresh Installed Apps")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PermissionStatusRow(label: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = if (granted) "Granted" else "Needed",
            style = MaterialTheme.typography.labelLarge,
            color = if (granted) SuccessMint else MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass.copy(alpha = 0.85f)),
        border = BorderStroke(1.dp, OutlineGlow)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}
