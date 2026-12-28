package io.github.vocalane.car

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import io.github.vocalane.R
import io.github.vocalane.audio.VoiceAnswer
import io.github.vocalane.audio.VoiceMic
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.coroutines.resume

/**
 * The car-side "assistant": speaks through the car speakers (the phone's text-to-speech, in the app's language),
 * listens for a short answer on the microphone, and plays a recording back. With [ownFocus] false the caller
 * already holds the audio focus.
 */
class CarVoiceAssistant(
    private val context: Context,
    usage: Int,
    private val ownFocus: Boolean,
    private val newMic: () -> VoiceMic
) {
    /** The language of the app's own texts, so that questions and answers match. */
    private val language: Locale = Locale.forLanguageTag(context.getString(R.string.speech_language))
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val ttsReady = CompletableDeferred<Boolean>()
    private val tts = TextToSpeech(context) { status -> ttsReady.complete(status == TextToSpeech.SUCCESS) }
    private val speech = AudioAttributes.Builder()
        .setUsage(usage)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /** Speaks [text] and returns when it has been said (false if text-to-speech is unavailable). */
    suspend fun say(text: String): Boolean {
        if (!ttsReady.await()) return false
        val focus = focus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        try {
            tts.setAudioAttributes(speech)
            if (tts.isLanguageAvailable(language) >= TextToSpeech.LANG_AVAILABLE) tts.setLanguage(language)
            return withTimeoutOrNull(SPEAK_TIMEOUT_MS) {
                suspendCancellableCoroutine { done ->
                    val id = UUID.randomUUID().toString()
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) { if (utteranceId == id && done.isActive) done.resume(true) }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) { if (utteranceId == id && done.isActive) done.resume(false) }
                        override fun onError(utteranceId: String?, errorCode: Int) { onError(utteranceId) }
                    })
                    done.invokeOnCancellation { tts.stop() }
                    if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), id) != TextToSpeech.SUCCESS) done.resume(false)
                }
            } ?: false
        } finally {
            focus?.let(audioManager::abandonAudioFocusRequest)
        }
    }

    /** False when the driver can only answer with the buttons. */
    fun canListen(online: Boolean): Boolean = Build.VERSION.SDK_INT >= 33 &&
        if (online) SpeechRecognizer.isRecognitionAvailable(context) else SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    /**
     * Listens on the microphone for up to [listenMs] and returns what the speech recognizer heard
     * (alternatives, best first), or null when recognition isn't possible or nothing was understood.
     * Without [online] only a recognizer that works on the phone is used: the voice never leaves it.
     * Needs Android 13+ to feed our audio to the recognizer.
     */
    suspend fun listen(online: Boolean, listenMs: Long = LISTEN_MS): List<String>? {
        if (Build.VERSION.SDK_INT < 33 || !canListen(online)) return null
        val focus = focus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
        val pipe = ParcelFileDescriptor.createPipe()
        val recognizer = if (online) SpeechRecognizer.createSpeechRecognizer(context)
        else SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        val record = newMic()
        val feeding = AtomicBoolean(true)
        var feeder: Thread? = null
        try {
            return withTimeoutOrNull(listenMs + RESULT_GRACE_MS) {
                suspendCancellableCoroutine { done ->
                    recognizer.setRecognitionListener(object : RecognitionListener {
                        // Google's recognizer may understand the answer and then end with an empty result or
                        // "no match" for the silence after it: keep the last words it understood.
                        private var understood: List<String>? = null
                        private fun words(results: Bundle?) =
                            results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }

                        override fun onResults(results: Bundle) {
                            feeding.set(false)
                            val heard = words(results) ?: understood
                            if (done.isActive) done.resume(heard)
                        }
                        override fun onError(error: Int) {
                            feeding.set(false)
                            if (done.isActive) done.resume(understood)
                        }
                        override fun onReadyForSpeech(params: Bundle?) = Unit
                        override fun onBeginningOfSpeech() = Unit
                        override fun onRmsChanged(rmsdB: Float) = Unit
                        override fun onBufferReceived(buffer: ByteArray?) = Unit
                        override fun onEndOfSpeech() { feeding.set(false) }
                        override fun onPartialResults(partialResults: Bundle?) { words(partialResults)?.let { understood = it } }
                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    })
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.toLanguageTag())
                        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                        .putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(VoiceAnswer.HINTS))
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, VoiceMic.SAMPLE_RATE)
                    recognizer.startListening(intent)
                    record.start()
                    feeder = thread(name = "car-answer") {
                        val buffer = ByteArray(VoiceMic.BUFFER_SIZE)
                        val until = System.currentTimeMillis() + listenMs
                        try {
                            ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]).use { out ->
                                while (feeding.get() && System.currentTimeMillis() < until) {
                                    val read = record.read(buffer)
                                    if (read < 0) break
                                    if (read > 0) out.write(buffer, 0, read)
                                }
                            }
                        } catch (_: IOException) {
                            // Recognizer closed its end: it has what it needs.
                        }
                    }
                }
            }
        } finally {
            feeding.set(false)
            try { record.stop() } catch (_: RuntimeException) { }
            feeder?.join(1_000)
            record.release()
            recognizer.destroy()
            try { pipe[0].close() } catch (_: IOException) { }
            focus?.let(audioManager::abandonAudioFocusRequest)
        }
    }

    /** Plays 16-bit mono [pcm] through the car speakers. Cancel the coroutine to stop early. */
    suspend fun play(pcm: ByteArray, sampleRate: Int) = withContext(Dispatchers.IO) {
        val focus = focus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        val minBuffer = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(speech)
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(sampleRate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            )
            .setBufferSizeInBytes(minBuffer * 4)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        try {
            track.play()
            var offset = 0
            while (offset < pcm.size) {
                ensureActive()
                val written = track.write(pcm, offset, minOf(minBuffer, pcm.size - offset))
                if (written <= 0) break
                offset += written
            }
            // Let the tail of the buffer play out.
            kotlinx.coroutines.delay(minBuffer * 4L * 1000 / (sampleRate * 2))
        } finally {
            try { track.stop() } catch (_: IllegalStateException) { }
            track.release()
            focus?.let(audioManager::abandonAudioFocusRequest)
        }
    }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }

    private fun focus(type: Int): AudioFocusRequest? = if (!ownFocus) null else
        AudioFocusRequest.Builder(type).setAudioAttributes(speech).build().also(audioManager::requestAudioFocus)

    private companion object {
        const val SPEAK_TIMEOUT_MS = 15_000L
        const val LISTEN_MS = 5_000L
        const val RESULT_GRACE_MS = 6_000L
    }
}
