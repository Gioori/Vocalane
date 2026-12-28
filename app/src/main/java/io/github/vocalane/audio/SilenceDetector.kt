package io.github.vocalane.audio

import kotlin.math.max
import kotlin.math.sqrt

/**
 * Decides when the driver has finished talking: [feed] returns true after [silenceMs] of continuous quiet.
 * The quiet level adapts to the car's background noise, so engine and road noise don't count as speech.
 * Works on 16-bit little-endian mono PCM.
 */
class SilenceDetector(
    private val sampleRate: Int,
    private val silenceMs: Long = 5_000,
    /** Longer grace before the driver starts talking at all. */
    private val startTimeoutMs: Long = 10_000,
    private val minSpeechMs: Long = 250,
    /** Quietest level that can count as speech: lower for the phone's microphone, which records softly. */
    private val minLevel: Double = 350.0
) {
    /** True once at least [minSpeechMs] of continuous speech was heard. */
    var heardSpeech = false
        private set

    /** Loudest level seen and the current background-noise estimate (for diagnostics). */
    var peak = 0.0
        private set
    val noiseLevel: Double get() = noise

    private var noise = -1.0
    private var silentMs = 0L
    private var speechMs = 0L

    fun feed(buffer: ByteArray, length: Int): Boolean {
        val samples = length / 2
        if (samples == 0) return false
        val rms = rms(buffer, samples)
        val ms = samples * 1000L / sampleRate
        if (rms > peak) peak = rms
        if (noise < 0) noise = rms
        val threshold = max(minLevel, noise * NOISE_FACTOR)
        if (rms > threshold) {
            speechMs += ms
            if (speechMs >= minSpeechMs) heardSpeech = true
            silentMs = 0
        } else {
            noise = noise * 0.95 + rms * 0.05
            speechMs = 0
            silentMs += ms
        }
        return silentMs >= if (heardSpeech) silenceMs else startTimeoutMs
    }

    private fun rms(buffer: ByteArray, samples: Int): Double {
        var sum = 0.0
        for (i in 0 until samples) {
            val value = (buffer[2 * i].toInt() and 0xFF) or (buffer[2 * i + 1].toInt() shl 8)
            sum += value.toDouble() * value
        }
        return sqrt(sum / samples)
    }

    private companion object {
        const val NOISE_FACTOR = 3.0
    }
}
