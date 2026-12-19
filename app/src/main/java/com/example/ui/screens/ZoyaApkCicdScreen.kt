package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.CicdWorkflowRun
import com.example.model.ConnectionState
import com.example.model.ZoyaUiState
import com.example.ui.theme.CosmicDeep
import com.example.ui.theme.CosmicSurfaceGlass
import com.example.ui.theme.OutlineGlow
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.ZoyaCyan
import com.example.ui.theme.ZoyaRose

@Composable
fun ZoyaApkCicdScreen(
    uiState: ZoyaUiState,
    onCheckWorkflows: (String, String?) -> Unit,
    onRefreshWorkflows: () -> Unit,
    onClearGithubToken: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var repoInput by rememberSaveable(uiState.githubRepo) { mutableStateOf(uiState.githubRepo) }
    var tokenInput by rememberSaveable { mutableStateOf("") }

    fun openExternalUrl(url: String) {
        if (url.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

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
                Icon(Icons.Default.Build, contentDescription = null, tint = ZoyaCyan)
                Text("APK Build & CI/CD", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }

            // 1. Installed APK Build Metadata (real BuildConfig & PackageManager values)
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Installed APK Build Info", style = MaterialTheme.typography.titleMedium, color = ZoyaRose)
                    val info = uiState.apkBuildInfo
                    if (info != null) {
                        BuildInfoRow("App Name", info.appName)
                        BuildInfoRow("Application ID", info.applicationId)
                        BuildInfoRow("Version", "${info.versionName} (code ${info.versionCode})")
                        BuildInfoRow("Build Type", "${info.buildType.uppercase()} ${if (info.isDebuggable) "• Debuggable" else "• Release"}")
                        BuildInfoRow("SDK Range", "minSdk ${info.minSdk} → targetSdk ${info.targetSdk}")
                    } else {
                        Text("Loading APK metadata...", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f))
                    }
                }
            }

            // 2. Runtime Build / Connection Diagnostics & Error Details
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Runtime Health & Error Details", style = MaterialTheme.typography.titleMedium, color = ZoyaCyan)
                    BuildInfoRow(
                        "Network",
                        if (uiState.isNetworkConnected) "Online" else "Offline",
                        valueColor = if (uiState.isNetworkConnected) SuccessMint else MaterialTheme.colorScheme.error
                    )
                    BuildInfoRow(
                        "Gemini Brain",
                        uiState.connectionState.label,
                        valueColor = if (uiState.connectionState == ConnectionState.READY) SuccessMint else ZoyaRose
                    )
                    BuildInfoRow(
                        "TTS Voice Lock",
                        if (uiState.isVoiceLockBroken) "Broken (Blocked)" else if (uiState.ttsReady) "Locked & Ready" else "Initializing",
                        valueColor = if (uiState.isVoiceLockBroken) MaterialTheme.colorScheme.error else SuccessMint
                    )
                    val activeErr = uiState.lastConnectionError ?: uiState.ttsError
                    if (!activeErr.isNullOrBlank()) {
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                Text(activeErr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SuccessMint, modifier = Modifier.size(16.dp))
                            Text("No active runtime or connection errors.", style = MaterialTheme.typography.bodySmall, color = SuccessMint)
                        }
                    }
                }
            }

            // 3. Real GitHub Actions CI/CD Workflow Integration
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = CosmicSurfaceGlass),
                border = BorderStroke(1.dp, OutlineGlow)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.CloudDone, contentDescription = null, tint = ZoyaRose, modifier = Modifier.size(18.dp))
                        Text("GitHub Actions CI/CD", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    Text(
                        text = "Connect your GitHub repository to check live Android APK build workflows and download real build artifacts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        modifier = Modifier.fillMaxWidth().testTag("cicd_repo_input"),
                        label = { Text("GitHub Repo (owner/repo)") },
                        placeholder = { Text("username/zoya-ai-android") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        modifier = Modifier.fillMaxWidth().testTag("cicd_token_input"),
                        label = { Text(if (uiState.hasGithubToken) "Token saved (leave blank to keep)" else "GitHub Token (optional for private repos)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onCheckWorkflows(repoInput, tokenInput.takeIf { it.isNotBlank() })
                                tokenInput = ""
                            },
                            enabled = !uiState.isCheckingCicd && repoInput.isNotBlank(),
                            modifier = Modifier.weight(1f).testTag("cicd_check_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ZoyaRose)
                        ) {
                            if (uiState.isCheckingCicd) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Text("Fetch Runs")
                            }
                        }
                        if (uiState.githubRepo.isNotBlank()) {
                            OutlinedButton(
                                onClick = onRefreshWorkflows,
                                enabled = !uiState.isCheckingCicd,
                                modifier = Modifier.testTag("cicd_refresh_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh workflow runs", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    if (uiState.hasGithubToken) {
                        OutlinedButton(onClick = onClearGithubToken, modifier = Modifier.fillMaxWidth()) {
                            Text("Clear Saved GitHub Token")
                        }
                    }

                    uiState.cicdError?.let { err ->
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (uiState.cicdRuns.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        uiState.cicdRuns.forEach { run ->
                            WorkflowRunCard(run = run, onOpenUrl = ::openExternalUrl)
                        }
                    } else if (uiState.githubRepo.isBlank() && uiState.cicdError == null) {
                        Text(
                            text = "No repository linked yet. Enter owner/repo above to view live GitHub Actions workflow status.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun WorkflowRunCard(run: CicdWorkflowRun, onOpenUrl: (String) -> Unit) {
    val succeeded = run.conclusion == "success"
    val failed = run.conclusion == "failure"
    val badgeColor = when {
        succeeded -> SuccessMint
        failed -> MaterialTheme.colorScheme.error
        else -> ZoyaCyan
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0x66270F45),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(run.name, style = MaterialTheme.typography.titleSmall, color = Color.White, modifier = Modifier.weight(1f))
                Text(
                    text = (run.conclusion ?: run.status).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor
                )
            }
            Text(
                text = "Branch: ${run.branch} • Updated: ${run.updatedAt.take(19).replace('T', ' ')}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onOpenUrl(run.htmlUrl) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Logs")
                }
                if (succeeded && !run.artifactDownloadUrl.isNullOrBlank()) {
                    Button(
                        onClick = { onOpenUrl(run.artifactDownloadUrl) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = ZoyaCyan, contentColor = CosmicDeep)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(run.artifactName?.take(12) ?: "APK")
                    }
                }
            }
        }
    }
}

@Composable
private fun BuildInfoRow(
    label: String,
    value: String,
    valueColor: Color = Color.White
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.72f))
        Text(value, style = MaterialTheme.typography.labelLarge, color = valueColor)
    }
}
