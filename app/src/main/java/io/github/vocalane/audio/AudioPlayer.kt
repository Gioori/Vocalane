package io.github.vocalane.audio

import io.github.vocalane.R
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.core.net.toUri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class Playback(val playing: Boolean = false, val positionMs: Int = 0, val error: String? = null)

class AudioPlayer(private val context: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private val manager = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener({ if (it < 0) pause() }, handler)
        .setWillPauseWhenDucked(true)
        .build()
    private var hasFocus = false
    private val mutableState = MutableStateFlow(Playback())
    val state = mutableState.asStateFlow()
    private var loadedFile: File? = null
    private var player: MediaPlayer? = null
    private var ready = false

    private val progress = object : Runnable {
        override fun run() {
            val active = player ?: return
            if (!state.value.playing) return
            mutableState.value = Playback(true, active.currentPosition)
            handler.postDelayed(this, 100)
        }
    }

    fun toggle(file: File) {
        if (state.value.playing) {
            pause()
            return
        }
        if (loadedFile == file) {
            if (ready) start()
            return
        }
        clear()
        val next = MediaPlayer()
        player = next
        loadedFile = file
        try {
            next.setAudioAttributes(attributes)
            next.setDataSource(context, file.toUri())
            next.setOnPreparedListener {
                if (player === it) {
                    ready = true
                    start()
                }
            }
            next.setOnCompletionListener {
                if (player === it) {
                    abandonFocus()
                    handler.removeCallbacks(progress)
                    it.seekTo(0)
                    mutableState.value = Playback()
                }
            }
            next.setOnErrorListener { failed, _, _ ->
                if (player === failed) fail()
                true
            }
            next.prepareAsync()
        } catch (_: Exception) {
            fail()
        }
    }

    private fun start() {
        val active = player ?: return
        hasFocus = manager.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!hasFocus) {
            mutableState.value = state.value.copy(error = context.getString(R.string.playback_unavailable))
            return
        }
        try {
            active.start()
            mutableState.value = Playback(true, active.currentPosition)
            handler.post(progress)
        } catch (_: RuntimeException) {
            fail()
        }
    }

    fun pause() {
        if (player != null && !ready) {
            clear()
            return
        }
        handler.removeCallbacks(progress)
        abandonFocus()
        if (!state.value.playing) return
        try {
            player?.pause()
            mutableState.value = Playback(positionMs = player?.currentPosition ?: 0)
        } catch (_: RuntimeException) {
            fail()
        }
    }

    fun seek(positionMs: Long) {
        val active = player ?: return
        if (!ready) return
        val position = positionMs.coerceIn(0L, active.duration.toLong())
        active.seekTo(position, MediaPlayer.SEEK_CLOSEST)
        mutableState.value = state.value.copy(positionMs = position.toInt())
    }

    fun clear() {
        handler.removeCallbacks(progress)
        abandonFocus()
        player?.release()
        player = null
        loadedFile = null
        ready = false
        mutableState.value = Playback()
    }

    private fun abandonFocus() {
        if (!hasFocus) return
        hasFocus = false
        manager.abandonAudioFocusRequest(focus)
    }

    private fun fail() {
        clear()
        mutableState.value = Playback(error = context.getString(R.string.playback_failed))
    }
}
