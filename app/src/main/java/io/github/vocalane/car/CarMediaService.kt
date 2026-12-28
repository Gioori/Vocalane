package io.github.vocalane.car

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaDescription
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.service.media.MediaBrowserService
import android.util.Log
import io.github.vocalane.BuildConfig
import io.github.vocalane.MainActivity
import io.github.vocalane.R
import io.github.vocalane.VocalaneApplication
import io.github.vocalane.data.Consent
import io.github.vocalane.audio.CarVoiceRecorder
import io.github.vocalane.audio.PhoneMic
import io.github.vocalane.audio.SilentTrack
import io.github.vocalane.audio.StartTone
import io.github.vocalane.audio.VoiceAnswer
import io.github.vocalane.audio.VoiceMic
import io.github.vocalane.audio.VoiceNoteEncoder
import io.github.vocalane.audio.louder
import io.github.vocalane.whatsapp.CarChatList
import io.github.vocalane.whatsapp.ConversationStore
import io.github.vocalane.whatsapp.FavoritesStore
import io.github.vocalane.whatsapp.IncomingConversation
import io.github.vocalane.whatsapp.SendCoordinator
import io.github.vocalane.whatsapp.SendStatus
import io.github.vocalane.whatsapp.VoiceReplySender
import io.github.vocalane.whatsapp.WhatsAppIds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Vocalane as a media app, the only kind Android Auto accepts in a real car when installed by hand.
 * Chats are the "tracks": choosing one records a voice note, asks for confirmation out loud and sends it.
 *
 * Android Auto may press Play by itself when the phone connects, so Play alone never records or sends.
 */
class CarMediaService : MediaBrowserService() {
    private enum class Stage { IDLE, STARTING, RECORDING, CONFIRM, REPLAYING, SENDING }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val assistantLazy = lazy {
        CarVoiceAssistant(this, AudioAttributes.USAGE_MEDIA, ownFocus = false) { PhoneMic(ANSWER_GAIN) }
    }
    private val assistant by assistantLazy
    private lateinit var session: MediaSession

    private var stage = Stage.IDLE
    private var chat: IncomingConversation? = null
    private var recorder: CarVoiceRecorder? = null
    private var pending: ByteArray? = null
    private var sampleRate = 16_000
    private var dialog: Job? = null
    private var listening = false
    private var onlineSpeech = false
    private val music by lazy { MusicResumer(this) }

    private val silence = SilentTrack()

    // The full request, like a music player: with a transient one some cars only lower their radio, or leave it on.
    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            )
            .setOnAudioFocusChangeListener { change ->
                val lost = change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                // The speech recognizer may take the audio for itself while it listens for the answer.
                if (lost && !(listening && change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)) hold()
            }
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        session = MediaSession(this, "Vocalane").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { if (stage == Stage.CONFIRM) replay() else if (stage == Stage.IDLE) idle() }
                override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
                    chats().firstOrNull { ITEM + it.key == mediaId }?.let(::begin)
                }
                override fun onPause() = hold()
                override fun onStop() = cancelNote(speak = false)
                override fun onCustomAction(action: String, extras: Bundle?) {
                    when (action) {
                        SEND -> sendTapped()
                        REPLAY -> replay()
                        CANCEL -> cancelNote(speak = true)
                        RETRY -> chat?.let(::begin)
                    }
                }
            })
            isActive = true
        }
        sessionToken = session.sessionToken
        idle()
        scope.launch {
            (application as VocalaneApplication).settings.values.collect { onlineSpeech = it.onlineSpeech }
        }
        scope.launch {
            combine(
                ConversationStore.conversations, FavoritesStore.favorites,
                ConversationStore.listenerConnected, SendCoordinator.accessibilityConnected
            ) { _, _, _, _ -> }.drop(1).collect {
                notifyChildrenChanged(RECENT)
                notifyChildrenChanged(FAVORITES)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ARM -> {
                mutableArmed.value = goForeground()
                if (!armed.value) stopSelf()
            }
            DISARM -> {
                mutableArmed.value = false
                cancelNote(speak = false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        mutableArmed.value = false
        scope.cancel()
        recorder?.stop()
        silence.stop()
        audio.abandonAudioFocusRequest(focus)
        if (assistantLazy.isInitialized()) assistant.shutdown()
        session.release()
        super.onDestroy()
    }

    // ---- Chat list ----

    /** This service shows chats and turns the microphone on: only Android Auto and Vocalane may connect. */
    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot? {
        val real = packageManager.getPackagesForUid(clientUid)?.contains(clientPackageName) == true
        val allowed = real && (clientUid == Process.myUid() || clientPackageName == ANDROID_AUTO)
        return if (allowed) BrowserRoot(ROOT, null) else null
    }

    override fun onLoadChildren(parentId: String, result: Result<List<MediaBrowser.MediaItem>>) {
        result.sendResult(
            when (parentId) {
                ROOT -> listOf(tab(RECENT, R.string.recent), tab(FAVORITES, R.string.car_favorites))
                RECENT -> problem()?.let { listOf(notice(it)) }
                    ?: recents().map { item(it, false) }.ifEmpty { listOf(notice(getString(R.string.car_no_chats))) }
                FAVORITES -> problem()?.let { listOf(notice(it)) }
                    ?: favorites().map { item(it, true) }.ifEmpty { listOf(notice(getString(R.string.car_no_chats))) }
                else -> emptyList()
            }
        )
    }

    private fun recents() = ConversationStore.conversations.value.take(MAX_ROWS)

    private fun favorites(): List<IncomingConversation> {
        val whatsApp = WhatsAppIds.PACKAGES.firstOrNull { pkg ->
            try {
                packageManager.getPackageInfo(pkg, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        } ?: "com.whatsapp"
        return FavoritesStore.favorites.value.map { CarChatList.asConversation(it, whatsApp) }
    }

    private fun chats() = recents() + favorites()

    private fun problem(): String? = when {
        !Consent.accepted.value -> getString(R.string.car_need_consent)
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
            getString(R.string.car_need_mic)
        !ConversationStore.listenerConnected.value -> getString(R.string.car_need_notifications)
        !SendCoordinator.accessibilityConnected.value -> getString(R.string.car_need_accessibility)
        else -> null
    }

    private fun tab(id: String, title: Int) = MediaBrowser.MediaItem(
        MediaDescription.Builder().setMediaId(id).setTitle(getString(title)).build(), MediaBrowser.MediaItem.FLAG_BROWSABLE
    )

    private fun item(conversation: IncomingConversation, favorite: Boolean) = MediaBrowser.MediaItem(
        MediaDescription.Builder()
            .setMediaId(ITEM + conversation.key)
            .setTitle(conversation.chatName)
            .setSubtitle(
                if (favorite) getString(R.string.car_tap_to_send)
                else timeAgo(System.currentTimeMillis() - conversation.receivedAt).let { (text, count) -> getString(text, count) }
            )
            .setIconBitmap(CarIcons.avatarBitmap(conversation.chatName, favorite))
            .build(),
        MediaBrowser.MediaItem.FLAG_PLAYABLE
    )

    /** A row that only explains something: its id matches no chat, so choosing it does nothing. */
    private fun notice(text: String) = MediaBrowser.MediaItem(
        MediaDescription.Builder().setMediaId("notice").setTitle(text).build(), MediaBrowser.MediaItem.FLAG_PLAYABLE
    )

    // ---- Voice note ----

    private fun begin(conversation: IncomingConversation) {
        if (stage == Stage.SENDING) return
        discard()
        chat = conversation
        problem()?.let { return fail(it) }
        if (!armed.value && !goForeground()) return fail(getString(R.string.media_prepare_first))
        music.remember()
        session.isActive = true
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            return fail(getString(R.string.car_audio_busy))
        }
        silence.start()
        stage = Stage.STARTING
        show(getString(R.string.media_wait_tone), PlaybackState.STATE_PLAYING, CANCEL)
        dialog = scope.launch {
            assistant.play(StartTone.pcm(VoiceMic.SAMPLE_RATE), VoiceMic.SAMPLE_RATE)
            record()
        }
    }

    private fun record() {
        stage = Stage.RECORDING
        try {
            val rec = CarVoiceRecorder(this, PhoneMic(), ownFocus = false, startTone = false)
            recorder = rec
            sampleRate = rec.sampleRate
            rec.start(MAX_MS) { end -> scope.launch { if (recorder === rec) recorded(end) } }
            show(getString(R.string.media_recording), PlaybackState.STATE_PLAYING, SEND, CANCEL)
        } catch (error: RuntimeException) {
            Log.w(TAG, "microphone", error)
            fail(getString(R.string.media_mic_unavailable))
        }
    }

    private suspend fun recorded(end: CarVoiceRecorder.End) {
        val pcm = takeRecording() ?: return
        when {
            end is CarVoiceRecorder.End.Silence && !end.heardSpeech -> fail(getString(R.string.car_no_voice))
            tooShort(pcm) -> fail(getString(R.string.car_too_short))
            else -> {
                pending = pcm
                stage = Stage.CONFIRM
                if (end is CarVoiceRecorder.End.Interrupted) waitForTap() else askToSend()
            }
        }
    }

    private suspend fun takeRecording(): ByteArray? {
        val rec = recorder ?: return null
        recorder = null
        return withContext(Dispatchers.IO) { louder(StartTone.removeFrom(rec.stop(), sampleRate)) }
    }

    private fun askToSend() {
        val name = chat?.chatName ?: return
        dialog?.cancel()
        dialog = scope.launch {
            for (attempt in 0..1) {
                show(getString(R.string.car_confirm_question, name), PlaybackState.STATE_PLAYING, SEND, REPLAY, CANCEL)
                assistant.say(getString(if (attempt == 0) R.string.car_confirm_question else R.string.car_confirm_retry, name))
                if (!assistant.canListen(onlineSpeech)) return@launch waitForTap()
                delay(300)
                show(getString(R.string.car_listening), PlaybackState.STATE_PLAYING, SEND, REPLAY, CANCEL)
                listening = true
                val heard = try {
                    assistant.listen(online = onlineSpeech)
                } catch (error: RuntimeException) {
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    Log.w(TAG, "answer", error)
                    null
                } finally {
                    listening = false
                }
                when (VoiceAnswer.match(heard.orEmpty())) {
                    VoiceAnswer.Answer.YES -> return@launch send()
                    VoiceAnswer.Answer.NO -> return@launch cancelNote(speak = true)
                    VoiceAnswer.Answer.REPLAY -> return@launch replay()
                    null -> Unit
                }
            }
            waitForTap()
        }
    }

    /** Pause, a phone call or another app: go quiet and keep the voice note until the driver taps. */
    private fun hold() {
        silence.stop()
        when (stage) {
            Stage.STARTING -> cancelNote(speak = false)
            Stage.RECORDING -> scope.launch { recorded(CarVoiceRecorder.End.Interrupted("")) }
            Stage.CONFIRM, Stage.REPLAYING -> {
                dialog?.cancel()
                waitForTap()
            }
            Stage.IDLE, Stage.SENDING -> Unit
        }
    }

    private fun waitForTap() {
        stage = Stage.CONFIRM
        show(getString(R.string.media_tap_hint), PlaybackState.STATE_PAUSED, SEND, REPLAY, CANCEL)
    }

    private fun replay() {
        val pcm = pending ?: return
        if (stage != Stage.CONFIRM) return
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        dialog?.cancel()
        silence.start()
        stage = Stage.REPLAYING
        show(getString(R.string.car_replaying), PlaybackState.STATE_PLAYING, SEND, CANCEL)
        dialog = scope.launch {
            assistant.play(pcm, sampleRate)
            stage = Stage.CONFIRM
            askToSend()
        }
    }

    private fun sendTapped() {
        when (stage) {
            Stage.RECORDING -> scope.launch {
                val pcm = takeRecording() ?: return@launch
                if (tooShort(pcm)) return@launch fail(getString(R.string.car_too_short))
                pending = pcm
                send()
            }
            Stage.CONFIRM, Stage.REPLAYING -> send()
            Stage.IDLE, Stage.STARTING, Stage.SENDING -> Unit
        }
    }

    private fun send() {
        val pcm = pending ?: return
        val conversation = chat ?: return
        if (stage == Stage.SENDING) return
        stage = Stage.SENDING
        pending = null
        show(getString(R.string.car_sending), PlaybackState.STATE_BUFFERING)
        scope.launch {
            val problem = try {
                deliver(conversation, pcm)
            } catch (error: java.io.IOException) {
                Log.w(TAG, "send", error)
                getString(R.string.send_failed)
            } catch (error: IllegalStateException) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                Log.w(TAG, "send", error)
                getString(R.string.send_failed)
            }
            if (problem != null) fail(problem) else finish(getString(R.string.car_sent_to, conversation.chatName), true)
        }
        dialog?.cancel()
    }

    /** Null when WhatsApp took the voice note, otherwise what went wrong. */
    private suspend fun deliver(conversation: IncomingConversation, pcm: ByteArray): String? {
        val note = withContext(Dispatchers.IO) {
            VoiceNoteEncoder.encode(pcm, sampleRate, File(filesDir, "replies"))
        }
        val job = VoiceReplySender(this).send(conversation, note.file, note.mime)
        val result = SendCoordinator.status.first { status ->
            when (status) {
                is SendStatus.Sent -> job != null && status.jobId == job.id
                is SendStatus.Failed -> job == null || status.jobId == job.id
                else -> false
            }
        }
        // WhatsApp may still be copying the file: give it time, then leave no trace of the voice note.
        scope.launch {
            delay(DELETE_AFTER_MS)
            note.file.delete()
        }
        return (result as? SendStatus.Failed)?.reason
    }

    private fun cancelNote(speak: Boolean) {
        if (stage == Stage.IDLE || stage == Stage.SENDING) return
        discard()
        finish(getString(R.string.car_cancelled), speak)
    }

    private fun fail(reason: String) {
        discard()
        finish(reason, true, RETRY)
    }

    private fun discard() {
        val rec = recorder
        recorder = null
        rec?.stop()
        pending = null
        listening = false
        stage = Stage.IDLE
        dialog?.cancel()
    }

    /** Shows and, if [speak], says how it ended, then gives the audio back to the radio or the music. */
    private fun finish(text: String, speak: Boolean, vararg actions: String) {
        stage = Stage.IDLE
        val shown = if (chat == null) emptyArray() else actions
        show(text, PlaybackState.STATE_PAUSED, *shown)
        dialog = scope.launch {
            if (speak) assistant.say(text)
            silence.stop()
            audio.abandonAudioFocusRequest(focus)
            if (!armed.value) stopForeground(STOP_FOREGROUND_REMOVE)
            if (shown.isEmpty()) {
                // Leave the player: Android Auto and the steering wheel keys go back to the music.
                chat = null
                idle()
                session.isActive = false
            }
            music.resume()
        }
    }

    private fun tooShort(pcm: ByteArray) = pcm.size < sampleRate * 2 // under one second

    // ---- Display ----

    /** Nothing "playing": Android Auto then opens Vocalane on the chat list instead of the player. */
    private fun idle() {
        session.setMetadata(null)
        session.setPlaybackState(
            PlaybackState.Builder().setActions(ACTIONS)
                .setState(PlaybackState.STATE_NONE, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build()
        )
    }

    private fun show(text: String, state: Int, vararg custom: String) {
        if (BuildConfig.DEBUG) Log.i(TAG, "$stage state=$state")
        val name = chat?.chatName
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, text)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, name ?: "Vocalane")
                .apply { if (name != null) putBitmap(MediaMetadata.METADATA_KEY_ART, CarIcons.avatarBitmap(name, false)) }
                .build()
        )
        val playback = PlaybackState.Builder()
            .setState(state, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
            .setActions(ACTIONS)
        custom.forEach { action ->
            val (label, icon) = when (action) {
                SEND -> R.string.car_send to R.drawable.ic_send
                REPLAY -> R.string.car_replay to R.drawable.ic_replay
                RETRY -> R.string.retry to R.drawable.ic_microphone
                else -> R.string.cancel to R.drawable.ic_close
            }
            playback.addCustomAction(action, getString(label), icon)
        }
        session.setPlaybackState(playback.build())
    }

    // ---- Microphone while the phone is locked ----

    private fun goForeground(): Boolean = try {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.media_mic_ready), NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val off = PendingIntent.getService(this, 1, intent(this, DISARM), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_microphone)
            .setContentTitle(getString(R.string.media_mic_ready))
            .setContentText(getString(R.string.media_mic_ready_detail))
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, getString(R.string.media_turn_off), off).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(
                NOTIFICATION, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION, notification)
        }
        true
    } catch (error: RuntimeException) {
        // Android refuses the microphone to a service started while the app isn't on the phone's screen.
        Log.w(TAG, "foreground", error)
        false
    }

    companion object {
        private const val TAG = "VocalaneMedia"
        private const val ANDROID_AUTO = "com.google.android.projection.gearhead"
        private const val CHANNEL = "car_mic"
        private const val NOTIFICATION = 20
        private const val ROOT = "root"
        private const val RECENT = "recent"
        private const val FAVORITES = "favorites"
        private const val ITEM = "chat:"
        private const val SEND = "send"
        private const val REPLAY = "replay"
        private const val CANCEL = "cancel"
        private const val RETRY = "retry"
        private const val MAX_ROWS = 12
        private const val ANSWER_GAIN = 5.0
        private const val ACTIONS = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
            PlaybackState.ACTION_PLAY_FROM_MEDIA_ID
        private const val MAX_MS = 120_000L
        private const val DELETE_AFTER_MS = 120_000L
        private const val ARM = "arm"
        private const val DISARM = "disarm"

        private val mutableArmed = MutableStateFlow(false)
        /** True while the microphone is ready to be used from the car with the phone locked. */
        val armed: StateFlow<Boolean> = mutableArmed.asStateFlow()

        private fun intent(context: Context, action: String) =
            Intent(context, CarMediaService::class.java).setAction(action)

        /** Call with Vocalane visible on the phone and the microphone permission granted. */
        fun arm(context: Context) {
            context.startForegroundService(intent(context, ARM))
        }

        fun disarm(context: Context) {
            context.startService(intent(context, DISARM))
        }
    }
}

/** Text and number for "Just now", "5 min ago", "3 h ago" or "2 d ago". */
internal fun timeAgo(elapsedMs: Long): Pair<Int, Int> {
    val minutes = (elapsedMs / 60_000).toInt()
    return when {
        minutes < 1 -> R.string.time_now to 0
        minutes < 60 -> R.string.time_minutes to minutes
        minutes < 24 * 60 -> R.string.time_hours to minutes / 60
        else -> R.string.time_days to minutes / (24 * 60)
    }
}
