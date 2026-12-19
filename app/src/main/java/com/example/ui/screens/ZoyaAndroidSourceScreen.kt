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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.example.model.ContactCandidate
import com.example.model.ZoyaUiState
import com.example.ui.theme.CosmicDeep
import com.example.ui.theme.CosmicSurfaceGlass
import com.example.ui.theme.OutlineGlow
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.ZoyaCyan
import com.example.ui.theme.ZoyaRose

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ZoyaAndroidSourceScreen(
    uiState: ZoyaUiState,
    onLaunchApp: (String) -> Unit,
    onSearchContacts: (String) -> Unit,
    onCallContact: (ContactCandidate) -> Unit,
    onSmsContact: (ContactCandidate, String) -> Unit,
    onConfirmCall: () -> Unit,
    onConfirmSms: () -> Unit,
    onCancelPending: () -> Unit,
    onSelectPendingContact: (ContactCandidate) -> Unit,
    onStartWakeWord: () -> Unit,
    onPauseResumeWakeWord: () -> Unit,
    onStopWakeWord: () -> Unit,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    var contactQuery by rememberSaveable { mutableStateOf("") }
    var smsDraft by rememberSaveable { mutableStateOf("Hello") }

    val quickApps = listOf("YouTube", "Chrome", "WhatsApp", "Gmail", "Settings", "Spotify")
    val coreSourceFiles = listOf(
        "MainActivity.kt" to "Edge-to-edge Compose host, navigation & runtime permissions",
        "WakeWordService.kt" to "Foreground microphone service with Pause/Resume/Stop notification",
        "ZoyaVoiceEngine.kt" to "Strict locked neural Indian female TTS with AudioFocus",
        "ContactRepository.kt" to "Real ContactsContract lookup with fuzzy disambiguation",
        "DeviceActionController.kt" to "Real Intents, ACTION_CALL / DIAL, verified SmsManager",
        "LocalCommandMatcher.kt" to "Zero-latency Hindi/Hinglish command & confirmation parser",
        "GeminiConfig.kt" to "Centralized Gemini Developer API config (${com.example.ai.GeminiConfig.PRIMARY_MODEL_ID} + fallback)",
        "GeminiBrainService.kt" to "${com.example.ai.GeminiConfig.DISPLAY_MODEL_NAME} REST client + tool calling + retry/fallback",
        "SecureKeyManager.kt" to "Android Keystore AES-GCM encrypted key & DataStore prefs"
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
                Icon(Icons.Default.Android, contentDescription = null, tint = SuccessMint)
                Text("Android Source & Actions", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }

            uiState.pendingInteraction?.let { pending ->
                PendingActionConfirmationCard(
                    pending = pending,
                    onConfirmCall = onConfirmCall,
                    onConfirmSms = onConfirmSms,
                    onCancel = onCancelPending,
                    onSelectContact = onSelectPendingContact
                )
            }

            // 1. Real App Launching Intents
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Real App Launch Intents", style = MaterialTheme.typography.titleMedium, color = ZoyaCyan)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickApps.forEach { appName ->
                            val isInstalled = appName == "Settings" ||
                                uiState.installedApps.firstOrNull { it.appName.equals(appName, true) }?.isInstalled == true
                            Surface(
                                onClick = { onLaunchApp(appName.lowercase()) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isInstalled) ZoyaRose.copy(alpha = 0.2f) else Color(0x552E1038),
                                border = BorderStroke(1.dp, if (isInstalled) ZoyaRose else Color.White.copy(alpha = 0.25f)),
                                modifier = Modifier.testTag("launch_${appName.lowercase()}_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(appName, style = MaterialTheme.typography.labelLarge, color = Color.White)
                                    Icon(Icons.Default.OpenInNew, contentDescription = "Launch $appName", tint = ZoyaCyan, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }
            }

            // 2. Real Contact Lookup, Call & SMS Preparation
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Contacts, contentDescription = null, tint = ZoyaRose, modifier = Modifier.size(18.dp))
                        Text("Contact Lookup • Call & SMS", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = contactQuery,
                            onValueChange = { contactQuery = it },
                            modifier = Modifier.weight(1f).testTag("source_contact_input"),
                            placeholder = { Text("Search name (e.g. Abbu)") },
                            singleLine = true
                        )
                        Button(
                            onClick = { onSearchContacts(contactQuery) },
                            modifier = Modifier.testTag("source_contact_search_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ZoyaCyan, contentColor = CosmicDeep)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Find contact")
                        }
                    }

                    OutlinedTextField(
                        value = smsDraft,
                        onValueChange = { smsDraft = it },
                        modifier = Modifier.fillMaxWidth().testTag("source_sms_draft_input"),
                        label = { Text("SMS Message Preview Draft") },
                        singleLine = true
                    )

                    uiState.contactSearchMessage?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = ZoyaCyan)
                    }

                    uiState.contactSearchResults.forEach { contact ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0x66270F45),
                            border = BorderStroke(1.dp, ZoyaCyan.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(contact.name, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                    Text(contact.phoneNumber, style = MaterialTheme.typography.bodySmall, color = ZoyaCyan)
                                }
                                Row {
                                    IconButton(onClick = { onCallContact(contact) }) {
                                        Icon(Icons.Default.Call, contentDescription = "Prepare Call", tint = SuccessMint)
                                    }
                                    IconButton(onClick = { onSmsContact(contact, smsDraft) }) {
                                        Icon(Icons.Default.Sms, contentDescription = "Prepare SMS", tint = ZoyaRose)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Background Voice Service & Runtime Permissions
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = ZoyaCyan, modifier = Modifier.size(18.dp))
                        Text("Service & Runtime Permissions", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    Text("Foreground Service: ${uiState.wakeWordStateText}", style = MaterialTheme.typography.bodyMedium, color = ZoyaCyan)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!uiState.wakeWordServiceRunning) {
                            Button(
                                onClick = onStartWakeWord,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = ZoyaRose)
                            ) { Text("Start Service") }
                        } else {
                            OutlinedButton(onClick = onPauseResumeWakeWord, modifier = Modifier.weight(1f)) {
                                Text(if (uiState.wakeWordPaused) "Resume" else "Pause")
                            }
                            Button(
                                onClick = onStopWakeWord,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = ZoyaRose)
                            ) { Text("Stop") }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    SourcePermissionRow("RECORD_AUDIO", uiState.micPermissionGranted)
                    SourcePermissionRow("READ_CONTACTS", uiState.contactsPermissionGranted)
                    SourcePermissionRow("CALL_PHONE", uiState.callPermissionGranted)
                    SourcePermissionRow("SEND_SMS", uiState.smsPermissionGranted)
                    SourcePermissionRow("POST_NOTIFICATIONS", uiState.notificationPermissionGranted)

                    OutlinedButton(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth().testTag("source_request_permissions_button")) {
                        Text("Request / Manage Permissions")
                    }
                }
            }

            // 4. Actual Kotlin Source Architecture Overview
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Code, contentDescription = null, tint = ZoyaRose, modifier = Modifier.size(18.dp))
                        Text("Active Kotlin Architecture", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    coreSourceFiles.forEach { (fileName, role) ->
                        Column(modifier = Modifier.padding(vertical = 2.dp)) {
                            Text(fileName, style = MaterialTheme.typography.labelLarge, color = ZoyaCyan)
                            Text(role, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.78f))
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SourcePermissionRow(name: String, granted: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(name, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
        Text(
            text = if (granted) "GRANTED" else "DENIED",
            style = MaterialTheme.typography.labelSmall,
            color = if (granted) SuccessMint else MaterialTheme.colorScheme.error
        )
    }
}
