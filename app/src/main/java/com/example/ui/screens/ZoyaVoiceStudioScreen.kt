package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsVoice
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.VoiceStylePreset
import com.example.model.ZoyaUiState
import com.example.ui.theme.CosmicDeep
import com.example.ui.theme.CosmicSurfaceGlass
import com.example.ui.theme.OutlineGlow
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.ZoyaCyan
import com.example.ui.theme.ZoyaRose
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ZoyaVoiceStudioScreen(
    uiState: ZoyaUiState,
    onSelectVoice: (String) -> Unit,
    onSelectVoicePreset: (VoiceStylePreset) -> Unit,
    onRefreshVoiceLock: () -> Unit,
    onResetVoiceLock: () -> Unit,
    onPitchChange: (Float) -> Unit,
    onRateChange: (Float) -> Unit,
    onSpeakSample: (String) -> Unit,
    onOpenSystemTts: () -> Unit,
    onStartWakeWord: () -> Unit,
    onPauseResumeWakeWord: () -> Unit,
    onStopWakeWord: () -> Unit,
    modifier: Modifier = Modifier
) {
    val samplePhrases = listOf(
        "Hello Zoya Reply" to "जी Rehan Boss! 💗",
        "Ready to Help" to "बस Rehan Boss, आपकी मदद के लिए तैयार हूँ!",
        "Searching Song" to "जी Rehan Boss! अभी गाना खोजती हूँ।",
        "Caring Support" to "कोई बात नहीं Rehan Boss, बताइए आज क्या हुआ?"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(CosmicDeep, Color(0xFF1A0933), CosmicDeep))),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = ZoyaRose)
                Text("ZOYA Voice Studio", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }

            // Voice Lock Status Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                imageVector = if (uiState.isVoiceLockBroken) Icons.Default.LockOpen else Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (uiState.isVoiceLockBroken) MaterialTheme.colorScheme.error else SuccessMint,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (uiState.isVoiceLockBroken) "Voice Unavailable" else "Voice Strictly Locked",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (uiState.isVoiceLockBroken) MaterialTheme.colorScheme.error else SuccessMint
                            )
                        }
                        Surface(shape = RoundedCornerShape(50), color = ZoyaCyan.copy(alpha = 0.16f)) {
                            Text(
                                text = uiState.ttsEngineLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = ZoyaCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = uiState.lockedVoice?.let { "${it.displayLabel} • ${it.qualityLabel}\nID: ${it.name}" }
                            ?: "No voice locked (${uiState.missingLockedVoiceName ?: "Initializing..."})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )

                    uiState.ttsError?.let { err ->
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                                if (uiState.isVoiceLockBroken) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = onRefreshVoiceLock, modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.size(4.dp))
                                            Text("Retry")
                                        }
                                        Button(
                                            onClick = onResetVoiceLock,
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = ZoyaRose)
                                        ) {
                                            Text("Re-lock Best")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(onClick = onOpenSystemTts, modifier = Modifier.fillMaxWidth().testTag("studio_system_tts_button")) {
                        Icon(Icons.Default.SettingsVoice, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Open Android TTS Settings")
                    }
                }
            }

            // Tone Presets + Modulation Sliders
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Voice Personality Presets", style = MaterialTheme.typography.titleMedium, color = ZoyaRose)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        VoiceStylePreset.entries.forEach { preset ->
                            val selected = uiState.activeVoicePreset == preset &&
                                abs(uiState.voicePitch - preset.pitch) < 0.015f &&
                                abs(uiState.voiceRate - preset.rate) < 0.015f
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectVoicePreset(preset) },
                                label = { Text(preset.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ZoyaRose.copy(alpha = 0.25f),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    Text("Pitch: ${(uiState.voicePitch * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = uiState.voicePitch,
                        onValueChange = onPitchChange,
                        valueRange = 0.8f..1.3f,
                        colors = SliderDefaults.colors(thumbColor = ZoyaRose, activeTrackColor = ZoyaRose)
                    )

                    Text("Speaking Speed: ${(uiState.voiceRate * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = uiState.voiceRate,
                        onValueChange = onRateChange,
                        valueRange = 0.75f..1.25f,
                        colors = SliderDefaults.colors(thumbColor = ZoyaCyan, activeTrackColor = ZoyaCyan)
                    )
                }
            }

            // Sample Phrase Tester
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Test Locked Voice Responses", style = MaterialTheme.typography.titleMedium, color = ZoyaCyan)
                    samplePhrases.forEach { (title, phrase) ->
                        Surface(
                            onClick = { onSpeakSample(phrase) },
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0x66270F45),
                            border = BorderStroke(1.dp, ZoyaRose.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(title, style = MaterialTheme.typography.labelLarge, color = ZoyaRose)
                                    Text(phrase, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                }
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play $title", tint = ZoyaCyan)
                            }
                        }
                    }
                }
            }

            // Wake Word Always-ON Service Controls
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Background Wake-Word Service", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text("Status: ${uiState.wakeWordStateText}", style = MaterialTheme.typography.bodyMedium, color = ZoyaCyan)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!uiState.wakeWordServiceRunning) {
                            Button(
                                onClick = onStartWakeWord,
                                modifier = Modifier.fillMaxWidth().testTag("studio_start_wake_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = ZoyaRose)
                            ) {
                                Text("Turn ON Always-ON Listening")
                            }
                        } else {
                            OutlinedButton(onClick = onPauseResumeWakeWord, modifier = Modifier.weight(1f)) {
                                Text(if (uiState.wakeWordPaused) "Resume" else "Pause")
                            }
                            Button(
                                onClick = onStopWakeWord,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = ZoyaRose)
                            ) {
                                Text("Stop Service")
                            }
                        }
                    }
                }
            }

            // All Detected Indian Voices
            if (uiState.availableIndianVoices.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                    border = BorderStroke(1.dp, OutlineGlow)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Detected Indian TTS Voices", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        uiState.availableIndianVoices.forEach { voice ->
                            val selected = !uiState.isVoiceLockBroken && uiState.lockedVoice?.name == voice.name
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectVoice(voice.name) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("${voice.displayLabel} • ${voice.qualityLabel} (${voice.name})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ZoyaCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = ZoyaCyan
                                )
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
