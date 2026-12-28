package io.github.vocalane.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.Build
import java.io.File

internal interface Capture {
    val amplitude: Float
    val route: AudioDeviceInfo?
    val silenced: Boolean
    fun finish()
    fun release()
}

internal class AudioRecorder(private val context: Context) {
    @SuppressLint("MissingPermission") // The service checks RECORD_AUDIO before preparing.
    fun start(
        file: File,
        bitrate: Int,
        preferred: AudioDeviceInfo?,
        onSilenced: () -> Unit,
        onError: () -> Unit
    ): Capture {
        val recorder = newRecorder()
        val callback = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
                if (configs.any { it.isClientSilenced }) onSilenced()
            }
        }
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioChannels(1)
            recorder.setAudioSamplingRate(44_100)
            recorder.setAudioEncodingBitRate(bitrate)
            recorder.setOutputFile(file.absolutePath)
            if (preferred != null) recorder.setPreferredDevice(preferred)
            recorder.registerAudioRecordingCallback(context.mainExecutor, callback)
            recorder.setOnErrorListener { _, _, _ -> onError() }
            recorder.prepare()
            recorder.start()
        } catch (error: Exception) {
            recorder.release()
            throw error
        }
        return object : Capture {
            override val amplitude: Float get() = (recorder.maxAmplitude / 32767f).coerceIn(0f, 1f)
            override val route: AudioDeviceInfo?
                get() = recorder.routedDevice ?: recorder.activeRecordingConfiguration?.audioDevice
            override val silenced: Boolean get() = recorder.activeRecordingConfiguration?.isClientSilenced == true
            override fun finish() = recorder.stop()
            override fun release() {
                try {
                    recorder.unregisterAudioRecordingCallback(callback)
                } finally {
                    recorder.release()
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun newRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
}
