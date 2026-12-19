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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.model.MediaControlAction
import com.example.model.ZoyaUiState
import com.example.ui.theme.CosmicDeep
import com.example.ui.theme.CosmicSurfaceGlass
import com.example.ui.theme.OutlineGlow
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.ZoyaCyan
import com.example.ui.theme.ZoyaRose

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ZoyaMusicScreen(
    uiState: ZoyaUiState,
    onBack: () -> Unit,
    onSearchMusic: (String, String?) -> Unit,
    onControlMedia: (MediaControlAction) -> Unit,
    onVoiceSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedTarget by rememberSaveable { mutableStateOf("youtube_music") }

    val quickArtists = listOf(
        "Arijit Singh",
        "Shreya Ghoshal",
        "Atif Aslam",
        "Jubin Nautiyal",
        "Diljit Dosanjh",
        "Lo-fi Hindi"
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("music_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = ZoyaRose)
                Text("Music & YouTube Control", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }

            // Search Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Search Songs & Artists", style = MaterialTheme.typography.titleMedium, color = ZoyaCyan)
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("music_search_input"),
                        placeholder = { Text("e.g. Arijit Singh Kesariya") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = onVoiceSearch, modifier = Modifier.testTag("music_voice_search_button")) {
                                Icon(Icons.Default.Mic, contentDescription = "Voice search", tint = ZoyaRose)
                            }
                        }
                    )

                    Text("Open With:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "youtube_music" to "YouTube Music",
                            "youtube" to "YouTube",
                            "spotify" to "Spotify"
                        ).forEach { (id, label) ->
                            FilterChip(
                                selected = selectedTarget == id,
                                onClick = { selectedTarget = id },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ZoyaRose.copy(alpha = 0.25f),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    Button(
                        onClick = { onSearchMusic(query.ifBlank { "Arijit Singh hits" }, selectedTarget) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("music_play_search_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ZoyaRose)
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Search & Play")
                    }
                }
            }

            // Quick Artist Chips
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Quick Artist Searches", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickArtists.forEach { artist ->
                            Surface(
                                onClick = {
                                    query = artist
                                    onSearchMusic(artist, selectedTarget)
                                },
                                shape = RoundedCornerShape(50),
                                color = ZoyaCyan.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, ZoyaCyan.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = artist,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Playback Controls
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Active Media Controls", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { onControlMedia(MediaControlAction.PREVIOUS) },
                            modifier = Modifier.size(54.dp).testTag("media_prev_button"),
                            shape = CircleShape,
                            color = Color(0xFF281048),
                            border = BorderStroke(1.dp, ZoyaCyan.copy(alpha = 0.6f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous track", tint = Color.White)
                            }
                        }
                        Surface(
                            onClick = { onControlMedia(MediaControlAction.PAUSE) },
                            modifier = Modifier.size(62.dp).testTag("media_pause_button"),
                            shape = CircleShape,
                            color = ZoyaCyan.copy(alpha = 0.24f),
                            border = BorderStroke(1.5.dp, ZoyaCyan)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Pause, contentDescription = "Pause music", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                        }
                        Surface(
                            onClick = { onControlMedia(MediaControlAction.RESUME) },
                            modifier = Modifier.size(62.dp).testTag("media_play_button"),
                            shape = CircleShape,
                            color = ZoyaRose,
                            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.6f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play or Resume music", tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                        }
                        Surface(
                            onClick = { onControlMedia(MediaControlAction.NEXT) },
                            modifier = Modifier.size(54.dp).testTag("media_next_button"),
                            shape = CircleShape,
                            color = Color(0xFF281048),
                            border = BorderStroke(1.dp, ZoyaCyan.copy(alpha = 0.6f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.SkipNext, contentDescription = "Next track", tint = Color.White)
                            }
                        }
                    }

                    uiState.lastMusicStatus?.let { statusMsg ->
                        Text(
                            text = statusMsg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SuccessMint
                        )
                    }
                }
            }

            // Installed Music Apps Status
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Installed Music Apps", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    uiState.installedApps
                        .filter { it.appName.contains("YouTube") || it.appName.contains("Spotify") }
                        .forEach { app ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(app.appName, style = MaterialTheme.typography.bodyLarge, color = Color.White)
                                Text(
                                    text = if (app.isInstalled) "Installed" else "Not Installed",
                                    color = if (app.isInstalled) SuccessMint else MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
