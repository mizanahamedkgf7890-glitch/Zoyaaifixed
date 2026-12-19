package com.example.actions

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.SmsManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.model.ContactCandidate
import com.example.model.DeviceActionResult
import com.example.model.InstalledAppStatus
import com.example.model.MediaControlAction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

class DeviceActionController(private val context: Context) {

    companion object {
        const val PKG_YOUTUBE = "com.google.android.youtube"
        const val PKG_YOUTUBE_MUSIC = "com.google.android.apps.youtube.music"
        const val PKG_CHROME = "com.android.chrome"
        const val PKG_GMAIL = "com.google.android.gm"
        const val PKG_WHATSAPP = "com.whatsapp"
        const val PKG_WHATSAPP_BUSINESS = "com.whatsapp.w4b"
        const val PKG_SPOTIFY = "com.spotify.music"

        private val KNOWN_APPS = listOf(
            "YouTube" to PKG_YOUTUBE,
            "YouTube Music" to PKG_YOUTUBE_MUSIC,
            "Chrome" to PKG_CHROME,
            "WhatsApp" to PKG_WHATSAPP,
            "Gmail" to PKG_GMAIL,
            "Spotify" to PKG_SPOTIFY
        )
    }

    fun getInstalledTargetAppsStatus(): List<InstalledAppStatus> {
        return KNOWN_APPS.map { (name, pkg) ->
            val installed = if (pkg == PKG_WHATSAPP) {
                isPackageLaunchable(PKG_WHATSAPP) || isPackageLaunchable(PKG_WHATSAPP_BUSINESS)
            } else {
                isPackageLaunchable(pkg)
            }
            InstalledAppStatus(
                appName = name,
                packageName = pkg,
                isInstalled = installed
            )
        }
    }

    fun openApp(appName: String): DeviceActionResult {
        val normalized = appName.trim().lowercase()
        if (normalized.contains("setting") || normalized.contains("सेटिंग")) {
            val settingsIntent = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return if (tryStartActivity(settingsIntent)) {
                DeviceActionResult(
                    success = true,
                    actionLabel = "Opened Settings",
                    detail = "जी Rehan Boss! Settings khol diya hai."
                )
            } else {
                DeviceActionResult(
                    success = false,
                    actionLabel = "Failed to open Settings",
                    detail = "Rehan Boss, Android Settings open nahi ho paya."
                )
            }
        }

        if (normalized.contains("whatsapp")) {
            val pkg = when {
                isPackageLaunchable(PKG_WHATSAPP) -> PKG_WHATSAPP
                isPackageLaunchable(PKG_WHATSAPP_BUSINESS) -> PKG_WHATSAPP_BUSINESS
                else -> PKG_WHATSAPP
            }
            return launchByPackage("WhatsApp", pkg)
        }

        val resolvedTarget = when {
            normalized.contains("youtube music") || normalized.contains("yt music") ->
                "YouTube Music" to PKG_YOUTUBE_MUSIC
            normalized.contains("youtube") ->
                "YouTube" to PKG_YOUTUBE
            normalized.contains("chrome") || normalized.contains("browser") ->
                "Chrome" to PKG_CHROME
            normalized.contains("gmail") || normalized.contains("mail") || normalized.contains("email") ->
                "Gmail" to PKG_GMAIL
            normalized.contains("spotify") ->
                "Spotify" to PKG_SPOTIFY
            else -> null
        }

        if (resolvedTarget != null) {
            val (label, pkg) = resolvedTarget
            return launchByPackage(label, pkg)
        }

        val dynamicMatch = findInstalledLauncherApp(normalized)
        if (dynamicMatch != null) {
            val (label, pkg) = dynamicMatch
            return launchByPackage(label, pkg)
        }

        return DeviceActionResult(
            success = false,
            actionLabel = "App not found",
            detail = "Rehan Boss, '$appName' is phone par install nahi mila."
        )
    }

    fun placePhoneCall(contact: ContactCandidate): DeviceActionResult {
        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val telUri = Uri.parse("tel:${Uri.encode(contact.phoneNumber)}")
        val pm = context.packageManager

        if (hasCallPermission) {
            val callIntent = Intent(Intent.ACTION_CALL, telUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (callIntent.resolveActivity(pm) != null && tryStartActivity(callIntent)) {
                return DeviceActionResult(
                    success = true,
                    actionLabel = "Calling ${contact.name}",
                    detail = "जी Rehan Boss! ${contact.name} ko call laga rahi hoon."
                )
            }
        }

        val dialIntent = Intent(Intent.ACTION_DIAL, telUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (dialIntent.resolveActivity(pm) != null && tryStartActivity(dialIntent)) {
            val reason = if (!hasCallPermission) {
                "Call permission na hone ki wajah se maine ${contact.name} ka number Dialer mein khol diya hai, Rehan Boss. Tap karke call kar lein!"
            } else {
                "Rehan Boss, direct call start nahi ho payi toh maine ${contact.name} ka number Dialer mein khol diya hai."
            }
            return DeviceActionResult(
                success = true,
                actionLabel = "Opened Dialer for ${contact.name}",
                detail = reason
            )
        }

        return DeviceActionResult(
            success = false,
            actionLabel = "Call failed",
            detail = "Sorry Rehan Boss, is device par Phone call ya Dialer app available nahi hai."
        )
    }

    suspend fun sendRealSms(
        contact: ContactCandidate,
        message: String
    ): DeviceActionResult = withContext(Dispatchers.Main) {
        val hasSmsPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (hasSmsPermission) {
            val smsManager = getSmsManagerInstance()
            if (smsManager != null) {
                val verifiedResult = sendDirectVerifiedSms(smsManager, contact, message)
                if (verifiedResult != null) {
                    return@withContext verifiedResult
                }
            }
        }

        // Fallback to default Android SMS messaging app with pre-filled recipient & body
        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(contact.phoneNumber)}")).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (smsIntent.resolveActivity(context.packageManager) != null && tryStartActivity(smsIntent)) {
            val msg = if (!hasSmsPermission) {
                "Rehan Boss, SEND_SMS permission nahi hai, isliye maine Messaging app mein ${contact.name} ke liye message '$message' ready kar diya hai. Send tap kar dein!"
            } else {
                "Rehan Boss, direct SMS send nahi ho paya, par Messaging app mein ${contact.name} ke liye message ready kar diya hai."
            }
            return@withContext DeviceActionResult(
                success = true,
                actionLabel = "Prepared SMS in Messages",
                detail = msg
            )
        }

        return@withContext DeviceActionResult(
            success = false,
            actionLabel = "SMS failed",
            detail = "Sorry Rehan Boss, is device par SMS bhejne ki suvidha ya messaging app available nahi mila."
        )
    }

    private suspend fun sendDirectVerifiedSms(
        smsManager: SmsManager,
        contact: ContactCandidate,
        message: String
    ): DeviceActionResult? {
        val actionName = "com.example.ZOYA_SMS_SENT_${UUID.randomUUID()}"
        val resultDeferred = CompletableDeferred<Int>()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (!resultDeferred.isCompleted) {
                    resultDeferred.complete(resultCode)
                }
            }
        }

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val sentPendingIntent = PendingIntent.getBroadcast(context, 0, Intent(actionName), flags)

        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(actionName),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        return try {
            val parts = smsManager.divideMessage(message)
            if (parts.size > 1) {
                val sentIntents = ArrayList<PendingIntent>(parts.size).apply {
                    repeat(parts.size) { add(sentPendingIntent) }
                }
                smsManager.sendMultipartTextMessage(contact.phoneNumber, null, parts, sentIntents, null)
            } else {
                smsManager.sendTextMessage(contact.phoneNumber, null, message, sentPendingIntent, null)
            }

            val code = withTimeoutOrNull(12_000L) { resultDeferred.await() }
            when (code) {
                Activity.RESULT_OK -> DeviceActionResult(
                    success = true,
                    actionLabel = "SMS Sent to ${contact.name}",
                    detail = "जी Rehan Boss! ${contact.name} ko message '$message' successfully bhej diya gaya hai."
                )
                null -> DeviceActionResult(
                    success = false,
                    actionLabel = "SMS unverified",
                    detail = "Rehan Boss, network ki taraf se SMS delivery confirmation nahi mila. Kripya Messages app check kar lein."
                )
                else -> DeviceActionResult(
                    success = false,
                    actionLabel = "SMS failed ($code)",
                    detail = "Sorry Rehan Boss, network/SIM error ($code) ki wajah se ${contact.name} ko SMS nahi ja paya."
                )
            }
        } catch (_: SecurityException) {
            null
        } catch (e: Exception) {
            DeviceActionResult(
                success = false,
                actionLabel = "SMS error",
                detail = "Rehan Boss, SMS bhejte waqt error aaya: ${e.localizedMessage ?: "Unknown"}"
            )
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    @Suppress("DEPRECATION")
    private fun getSmsManagerInstance(): SmsManager? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                SmsManager.getDefault()
            }
        }.getOrNull()
    }

    fun playMusic(query: String, appPreference: String?): DeviceActionResult {
        val cleanQuery = query.trim().ifEmpty { "Top Hindi Songs" }
        val pref = appPreference?.trim()?.lowercase().orEmpty()
        val pm = context.packageManager

        val preferSpotify = pref.contains("spotify")
        val preferYtMusic = pref.contains("youtube_music") || pref.contains("youtube music") || pref.contains("yt music")
        val preferYoutube = pref == "youtube"

        if (preferSpotify) {
            if (isPackageLaunchable(PKG_SPOTIFY)) {
                val spotifyIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                    setPackage(PKG_SPOTIFY)
                    putExtra(SearchManager.QUERY, cleanQuery)
                    putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (tryStartActivity(spotifyIntent)) {
                    return DeviceActionResult(
                        success = true,
                        actionLabel = "Playing on Spotify",
                        detail = "जी Rehan Boss! Spotify par '$cleanQuery' chala rahi hoon."
                    )
                }
            }
            return DeviceActionResult(
                success = false,
                actionLabel = "Spotify unavailable",
                detail = "Rehan Boss, Spotify is phone par install nahi hai."
            )
        }

        if (!preferYoutube && isPackageLaunchable(PKG_YOUTUBE_MUSIC)) {
            val ytMusicPlayIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                setPackage(PKG_YOUTUBE_MUSIC)
                putExtra(SearchManager.QUERY, cleanQuery)
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (ytMusicPlayIntent.resolveActivity(pm) != null && tryStartActivity(ytMusicPlayIntent)) {
                return DeviceActionResult(
                    success = true,
                    actionLabel = "Playing on YouTube Music",
                    detail = "जी Rehan Boss! अभी गाना खोजती हूँ। YouTube Music पर '$cleanQuery' चला रही हूँ।"
                )
            }
        }

        if (isPackageLaunchable(PKG_YOUTUBE)) {
            val ytSearchIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage(PKG_YOUTUBE)
                putExtra(SearchManager.QUERY, cleanQuery)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (ytSearchIntent.resolveActivity(pm) != null && tryStartActivity(ytSearchIntent)) {
                return DeviceActionResult(
                    success = true,
                    actionLabel = "YouTube Search",
                    detail = "जी Rehan Boss! अभी गाना खोजती हूँ।"
                )
            }

            val ytUriIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(cleanQuery)}")
            ).apply {
                setPackage(PKG_YOUTUBE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (ytUriIntent.resolveActivity(pm) != null && tryStartActivity(ytUriIntent)) {
                return DeviceActionResult(
                    success = true,
                    actionLabel = "YouTube Search",
                    detail = "जी Rehan Boss! अभी गाना खोजती हूँ।"
                )
            }
        }

        if (!preferYtMusic) {
            val webUrl = "https://www.youtube.com/results?search_query=${Uri.encode(cleanQuery)}"
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (browserIntent.resolveActivity(pm) != null && tryStartActivity(browserIntent)) {
                return DeviceActionResult(
                    success = true,
                    actionLabel = "Opened in Browser",
                    detail = "जी Rehan Boss! अभी गाना खोजती हूँ — browser में '$cleanQuery' खोल दिया है।"
                )
            }
        }

        return DeviceActionResult(
            success = false,
            actionLabel = "Music app not found",
            detail = "Rehan Boss, is device par YouTube, YouTube Music, ya browser available nahi mila jo music chala sake."
        )
    }

    fun controlMusic(action: MediaControlAction): DeviceActionResult {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return DeviceActionResult(
                success = false,
                actionLabel = "Audio service unavailable",
                detail = "Rehan Boss, device AudioManager access nahi ho paya."
            )

        val wasMusicActive = audioManager.isMusicActive

        val keyCode = when (action) {
            MediaControlAction.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
            MediaControlAction.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MediaControlAction.RESUME -> KeyEvent.KEYCODE_MEDIA_PLAY
            MediaControlAction.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaControlAction.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }

        if (action == MediaControlAction.PAUSE && !wasMusicActive) {
            dispatchMediaKey(audioManager, keyCode)
            return DeviceActionResult(
                success = false,
                actionLabel = "No active playback",
                detail = "Rehan Boss, abhi koi gaana chalta hua detect nahi hua, par maine pause signal bhej diya hai."
            )
        }

        dispatchMediaKey(audioManager, keyCode)

        return when (action) {
            MediaControlAction.PAUSE -> DeviceActionResult(
                success = true,
                actionLabel = "Music Paused",
                detail = "जी Rehan Boss, gaana pause kar diya hai."
            )
            MediaControlAction.PLAY, MediaControlAction.RESUME -> DeviceActionResult(
                success = true,
                actionLabel = "Music Resumed",
                detail = if (wasMusicActive) {
                    "जी Rehan Boss, music pehle se chal raha hai!"
                } else {
                    "जी Rehan Boss, last active media player ko resume signal bhej diya hai."
                }
            )
            MediaControlAction.NEXT -> DeviceActionResult(
                success = true,
                actionLabel = "Next Track",
                detail = "जी Rehan Boss, next song par switch kar rahi hoon."
            )
            MediaControlAction.PREVIOUS -> DeviceActionResult(
                success = true,
                actionLabel = "Previous Track",
                detail = "जी Rehan Boss, pichhla gaana laga rahi hoon."
            )
        }
    }

    private fun dispatchMediaKey(audioManager: AudioManager, keyCode: Int) {
        val now = SystemClock.uptimeMillis()
        val downEvent = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0)
        val upEvent = KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0)
        audioManager.dispatchMediaKeyEvent(downEvent)
        audioManager.dispatchMediaKeyEvent(upEvent)
    }

    private fun launchByPackage(label: String, packageName: String): DeviceActionResult {
        val pm = context.packageManager
        val launchIntent = pm.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        if (launchIntent == null) {
            return DeviceActionResult(
                success = false,
                actionLabel = "$label not installed",
                detail = "Sorry Rehan Boss, $label is device par install nahi hai."
            )
        }

        return if (tryStartActivity(launchIntent)) {
            DeviceActionResult(
                success = true,
                actionLabel = "Opened $label",
                detail = "जी Rehan Boss! $label khol diya hai."
            )
        } else {
            DeviceActionResult(
                success = false,
                actionLabel = "Failed to open $label",
                detail = "Rehan Boss, $label launch karne mein Android system error aaya."
            )
        }
    }

    private fun isPackageLaunchable(packageName: String): Boolean {
        return try {
            context.packageManager.getLaunchIntentForPackage(packageName) != null
        } catch (_: Exception) {
            false
        }
    }

    private fun findInstalledLauncherApp(query: String): Pair<String, String>? {
        if (query.length < 3) return null
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = runCatching {
            pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        }.getOrElse { emptyList() }

        for (resolveInfo in apps) {
            val label = resolveInfo.loadLabel(pm)?.toString().orEmpty()
            val pkg = resolveInfo.activityInfo?.packageName ?: continue
            if (label.lowercase().contains(query)) {
                return label to pkg
            }
        }
        return null
    }

    private fun tryStartActivity(intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }
}
