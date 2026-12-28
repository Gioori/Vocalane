package io.github.vocalane.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log

/**
 * Plays silence while a voice note is being recorded. With nothing playing, some cars go back to their own radio
 * even though Vocalane still holds the audio focus.
 */
class SilentTrack {
    private var track: AudioTrack? = null

    fun start() {
        if (track != null) return
        val frames = VoiceMic.SAMPLE_RATE // one second, repeated
        try {
            val next = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                )
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(VoiceMic.SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                )
                .setBufferSizeInBytes(frames * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track = next
            next.write(ByteArray(frames * 2), 0, frames * 2)
            next.setLoopPoints(0, frames, -1)
            next.play()
        } catch (error: RuntimeException) {
            // Recording works without it.
            Log.w("VocalaneMedia", "silent track", error)
            stop()
        }
    }

    fun stop() {
        track?.release()
        track = null
    }
}
