package io.github.vocalane

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.car.app.connection.CarConnection
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vocalane.data.ThemeMode
import io.github.vocalane.sharing.ShareTarget
import io.github.vocalane.sharing.WhatsAppShareManager
import io.github.vocalane.ui.VocalaneScreen
import io.github.vocalane.ui.VocalaneTheme
import io.github.vocalane.viewmodel.RecordingViewModel

class MainActivity : ComponentActivity() {
    private val model: RecordingViewModel by viewModels()
    private val sharing by lazy { WhatsAppShareManager(this) }
    private var microphoneGranted by mutableStateOf(false)
    private var notificationsGranted by mutableStateOf(false)
    private var resumeCapture = false
    private var notificationBeforeRecording = false
    private var resumed = false
    private var carStatus by mutableStateOf("")

    private val microphoneRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        microphoneGranted = granted
        if (granted) {
            if (resumed) model.start(this) else resumeCapture = true
        } else {
            model.report(getString(R.string.perm_mic_denied))
        }
    }

    private val notificationRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsGranted = granted
        if (notificationBeforeRecording) {
            notificationBeforeRecording = false
            requestMicrophoneForCapture()
        }
        if (!granted) model.report(getString(R.string.notif_off))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        carStatus = getString(R.string.car_status_checking)
        CarConnection(this).type.observe(this) { type ->
            carStatus = when (type) {
                CarConnection.CONNECTION_TYPE_PROJECTION -> getString(R.string.car_status_on)
                CarConnection.CONNECTION_TYPE_NATIVE -> "Android Automotive"
                CarConnection.CONNECTION_TYPE_NOT_CONNECTED -> getString(R.string.car_status_off)
                else -> getString(R.string.car_status_unknown)
            }
        }
        setContent {
            val settings by model.settings.collectAsStateWithLifecycle()
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            SideEffect {
                val bars = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            VocalaneTheme(dark) {
                VocalaneScreen(
                    model = model,
                    microphoneGranted = microphoneGranted,
                    carStatus = carStatus,
                    notificationsGranted = notificationsGranted,
                    record = ::requestRecording,
                    stop = { model.end(this, it) },
                    enableNotifications = {
                        if (Build.VERSION.SDK_INT >= 33) {
                            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    availableShares = { ShareTarget.entries.filter(sharing::available) },
                    share = ::share,
                    exit = ::finish
                )
            }
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        resumed = true
        microphoneGranted = granted(Manifest.permission.RECORD_AUDIO)
        notificationsGranted = Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.POST_NOTIFICATIONS)
        model.refreshInputs()
        if (resumeCapture) {
            resumeCapture = false
            model.start(this)
        }
    }

    override fun onPause() {
        resumed = false
        model.player.pause()
        super.onPause()
    }

    private fun granted(permission: String) = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun requestRecording() {
        if (!resumed) return
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
            notificationBeforeRecording = true
            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            requestMicrophoneForCapture()
        }
    }

    private fun requestMicrophoneForCapture() {
        if (granted(Manifest.permission.RECORD_AUDIO)) {
            if (resumed) model.start(this) else resumeCapture = true
        } else {
            microphoneRequest.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun share(target: ShareTarget) {
        model.report(null)
        model.share launch@{ file ->
            if (!sharing.available(target)) {
                model.report(
                    if (target == ShareTarget.CHOOSER) getString(R.string.share_none)
                    else getString(R.string.share_target_unavailable, getString(target.label))
                )
                return@launch
            }
            try {
                startActivity(sharing.launchIntent(file, target))
            } catch (_: ActivityNotFoundException) {
                model.report(getString(R.string.share_app_gone))
            } catch (_: RuntimeException) {
                model.report(getString(R.string.share_failed))
            }
        }
    }
}
