package io.github.vocalane.audio

import io.github.vocalane.R
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import java.io.ByteArrayOutputStream
import kotlin.concurrent.thread

/**
 * Records 16 kHz mono 16-bit PCM from [mic]. With [ownFocus] false the caller already holds the audio focus.
 * The caller must check RECORD_AUDIO before creating it.
 */
class CarVoiceRecorder(
    private val context: Context,
    private val mic: VoiceMic,
    private val ownFocus: Boolean = true,
    /** False when the caller has already played its own start tone. */
    private val startTone: Boolean = true
) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val pcm = ByteArrayOutputStream()
    private var focus: AudioFocusRequest? = null
    private var worker: Thread? = null

    @Volatile
    private var running = false

    /** Why capture stopped by itself. */
    sealed interface End {
        /** The driver stopped talking; [heardSpeech] is false when nobody spoke at all. */
        data class Silence(val heardSpeech: Boolean) : End
        data object MaxLength : End
        /** Another app (e.g. a phone call) took the audio. */
        data class Interrupted(val message: String) : End
    }

    /** Starts capturing. [onEnded] runs on a worker thread if capture stops by itself. */
    fun start(maxMs: Long, onEnded: (End) -> Unit) {
        if (ownFocus) requestFocus(onEnded)
        if (startTone) beep()
        val maxBytes = maxMs * sampleRate * 2 / 1000
        mic.start()
        running = true
        val silence = mic.silenceDetector()
        worker = thread(name = "car-mic") {
            val buffer = ByteArray(VoiceMic.BUFFER_SIZE)
            while (running) {
                val read = mic.read(buffer)
                if (read < 0) {
                    interrupt(onEnded)
                    break
                }
                if (read > 0) synchronized(pcm) { pcm.write(buffer, 0, read) }
                // Our own start tone, heard from the car's speakers, isn't the driver talking.
                val tone = read > 0 && synchronized(pcm) { pcm.size() } < sampleRate * 2 * StartTone.MAX_LATE_MS / 1000 &&
                    StartTone.isTone(buffer, 0, read / 2, sampleRate)
                val end = when {
                    synchronized(pcm) { pcm.size() } >= maxBytes -> End.MaxLength
                    read > 0 && !tone && silence.feed(buffer, read) -> End.Silence(silence.heardSpeech)
                    else -> null
                }
                if (end != null && running) {
                    if (io.github.vocalane.BuildConfig.DEBUG) {
                        android.util.Log.i("VocalaneRecorder", "end=$end peak=${silence.peak.toInt()} noise=${silence.noiseLevel.toInt()}")
                    }
                    running = false
                    onEnded(end)
                }
            }
        }
    }

    private fun requestFocus(onEnded: (End) -> Unit) {
        val attributes = AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                    interrupt(onEnded)
                }
            }
            .build()
        check(audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            context.getString(R.string.car_audio_busy)
        }
        focus = request
    }

    private fun interrupt(onEnded: (End) -> Unit) {
        if (!running) return
        running = false
        onEnded(End.Interrupted(context.getString(R.string.car_rec_interrupted)))
    }

    /** Stops capture and returns the PCM recorded so far. Safe to call more than once. */
    fun stop(): ByteArray {
        running = false
        try {
            mic.stop()
        } catch (_: RuntimeException) {
            // Already stopped.
        }
        worker?.join(1_500)
        worker = null
        mic.release()
        focus?.let(audioManager::abandonAudioFocusRequest)
        focus = null
        return synchronized(pcm) { pcm.toByteArray() }
    }

    val sampleRate: Int get() = VoiceMic.SAMPLE_RATE

    /** Short tone so the driver knows when to start talking. */
    private fun beep() {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
            Thread.sleep(220)
            tone.release()
        } catch (_: RuntimeException) {
            // No tone available: recording still works.
        }
    }
}
