package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.model.ZoyaLanguage
import com.example.ui.ZoyaViewModel
import com.example.ui.components.ZoyaTopNavBar
import com.example.ui.screens.ZoyaAndroidSourceScreen
import com.example.ui.screens.ZoyaApkCicdScreen
import com.example.ui.screens.ZoyaChatScreen
import com.example.ui.screens.ZoyaHomeScreen
import com.example.ui.screens.ZoyaMusicScreen
import com.example.ui.screens.ZoyaSettingsScreen
import com.example.ui.screens.ZoyaVoiceStudioScreen
import com.example.ui.theme.ZoyaTheme

const val ROUTE_ZOYA = "zoya_home"
const val ROUTE_VOICE_STUDIO = "voice_studio"
const val ROUTE_ANDROID_SOURCE = "android_source"
const val ROUTE_APK_CICD = "apk_cicd"
const val ROUTE_CHAT = "zoya_chat"
const val ROUTE_MUSIC = "zoya_music"
const val ROUTE_SETTINGS = "zoya_settings"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: ZoyaViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            ZoyaTheme(darkTheme = uiState.darkThemeEnabled) {
                ZoyaRootApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun ZoyaRootApp(viewModel: ZoyaViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_ZOYA

    var pendingAfterAnyPermission by remember { mutableStateOf<(() -> Unit)?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissionsAndApps()
        pendingAfterAnyPermission?.invoke()
        pendingAfterAnyPermission = null
    }

    fun requestPermissions(permissions: List<String>, afterResult: (() -> Unit)? = null) {
        pendingAfterAnyPermission = afterResult
        permissionLauncher.launch(permissions.toTypedArray())
    }

    fun requestAllAssistantPermissions(afterResult: (() -> Unit)? = null) {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.SEND_SMS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        requestPermissions(perms, afterResult)
    }

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openModalRoute(route: String) {
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    fun toggleMicWithPermission() {
        if (uiState.micPermissionGranted) {
            viewModel.toggleManualMic()
        } else {
            requestPermissions(listOf(Manifest.permission.RECORD_AUDIO)) {
                if (viewModel.uiState.value.micPermissionGranted) {
                    viewModel.toggleManualMic()
                }
            }
        }
    }

    fun startWakeWithPermission() {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (uiState.micPermissionGranted) {
            viewModel.startWakeWordService()
        } else {
            requestPermissions(perms) {
                if (viewModel.uiState.value.micPermissionGranted) {
                    viewModel.startWakeWordService()
                }
            }
        }
    }

    fun confirmCallWithPermission() {
        if (uiState.callPermissionGranted) {
            viewModel.confirmPendingAction()
        } else {
            requestPermissions(listOf(Manifest.permission.CALL_PHONE)) {
                viewModel.confirmPendingAction()
            }
        }
    }

    fun confirmSmsWithPermission() {
        if (uiState.smsPermissionGranted) {
            viewModel.confirmPendingAction()
        } else {
            requestPermissions(listOf(Manifest.permission.SEND_SMS)) {
                viewModel.confirmPendingAction()
            }
        }
    }

    val isSecondaryTopTab = currentRoute in setOf(ROUTE_VOICE_STUDIO, ROUTE_ANDROID_SOURCE, ROUTE_APK_CICD)
    val usesEdgeToEdgeFullScreen = currentRoute == ROUTE_ZOYA

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = if (usesEdgeToEdgeFullScreen || isSecondaryTopTab) {
            WindowInsets(0, 0, 0, 0)
        } else {
            WindowInsets.safeDrawing
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isSecondaryTopTab) {
                ZoyaTopNavBar(
                    currentRoute = currentRoute,
                    onSelectRoute = ::navigateTopTab,
                    overlayMode = false
                )
            }

            NavHost(
                navController = navController,
                startDestination = ROUTE_ZOYA,
                modifier = Modifier.weight(1f)
            ) {
                composable(ROUTE_ZOYA) {
                    ZoyaHomeScreen(
                        currentRoute = currentRoute,
                        uiState = uiState,
                        onSelectTopTab = ::navigateTopTab,
                        onMicClick = ::toggleMicWithPermission,
                        onStopListening = { viewModel.stopManualListening() },
                        onToggleContinuousListening = {
                            if (uiState.micPermissionGranted) {
                                viewModel.toggleContinuousListeningMode()
                            } else {
                                requestPermissions(listOf(Manifest.permission.RECORD_AUDIO)) {
                                    if (viewModel.uiState.value.micPermissionGranted) {
                                        viewModel.toggleContinuousListeningMode()
                                    }
                                }
                            }
                        },
                        onStartWakeWord = ::startWakeWithPermission,
                        onPauseResumeWakeWord = {
                            if (uiState.wakeWordPaused) viewModel.resumeWakeWordService()
                            else viewModel.pauseWakeWordService()
                        },
                        onStopWakeWord = { viewModel.stopWakeWordService() },
                        onCycleLanguage = {
                            val entries = ZoyaLanguage.entries
                            val nextIdx = (entries.indexOf(uiState.selectedLanguage) + 1) % entries.size
                            viewModel.selectLanguage(entries[nextIdx])
                        },
                        onConfirmCall = ::confirmCallWithPermission,
                        onConfirmSms = ::confirmSmsWithPermission,
                        onCancelPending = { viewModel.cancelPendingAction() },
                        onSelectPendingContact = { viewModel.selectPendingContact(it) },
                        onRequestMicPermission = {
                            val perms = buildList {
                                add(Manifest.permission.RECORD_AUDIO)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                            requestPermissions(perms)
                        },
                        onRequestContactsPermission = {
                            requestPermissions(listOf(Manifest.permission.READ_CONTACTS)) {
                                viewModel.dismissContactsPrompt()
                            }
                        },
                        onOpenChat = { openModalRoute(ROUTE_CHAT) },
                        onOpenMusic = { openModalRoute(ROUTE_MUSIC) },
                        onOpenYouTube = { query -> viewModel.openYouTubeOrSearch(query) },
                        onOpenSettings = { openModalRoute(ROUTE_SETTINGS) },
                        onDismissError = { viewModel.dismissBannerError() }
                    )
                }

                composable(ROUTE_VOICE_STUDIO) {
                    ZoyaVoiceStudioScreen(
                        uiState = uiState,
                        onSelectVoice = { viewModel.selectVoice(it) },
                        onSelectVoicePreset = { viewModel.applyVoicePreset(it) },
                        onRefreshVoiceLock = { viewModel.refreshVoiceLock() },
                        onResetVoiceLock = { viewModel.resetVoiceLockToBestFemale() },
                        onPitchChange = { viewModel.updateVoicePitch(it) },
                        onRateChange = { viewModel.updateVoiceRate(it) },
                        onSpeakSample = { viewModel.speakSamplePhrase(it) },
                        onOpenSystemTts = { viewModel.openSystemTtsSettings() },
                        onStartWakeWord = ::startWakeWithPermission,
                        onPauseResumeWakeWord = {
                            if (uiState.wakeWordPaused) viewModel.resumeWakeWordService()
                            else viewModel.pauseWakeWordService()
                        },
                        onStopWakeWord = { viewModel.stopWakeWordService() }
                    )
                }

                composable(ROUTE_ANDROID_SOURCE) {
                    ZoyaAndroidSourceScreen(
                        uiState = uiState,
                        onLaunchApp = { viewModel.openAppDirectly(it) },
                        onSearchContacts = { viewModel.searchContactsForSource(it) },
                        onCallContact = { viewModel.promptCallForContact(it) },
                        onSmsContact = { contact, msg -> viewModel.promptSmsForContact(contact, msg) },
                        onConfirmCall = ::confirmCallWithPermission,
                        onConfirmSms = ::confirmSmsWithPermission,
                        onCancelPending = { viewModel.cancelPendingAction() },
                        onSelectPendingContact = { viewModel.selectPendingContact(it) },
                        onStartWakeWord = ::startWakeWithPermission,
                        onPauseResumeWakeWord = {
                            if (uiState.wakeWordPaused) viewModel.resumeWakeWordService()
                            else viewModel.pauseWakeWordService()
                        },
                        onStopWakeWord = { viewModel.stopWakeWordService() },
                        onRequestPermissions = { requestAllAssistantPermissions() }
                    )
                }

                composable(ROUTE_APK_CICD) {
                    ZoyaApkCicdScreen(
                        uiState = uiState,
                        onCheckWorkflows = { repo, token -> viewModel.saveAndCheckGithubCicd(repo, token) },
                        onRefreshWorkflows = { viewModel.refreshGithubCicd() },
                        onClearGithubToken = { viewModel.clearGithubToken() }
                    )
                }

                composable(ROUTE_CHAT) {
                    ZoyaChatScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onSendMessage = { text -> viewModel.sendTextCommand(text) },
                        onMicClick = ::toggleMicWithPermission,
                        onClearSession = { viewModel.clearChatSession() }
                    )
                }

                composable(ROUTE_MUSIC) {
                    ZoyaMusicScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onSearchMusic = { q, pref -> viewModel.searchMusic(q, pref) },
                        onControlMedia = { action -> viewModel.controlMedia(action) },
                        onVoiceSearch = ::toggleMicWithPermission
                    )
                }

                composable(ROUTE_SETTINGS) {
                    ZoyaSettingsScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onSaveApiKey = { viewModel.saveApiKey(it) },
                        onClearApiKey = { viewModel.clearApiKey() },
                        onTestApiKey = { viewModel.testApiKey(it) },
                        onSelectVoice = { viewModel.selectVoice(it) },
                        onSelectVoicePreset = { viewModel.applyVoicePreset(it) },
                        onRefreshVoiceLock = { viewModel.refreshVoiceLock() },
                        onResetVoiceLock = { viewModel.resetVoiceLockToBestFemale() },
                        onSelectLanguage = { viewModel.selectLanguage(it) },
                        onToggleDarkTheme = { viewModel.setDarkThemeEnabled(it) },
                        onPitchChange = { viewModel.updateVoicePitch(it) },
                        onRateChange = { viewModel.updateVoiceRate(it) },
                        onTestVoice = { viewModel.testZoyaVoice() },
                        onOpenSystemTts = { viewModel.openSystemTtsSettings() },
                        onToggleWakeWord = {
                            if (uiState.wakeWordServiceRunning) viewModel.stopWakeWordService()
                            else if (uiState.micPermissionGranted) viewModel.startWakeWordService()
                            else requestAllAssistantPermissions {
                                if (viewModel.uiState.value.micPermissionGranted) {
                                    viewModel.startWakeWordService()
                                }
                            }
                        },
                        onPauseResumeWakeWord = {
                            if (uiState.wakeWordPaused) viewModel.resumeWakeWordService()
                            else viewModel.pauseWakeWordService()
                        },
                        onStopWakeWord = { viewModel.stopWakeWordService() },
                        onRequestPermissions = { requestAllAssistantPermissions() },
                        onRefreshApps = { viewModel.refreshPermissionsAndApps() }
                    )
                }
            }
        }
    }
}
