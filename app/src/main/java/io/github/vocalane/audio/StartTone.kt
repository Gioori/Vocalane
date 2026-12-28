package io.github.vocalane.audio

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.cos
import kotlin.math.sin

/**
 * The "talk now" tone as 16-bit mono PCM. It starts with silence because the car needs a moment to switch
 * from the radio to the phone, and would swallow a short beep played straight away.
 */
object StartTone {
    const val LEAD_MS = 600
    const val TONE_MS = 350
    private const val FREQUENCY = 880.0
    private const val LEVEL = 16_000.0
    private const val FADE_MS = 15

    /** How late the tone can come out of the car's speakers and still be recognised. */
    const val MAX_LATE_MS = 2_500
    private const val FRAME_MS = 20
    private const val MIN_SHARE = 0.35
    private const val MIN_FRAMES = 5
    private const val MAX_GAP = 3
    private const val TAIL_MS = 60

    /** True when most of the sound in these 16-bit samples is our tone. */
    fun isTone(pcm: ByteArray, from: Int, samples: Int, sampleRate: Int): Boolean {
        var re = 0.0
        var im = 0.0
        var energy = 0.0
        for (i in 0 until samples) {
            val at = from + 2 * i
            val value = ((pcm[at].toInt() and 0xFF) or (pcm[at + 1].toInt() shl 8)).toDouble()
            val angle = 2 * PI * FREQUENCY * i / sampleRate
            re += value * cos(angle)
            im += value * sin(angle)
            energy += value * value
        }
        return energy > samples * 100.0 && 2 * (re * re + im * im) / (samples * energy) > MIN_SHARE
    }

    /**
     * The recording without the tone picked up from the car's speakers. The car plays it late, and not always by the
     * same amount, so the microphone can't just be opened after a fixed wait. Unchanged if the tone isn't there.
     */
    fun removeFrom(pcm: ByteArray, sampleRate: Int): ByteArray {
        val frame = sampleRate * FRAME_MS / 1000
        val frames = min(pcm.size / 2 / frame, MAX_LATE_MS / FRAME_MS)
        var count = 0
        var last = -1
        for (i in 0 until frames) {
            if (isTone(pcm, i * frame * 2, frame, sampleRate)) {
                count++
                last = i
            } else if (last >= 0 && i - last > MAX_GAP) {
                if (count >= MIN_FRAMES) break
                count = 0
                last = -1
            }
        }
        if (count < MIN_FRAMES) return pcm
        val cut = ((last + 1) * frame + sampleRate * TAIL_MS / 1000) * 2
        return if (cut >= pcm.size) ByteArray(0) else pcm.copyOfRange(cut, pcm.size)
    }

    fun pcm(sampleRate: Int): ByteArray {
        val lead = sampleRate * LEAD_MS / 1000
        val tone = sampleRate * TONE_MS / 1000
        val fade = sampleRate * FADE_MS / 1000
        val out = ByteArray((lead + tone) * 2)
        for (i in 0 until tone) {
            val envelope = min(1.0, min(i, tone - 1 - i).toDouble() / fade)
            val value = (sin(2 * PI * FREQUENCY * i / sampleRate) * LEVEL * envelope).toInt()
            out[2 * (lead + i)] = value.toByte()
            out[2 * (lead + i) + 1] = (value shr 8).toByte()
        }
        return out
    }
}
