package io.github.vocalane.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.math.abs

/** A source of 16 kHz mono 16-bit PCM. The caller must check RECORD_AUDIO before creating one. */
interface VoiceMic {
    fun start()
    /** Bytes read, or a negative number when the microphone is no longer available. */
    fun read(buffer: ByteArray): Int
    fun stop()
    fun release()
    fun silenceDetector() = SilenceDetector(SAMPLE_RATE)

    companion object {
        const val SAMPLE_RATE = 16_000
        const val BUFFER_SIZE = 512
    }
}

/**
 * The phone's microphone: a media app has no access to the car's one. [gain] makes the sound louder while it is
 * read, for the speech recognizer: a whole recording is better raised at the end with [louder].
 */
@SuppressLint("MissingPermission")
class PhoneMic(private val gain: Double = 1.0) : VoiceMic {
    private val record = AudioRecord(
        MediaRecorder.AudioSource.VOICE_RECOGNITION, VoiceMic.SAMPLE_RATE,
        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        maxOf(
            AudioRecord.getMinBufferSize(VoiceMic.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT),
            VoiceMic.SAMPLE_RATE
        )
    )
    override fun start() {
        record.startRecording()
        check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "Microphone busy" }
    }
    override fun read(buffer: ByteArray): Int {
        val read = record.read(buffer, 0, buffer.size)
        if (gain != 1.0 && read > 0) amplify(buffer, read, gain)
        return read
    }
    override fun stop() = record.stop()
    override fun release() = record.release()
    override fun silenceDetector() = SilenceDetector(VoiceMic.SAMPLE_RATE, minSpeechMs = 100, minLevel = 120.0)
}

/** Makes a soft 16-bit little-endian recording louder, up to [maxGain] times, without clipping. */
fun louder(pcm: ByteArray, maxGain: Double = 6.0): ByteArray {
    val peak = (0 until pcm.size / 2).maxOfOrNull { abs(sample(pcm, it)) } ?: 0
    if (peak == 0) return pcm
    val gain = (TARGET_PEAK / peak).coerceIn(1.0, maxGain)
    return pcm.copyOf().also { amplify(it, it.size, gain) }
}

private fun sample(pcm: ByteArray, i: Int) = (pcm[2 * i].toInt() and 0xFF) or (pcm[2 * i + 1].toInt() shl 8)

private fun amplify(pcm: ByteArray, length: Int, gain: Double) {
    for (i in 0 until length / 2) {
        val value = (sample(pcm, i) * gain).toInt().coerceIn(-32_768, 32_767)
        pcm[2 * i] = value.toByte()
        pcm[2 * i + 1] = (value shr 8).toByte()
    }
}

private const val TARGET_PEAK = 26_000.0
