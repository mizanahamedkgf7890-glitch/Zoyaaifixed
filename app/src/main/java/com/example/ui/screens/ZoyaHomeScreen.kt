package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AssistantStatus
import com.example.model.ConnectionState
import com.example.model.ContactCandidate
import com.example.model.PendingInteraction
import com.example.model.ZoyaLanguage
import com.example.model.ZoyaMood
import com.example.model.ZoyaUiState
import com.example.ui.components.ZoyaFullScreenStage
import com.example.ui.components.ZoyaTopNavBar
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.ZoyaCyan
import com.example.ui.theme.ZoyaRose

@Composable
fun ZoyaHomeScreen(
    currentRoute: String,
    uiState: ZoyaUiState,
    onSelectTopTab: (String) -> Unit,
    onMicClick: () -> Unit,
    onStopListening: () -> Unit,
    onToggleContinuousListening: () -> Unit,
    onStartWakeWord: () -> Unit,
    onPauseResumeWakeWord: () -> Unit,
    onStopWakeWord: () -> Unit,
    onCycleLanguage: () -> Unit,
    onConfirmCall: () -> Unit,
    onConfirmSms: () -> Unit,
    onCancelPending: () -> Unit,
    onSelectPendingContact: (ContactCandidate) -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenMusic: () -> Unit,
    onOpenYouTube: (String?) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isListening = uiState.status == AssistantStatus.LISTENING
    val isSpeaking = uiState.status == AssistantStatus.SPEAKING
    val isThinking = uiState.status == AssistantStatus.THINKING
    val isWakeListening = uiState.wakeWordServiceRunning && !uiState.wakeWordPaused

    var showYouTubeDialog by rememberSaveable { mutableStateOf(false) }
    var youtubeQuery by rememberSaveable { mutableStateOf("") }

    val neonGlassFill = Color(0xB316062B)
    val neonBorderBrush = Brush.horizontalGradient(
        listOf(ZoyaRose.copy(alpha = 0.85f), ZoyaCyan.copy(alpha = 0.85f))
    )

    val liveMoodLabel = when {
        isListening -> ZoyaMood.LISTENING.label
        isThinking -> ZoyaMood.THINKING.label
        isSpeaking -> ZoyaMood.SPEAKING.label
        else -> uiState.mood.label
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Exact Full-Screen ZOYA Anime Portrait with subtle blinking
        ZoyaFullScreenStage(
            status = uiState.status,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top Navigation Bar + Status Area
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ZoyaTopNavBar(
                currentRoute = currentRoute,
                onSelectRoute = onSelectTopTab,
                overlayMode = true
            )

            // Status Area: Mood | Language | Connection | Mic Always-ON toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusChip(
                    icon = Icons.Default.Mood,
                    label = liveMoodLabel,
                    accent = ZoyaRose,
                    fill = neonGlassFill,
                    testTag = "status_mood_chip"
                )

                StatusChip(
                    icon = Icons.Default.Language,
                    label = uiState.selectedLanguage.displayLabel,
                    accent = ZoyaCyan,
                    fill = neonGlassFill,
                    onClick = onCycleLanguage,
                    testTag = "status_language_chip"
                )

                val connHealthy = uiState.connectionState == ConnectionState.READY && uiState.isNetworkConnected
                val connColor = when (uiState.connectionState) {
                    ConnectionState.READY -> SuccessMint
                    ConnectionState.NO_API_KEY -> ZoyaCyan
                    else -> Color(0xFFFF728A)
                }
                StatusChip(
                    icon = if (uiState.isNetworkConnected) Icons.Default.Wifi else Icons.Default.WifiOff,
                    label = uiState.connectionState.label,
                    accent = connColor,
                    fill = neonGlassFill,
                    borderActive = !connHealthy,
                    onClick = if (uiState.connectionState == ConnectionState.NO_API_KEY || uiState.connectionState == ConnectionState.AUTH_ERROR) onOpenSettings else null,
                    testTag = "status_connection_chip"
                )

                // Wake-Word Mic ON / Pause / Stop Control Pill
                if (uiState.wakeWordServiceRunning) {
                    StatusChip(
                        icon = if (uiState.wakeWordPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        label = if (uiState.wakeWordPaused) "Wake Paused" else "Always ON",
                        accent = if (uiState.wakeWordPaused) Color(0xFFFFB74D) else SuccessMint,
                        fill = neonGlassFill,
                        borderActive = true,
                        onClick = onPauseResumeWakeWord,
                        testTag = "wake_pause_resume_button"
                    )
                    StatusChip(
                        icon = Icons.Default.Stop,
                        label = "Stop",
                        accent = ZoyaRose,
                        fill = neonGlassFill,
                        onClick = onStopWakeWord,
                        testTag = "wake_stop_button"
                    )
                } else {
                    StatusChip(
                        icon = Icons.Outlined.RecordVoiceOver,
                        label = "Wake OFF",
                        accent = Color.White.copy(alpha = 0.8f),
                        fill = neonGlassFill,
                        onClick = onStartWakeWord,
                        testTag = "wake_word_toggle_button"
                    )
                }
            }
        }

        // 3. Bottom Control Area: Pending Cards + Error + Live Reply + 5 Circular Buttons
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            uiState.pendingInteraction?.let { pending ->
                PendingActionConfirmationCard(
                    pending = pending,
                    onConfirmCall = onConfirmCall,
                    onConfirmSms = onConfirmSms,
                    onCancel = onCancelPending,
                    onSelectContact = onSelectPendingContact
                )
            }

            // Contacts Permission Pill if needed
            AnimatedVisibility(visible = uiState.needsContactsPermissionPrompt) {
                Surface(
                    onClick = onRequestContactsPermission,
                    shape = RoundedCornerShape(50),
                    color = Color(0xCC3B1136),
                    border = BorderStroke(1.dp, ZoyaCyan),
                    modifier = Modifier.testTag("grant_contacts_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Contacts, contentDescription = null, tint = ZoyaCyan, modifier = Modifier.size(16.dp))
                        Text("Allow Contacts for Call & SMS", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                }
            }

            // Real Connection / Gemini Error Banner (ONLY shown when an actual error is active!)
            val activeError = uiState.statusBannerError ?: uiState.lastConnectionError
            AnimatedVisibility(visible = !activeError.isNullOrBlank()) {
                Surface(
                    onClick = onDismissError,
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xCC4D1528),
                    border = BorderStroke(1.dp, ZoyaRose.copy(alpha = 0.75f)),
                    modifier = Modifier.testTag("error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = activeError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Default.Close, contentDescription = "Dismiss error", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Mic Permission Pill
            AnimatedVisibility(visible = !uiState.micPermissionGranted) {
                Surface(
                    onClick = onRequestMicPermission,
                    shape = RoundedCornerShape(50),
                    color = Color(0xCC3B1136),
                    border = BorderStroke(1.dp, ZoyaRose),
                    modifier = Modifier.testTag("grant_mic_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.MicOff, contentDescription = null, tint = ZoyaRose, modifier = Modifier.size(16.dp))
                        Text("Tap to allow Microphone", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                }
            }

            // Translucent Reply / Live Listening Pill
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = neonGlassFill,
                border = BorderStroke(1.dp, neonBorderBrush)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VoiceEqualizerIndicator(
                        active = isListening || isSpeaking || isThinking,
                        wakeArmed = isWakeListening,
                        paused = uiState.wakeWordServiceRunning && uiState.wakeWordPaused,
                        accentColor = if (isListening || isWakeListening) ZoyaCyan else ZoyaRose
                    )
                    val showingTranscript = isListening && uiState.partialTranscript.isNotBlank()
                    Text(
                        text = when {
                            showingTranscript -> uiState.partialTranscript
                            isListening -> "Sun rahi hoon, Rehan Boss..."
                            else -> uiState.latestZoyaReply
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isListening || uiState.continuousListeningMode) {
                        Surface(
                            onClick = onStopListening,
                            shape = RoundedCornerShape(50),
                            color = ZoyaRose.copy(alpha = 0.28f),
                            border = BorderStroke(1.dp, ZoyaRose),
                            modifier = Modifier.testTag("stop_listening_chip")
                        ) {
                            Text(
                                text = "Stop",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    } else if (uiState.micPermissionGranted) {
                        Surface(
                            onClick = onToggleContinuousListening,
                            shape = RoundedCornerShape(50),
                            color = ZoyaCyan.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, ZoyaCyan.copy(alpha = 0.6f)),
                            modifier = Modifier.testTag("multi_command_chip")
                        ) {
                            Text(
                                text = "Multi",
                                style = MaterialTheme.typography.labelSmall,
                                color = ZoyaCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // 5 Circular Bottom Control Buttons: Chat | Music | Speak (Large Central) | YouTube | Settings
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                CircularControlItem(
                    label = "Chat",
                    icon = Icons.AutoMirrored.Filled.Chat,
                    accent = ZoyaCyan,
                    onClick = onOpenChat,
                    testTag = "btn_bottom_chat"
                )
                CircularControlItem(
                    label = "Music",
                    icon = Icons.Default.MusicNote,
                    accent = ZoyaRose,
                    onClick = onOpenMusic,
                    testTag = "btn_bottom_music"
                )

                // Central Large Pulsing Speak Button
                val micAnim = rememberInfiniteTransition(label = "mic_orb")
                val orbScale by micAnim.animateFloat(
                    initialValue = 1f,
                    targetValue = if (isListening) 1.12f else 1.03f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(if (isListening) 520 else 1600),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "orb_scale"
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        onClick = onMicClick,
                        modifier = Modifier
                            .size(72.dp)
                            .scale(orbScale)
                            .testTag("mic_button"),
                        shape = CircleShape,
                        color = Color.Transparent,
                        shadowElevation = 12.dp
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        if (isListening) listOf(ZoyaCyan, ZoyaRose)
                                        else listOf(ZoyaRose, ZoyaCyan)
                                    )
                                )
                                .border(2.dp, Color.White.copy(alpha = 0.78f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = if (isListening) "Stop listening" else "Speak to Zoya",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    Text(
                        text = if (isListening) "Listening" else "Speak",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }

                CircularControlItem(
                    label = "YouTube",
                    icon = Icons.Default.PlayCircleFilled,
                    accent = Color(0xFFFF4D6D),
                    onClick = { showYouTubeDialog = true },
                    testTag = "btn_bottom_youtube"
                )
                CircularControlItem(
                    label = "Settings",
                    icon = Icons.Default.Settings,
                    accent = ZoyaCyan,
                    onClick = onOpenSettings,
                    testTag = "btn_bottom_settings"
                )
            }
        }
    }

    if (showYouTubeDialog) {
        AlertDialog(
            onDismissRequest = { showYouTubeDialog = false },
            containerColor = Color(0xFF1D0A36),
            title = { Text("YouTube & Voice Search", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Open YouTube directly, search a song or channel, or use voice search.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    OutlinedTextField(
                        value = youtubeQuery,
                        onValueChange = { youtubeQuery = it },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("youtube_search_input"),
                        placeholder = { Text("e.g. Arijit Singh songs") },
                        trailingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = ZoyaRose)
                        }
                    )
                    OutlinedButton(
                        onClick = {
                            showYouTubeDialog = false
                            onMicClick()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Speak YouTube Search Command")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onOpenYouTube(youtubeQuery.takeIf { it.isNotBlank() })
                        youtubeQuery = ""
                        showYouTubeDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ZoyaRose)
                ) {
                    Text(if (youtubeQuery.isBlank()) "Open YouTube" else "Search YouTube")
                }
            },
            dismissButton = {
                TextButton(onClick = { showYouTubeDialog = false }) {
                    Text("Cancel", color = ZoyaCyan)
                }
            }
        )
    }
}

@Composable
private fun StatusChip(
    icon: ImageVector,
    label: String,
    accent: Color,
    fill: Color,
    borderActive: Boolean = false,
    onClick: (() -> Unit)? = null,
    testTag: String
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1
            )
        }
    }

    val border = BorderStroke(
        width = 1.dp,
        color = if (borderActive) accent else Color.White.copy(alpha = 0.24f)
    )
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = Modifier.testTag(testTag),
            shape = RoundedCornerShape(50),
            color = fill,
            border = border,
            content = content
        )
    } else {
        Surface(
            modifier = Modifier.testTag(testTag),
            shape = RoundedCornerShape(50),
            color = fill,
            border = border,
            content = content
        )
    }
}

@Composable
private fun CircularControlItem(
    label: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .size(52.dp)
                .testTag(testTag),
            shape = CircleShape,
            color = Color(0xC81B0835),
            border = BorderStroke(1.3.dp, accent.copy(alpha = 0.85f)),
            shadowElevation = 6.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(23.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun PendingActionConfirmationCard(
    pending: PendingInteraction,
    onConfirmCall: () -> Unit,
    onConfirmSms: () -> Unit,
    onCancel: () -> Unit,
    onSelectContact: (ContactCandidate) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pending_action_card"),
        shape = RoundedCornerShape(22.dp),
        color = Color(0xDB1A0735),
        border = BorderStroke(1.2.dp, Brush.horizontalGradient(listOf(ZoyaRose, ZoyaCyan))),
        shadowElevation = 10.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (pending) {
                is PendingInteraction.ConfirmCall -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, tint = SuccessMint)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Call ${pending.contact.name}?", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(
                                "${pending.contact.phoneNumber} ${if (pending.contact.typeLabel.isNotBlank()) "• ${pending.contact.typeLabel}" else ""}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ZoyaCyan
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).testTag("cancel_pending_button")) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Cancel")
                        }
                        Button(
                            onClick = onConfirmCall,
                            modifier = Modifier.weight(1f).testTag("confirm_call_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ZoyaRose)
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Confirm Call")
                        }
                    }
                }
                is PendingInteraction.ConfirmSms -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Sms, contentDescription = null, tint = ZoyaCyan)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SMS to ${pending.contact.name}", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(pending.contact.phoneNumber, style = MaterialTheme.typography.labelSmall, color = ZoyaCyan)
                        }
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0x660E041C),
                        border = BorderStroke(1.dp, ZoyaCyan.copy(alpha = 0.4f))
                    ) {
                        Text("\"${pending.messageText}\"", style = MaterialTheme.typography.bodyMedium, color = Color.White, modifier = Modifier.padding(10.dp))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).testTag("cancel_pending_button")) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = onConfirmSms,
                            modifier = Modifier.weight(1f).testTag("confirm_sms_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ZoyaRose)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Send SMS")
                        }
                    }
                }
                is PendingInteraction.AwaitingSmsBody -> {
                    Text("Message for ${pending.contact.name}", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text("Speak or open Chat to dictate your message...", style = MaterialTheme.typography.bodyMedium, color = ZoyaCyan)
                    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().testTag("cancel_pending_button")) {
                        Text("Cancel")
                    }
                }
                is PendingInteraction.PickContactForCall,
                is PendingInteraction.PickContactForSms -> {
                    val candidates = when (pending) {
                        is PendingInteraction.PickContactForCall -> pending.candidates
                        is PendingInteraction.PickContactForSms -> pending.candidates
                        else -> emptyList()
                    }
                    Text("Multiple Contacts Found — Choose One:", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    candidates.take(4).forEachIndexed { idx, candidate ->
                        Surface(
                            onClick = { onSelectContact(candidate) },
                            modifier = Modifier.fillMaxWidth().testTag("pick_contact_$idx"),
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0x552E1054),
                            border = BorderStroke(1.dp, ZoyaCyan.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${idx + 1}. ${candidate.name}", style = MaterialTheme.typography.bodyLarge, color = Color.White)
                                Text(candidate.phoneNumber, style = MaterialTheme.typography.labelLarge, color = ZoyaCyan)
                            }
                        }
                    }
                    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().testTag("cancel_pending_button")) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceEqualizerIndicator(
    active: Boolean,
    wakeArmed: Boolean,
    paused: Boolean,
    accentColor: Color
) {
    val transition = rememberInfiniteTransition(label = "eq")
    val bar1 by transition.animateFloat(0.35f, 1f, infiniteRepeatable(tween(380), RepeatMode.Reverse), label = "b1")
    val bar2 by transition.animateFloat(1f, 0.3f, infiniteRepeatable(tween(460), RepeatMode.Reverse), label = "b2")
    val bar3 by transition.animateFloat(0.45f, 0.95f, infiniteRepeatable(tween(340), RepeatMode.Reverse), label = "b3")

    if (active) {
        Row(
            modifier = Modifier.height(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.5.dp)
        ) {
            listOf(bar1, bar2, bar3).forEach { fraction ->
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height((14 * fraction).dp.coerceAtLeast(4.dp))
                        .clip(RoundedCornerShape(2.dp))
                        .background(accentColor)
                )
            }
        }
    } else {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(
                    when {
                        paused -> Color(0xFFFFB74D)
                        wakeArmed -> ZoyaCyan
                        else -> ZoyaRose
                    }
                )
        )
    }
}
