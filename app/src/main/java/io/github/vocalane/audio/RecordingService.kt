package io.github.vocalane.audio

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import io.github.vocalane.VocalaneApplication
import io.github.vocalane.MainActivity
import io.github.vocalane.R
import io.github.vocalane.data.InputMode
import io.github.vocalane.data.Quality
import java.io.File
import java.io.IOException

class RecordingService : Service() {
    private val app get() = application as VocalaneApplication
    private val repository get() = app.recordings
    private val routing by lazy { AudioRoutingManager(this) }
    private val handler = Handler(Looper.getMainLooper())
    private var draft: File? = null
    private var capture: Capture? = null
    private var startedAt = 0L
    private var lastSpaceCheck = 0L
    private var routeId: Int? = null
    private var routeMessage: String? = null
    private var preferredBluetooth = false
    private var hasRouteObservation = false
    private var captureAttempt = 0

    private val tick = object : Runnable {
        override fun run() {
            val active = capture ?: return
            val now = SystemClock.elapsedRealtime()
            try {
                if (active.silenced) {
                    fail(getString(R.string.rec_silenced))
                    return
                }
                if (now - lastSpaceCheck >= 2_000) {
                    lastSpaceCheck = now
                    if (!repository.hasSpace()) {
                        finishRecording(getString(R.string.rec_no_space_end))
                        return
                    }
                }
                val route = active.route
                if (route != null) {
                    if (hasRouteObservation && routeId != null && routeId != route.id) {
                        routeMessage = getString(R.string.rec_route_changed)
                    } else if (!hasRouteObservation && preferredBluetooth && !routing.isBluetooth(route)) {
                        routeMessage = getString(R.string.rec_bt_unavailable)
                    }
                    routeId = route.id
                    hasRouteObservation = true
                }
                app.updateCapture(now - startedAt, active.amplitude, route?.let(routing::label), routeMessage)
                handler.postDelayed(this, 100)
            } catch (_: RuntimeException) {
                fail(getString(R.string.rec_interrupted_check))
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            START -> if (app.state.value.phase == Phase.PREPARING && capture == null) startCapture(intent)
            STOP -> if (app.state.value.phase == Phase.RECORDING) finishRecording()
            CANCEL -> if (app.state.value.phase == Phase.RECORDING) {
                closeCapture()
                app.transition(RecordingState(Phase.CANCELLED))
                stopForegroundAndSelf()
            }
            else -> stopForegroundAndSelf()
        }
        return START_NOT_STICKY
    }

    private fun startCapture(intent: Intent) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            fail(getString(R.string.rec_allow_mic))
            return
        }
        try {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.rec_channel), NotificationManager.IMPORTANCE_LOW)
            )
            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION, notification())
            }
        } catch (_: RuntimeException) {
            fail(getString(R.string.rec_open_app))
            return
        }

        try {
            val file = repository.createDraft()
            draft = file
            val input = if (intent.getBooleanExtra(PHONE, false)) InputMode.PHONE else InputMode.AUTO
            val preferred = routing.preferred(input)
            preferredBluetooth = preferred?.let(routing::isBluetooth) == true
            routeMessage = null
            routeId = null
            hasRouteObservation = false
            val bitrate = if (intent.getBooleanExtra(HIGH, false)) Quality.HIGH.bitrate else Quality.STANDARD.bitrate
            capture = try {
                open(file, bitrate, preferred)
            } catch (error: Exception) {
                if (!preferredBluetooth || error is SecurityException) throw error
                routeMessage = getString(R.string.rec_bt_fallback)
                open(file, bitrate, routing.phone())
            }
            startedAt = SystemClock.elapsedRealtime()
            lastSpaceCheck = startedAt
            if (Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            ) {
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(recording = true))
            }
            app.transition(RecordingState(Phase.RECORDING))
            tick.run()
        } catch (error: IOException) {
            fail(if (repository.hasSpace()) getString(R.string.rec_prepare_failed) else getString(R.string.rec_no_space))
        } catch (_: SecurityException) {
            fail(getString(R.string.rec_mic_denied))
        } catch (_: RuntimeException) {
            fail(getString(R.string.rec_start_failed))
        }
    }

    private fun open(file: File, bitrate: Int, device: android.media.AudioDeviceInfo?): Capture {
        val attempt = ++captureAttempt
        return AudioRecorder(this).start(
            file, bitrate, device,
            onSilenced = { if (attempt == captureAttempt && capture != null) fail(getString(R.string.rec_silenced)) },
            onError = {
                if (attempt == captureAttempt && capture != null) {
                    fail(getString(R.string.rec_codec_error))
                }
            }
        )
    }

    private fun finishRecording(notice: String? = null) {
        val current = app.state.value
        if (!app.transition(current.copy(phase = Phase.STOPPING))) return
        handler.removeCallbacks(tick)
        try {
            if (SystemClock.elapsedRealtime() - startedAt < MIN_DURATION_MS) {
                fail(getString(R.string.rec_too_short))
                return
            }
            val file = checkNotNull(draft)
            checkNotNull(capture).finish()
            releaseCapture()
            val duration = repository.durationMs(file)
            if (duration < MIN_DURATION_MS) {
                fail(getString(R.string.rec_incomplete))
                return
            }
            val ready = repository.commit(file)
            draft = null
            app.transition(RecordingState(Phase.READY_TO_SHARE, duration, message = notice, file = ready))
        } catch (_: Exception) {
            fail(getString(R.string.rec_finalize_failed))
            return
        }
        stopForegroundAndSelf()
    }

    private fun fail(message: String) {
        closeCapture()
        app.transition(RecordingState(Phase.ERROR, message = message))
        stopForegroundAndSelf()
    }

    private fun releaseCapture() {
        val active = capture
        capture = null
        captureAttempt++
        active?.release()
    }

    private fun closeCapture() {
        handler.removeCallbacks(tick)
        runCatching { releaseCapture() }
        draft?.delete()
        draft = null
    }

    private fun stopForegroundAndSelf() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if ((capture != null || draft != null) &&
            app.state.value.phase in setOf(Phase.PREPARING, Phase.RECORDING, Phase.STOPPING)
        ) {
            app.transition(RecordingState(Phase.ERROR, message = getString(R.string.rec_killed)))
        }
        closeCapture()
        super.onDestroy()
    }

    private fun notification(recording: Boolean = false): Notification {
        val options = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), options
        )
        val stop = PendingIntent.getService(this, 1, Intent(this, RecordingService::class.java).setAction(STOP), options)
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_microphone)
            .setContentTitle(if (recording) getString(R.string.recording_now) else getString(R.string.rec_notif_preparing))
            .setContentText(getString(R.string.rec_notif_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setWhen(System.currentTimeMillis())
            .setUsesChronometer(recording)

            .setContentIntent(openApp)
            .addAction(Notification.Action.Builder(null, getString(R.string.rec_notif_stop), stop).build())
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return builder.build()
    }

    companion object {
        private const val CHANNEL = "microphone"
        private const val NOTIFICATION = 20
        const val MIN_DURATION_MS = 1_000L
        private const val START = "io.github.vocalane.START"
        private const val STOP = "io.github.vocalane.STOP"
        private const val CANCEL = "io.github.vocalane.CANCEL"
        private const val PHONE = "phone"
        private const val HIGH = "high"

        fun begin(context: Context, input: InputMode, quality: Quality) {
            val intent = Intent(context, RecordingService::class.java).setAction(START)
                .putExtra(PHONE, input == InputMode.PHONE)
                .putExtra(HIGH, quality == Quality.HIGH)
            context.startForegroundService(intent)
        }

        fun end(context: Context, discard: Boolean = false) {
            context.startService(Intent(context, RecordingService::class.java).setAction(if (discard) CANCEL else STOP))
        }
    }
}
