package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ZoyaApplication
import com.example.actions.LocalCommandMatcher

class WakeWordService : Service() {

    companion object {
        const val ACTION_START = "com.example.action.START_WAKE_WORD"
        const val ACTION_PAUSE = "com.example.action.PAUSE_WAKE_WORD"
        const val ACTION_RESUME = "com.example.action.RESUME_WAKE_WORD"
        const val ACTION_STOP = "com.example.action.STOP_WAKE_WORD"
        private const val CHANNEL_ID = "zoya_wake_word_channel"
        private const val NOTIFICATION_ID = 2025
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isServiceActive = false
    private var isPausedByUser = false
    private var isPausedForInteraction = false
    private var hasHandledCurrentUtterance = false

    private val coordinator: ZoyaCoordinator
        get() = (application as ZoyaApplication).coordinator

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopWakeServiceCleanly()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                if (isServiceActive) {
                    isPausedByUser = true
                    mainHandler.removeCallbacksAndMessages(null)
                    mainHandler.post { destroyRecognizer() }
                    updateNotification()
                    coordinator.setWakeServiceState(
                        running = true,
                        paused = true,
                        statusText = "Paused"
                    )
                }
                return START_STICKY
            }
            ACTION_RESUME -> {
                if (!hasMicrophonePermission()) {
                    coordinator.setWakeServiceState(false, false, "Mic Permission Needed")
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!isServiceActive) {
                    startForegroundWithNotification()
                    isServiceActive = true
                    registerHooks()
                }
                isPausedByUser = false
                isPausedForInteraction = false
                updateNotification()
                coordinator.setWakeServiceState(
                    running = true,
                    paused = false,
                    statusText = "Listening for \"Hello Zoya\""
                )
                startWakeRecognizerLoop()
                return START_STICKY
            }
            else -> {
                if (!hasMicrophonePermission()) {
                    coordinator.setWakeServiceState(false, false, "Mic Permission Needed")
                    stopSelf()
                    return START_NOT_STICKY
                }
                isPausedByUser = false
                isPausedForInteraction = false
                startForegroundWithNotification()
                isServiceActive = true
                registerHooks()
                coordinator.setWakeServiceState(
                    running = true,
                    paused = false,
                    statusText = "Listening for \"Hello Zoya\""
                )
                startWakeRecognizerLoop()
            }
        }
        return START_STICKY
    }

    private fun registerHooks() {
        coordinator.registerWakeServiceHooks(
            onPauseForInteraction = { pauseForInteraction() },
            onResumeAfterInteraction = { resumeAfterInteraction() }
        )
    }

    private fun startForegroundWithNotification() {
        createNotificationChannel()
        val notification = buildNotification()
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.wake_service_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.wake_service_channel_desc)
                setShowBadge(false)
            }
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, WakeWordService::class.java).apply {
            action = if (isPausedByUser) ACTION_RESUME else ACTION_PAUSE
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            1,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, WakeWordService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = getString(
            if (isPausedByUser) R.string.wake_service_paused_title else R.string.wake_service_notification_title
        )
        val text = getString(
            if (isPausedByUser) R.string.wake_service_paused_text else R.string.wake_service_notification_text
        )
        val toggleLabel = getString(
            if (isPausedByUser) R.string.wake_service_resume_action else R.string.wake_service_pause_action
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPendingIntent)
            .addAction(0, toggleLabel, togglePendingIntent)
            .addAction(0, getString(R.string.wake_service_stop_action), stopPendingIntent)
            .build()
    }

    private fun pauseForInteraction() {
        isPausedForInteraction = true
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post { destroyRecognizer() }
    }

    private fun resumeAfterInteraction() {
        if (!isServiceActive || isPausedByUser) return
        isPausedForInteraction = false
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (isServiceActive && !isPausedByUser && !isPausedForInteraction) {
                startWakeRecognizerLoop()
            }
        }, 250L)
    }

    private fun startWakeRecognizerLoop() {
        mainHandler.post {
            if (!isServiceActive || isPausedByUser || isPausedForInteraction) return@post
            if (!hasMicrophonePermission()) {
                coordinator.setWakeServiceState(false, false, "Mic Permission Revoked")
                stopWakeServiceCleanly()
                return@post
            }
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                coordinator.setWakeServiceState(false, false, "Speech Service Unavailable")
                stopWakeServiceCleanly()
                return@post
            }
            if (coordinator.voiceEngine.engine.isSpeaking.value) {
                mainHandler.postDelayed({ startWakeRecognizerLoop() }, 300L)
                return@post
            }

            destroyRecognizer()
            hasHandledCurrentUtterance = false

            val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}

                override fun onPartialResults(partialResults: Bundle?) {
                    val candidates = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val hit = candidates.firstOrNull { LocalCommandMatcher.isWakePhrasePresent(it) }
                    if (hit != null && !hasHandledCurrentUtterance) {
                        val trailing = LocalCommandMatcher.stripWakePhrase(hit)
                        if (trailing.isEmpty()) {
                            hasHandledCurrentUtterance = true
                            isPausedForInteraction = true
                            destroyRecognizer()
                            coordinator.onWakePhraseDetected(rawTranscript = hit, trailingCommand = null)
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    if (hasHandledCurrentUtterance) return
                    val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val hit = candidates.firstOrNull { LocalCommandMatcher.isWakePhrasePresent(it) }
                    if (hit != null) {
                        hasHandledCurrentUtterance = true
                        isPausedForInteraction = true
                        destroyRecognizer()
                        val trailing = LocalCommandMatcher.stripWakePhrase(hit).takeIf { it.isNotBlank() }
                        coordinator.onWakePhraseDetected(rawTranscript = hit, trailingCommand = trailing)
                    } else {
                        scheduleNextListen(120L)
                    }
                }

                override fun onError(error: Int) {
                    if (hasHandledCurrentUtterance) return
                    when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            coordinator.setWakeServiceState(false, false, "Mic Permission Denied")
                            stopWakeServiceCleanly()
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                        SpeechRecognizer.ERROR_CLIENT -> scheduleNextListen(450L)
                        else -> scheduleNextListen(140L)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 800L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 700L)
            }
            runCatching { recognizer.startListening(intent) }
                .onFailure { scheduleNextListen(500L) }
        }
    }

    private fun scheduleNextListen(delayMs: Long) {
        if (!isServiceActive || isPausedByUser || isPausedForInteraction) return
        mainHandler.postDelayed({ startWakeRecognizerLoop() }, delayMs)
    }

    private fun destroyRecognizer() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    private fun stopWakeServiceCleanly() {
        isServiceActive = false
        isPausedByUser = false
        isPausedForInteraction = true
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        coordinator.unregisterWakeServiceHooks()
        coordinator.setWakeServiceState(false, false, "Off")
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun hasMicrophonePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun onDestroy() {
        isServiceActive = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        coordinator.unregisterWakeServiceHooks()
        coordinator.setWakeServiceState(false, false, "Off")
        super.onDestroy()
    }
}
