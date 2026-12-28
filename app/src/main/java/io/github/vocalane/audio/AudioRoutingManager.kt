package io.github.vocalane.audio

import io.github.vocalane.R
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import io.github.vocalane.data.InputMode

data class AudioInput(val name: String, val bluetooth: Boolean)

class AudioRoutingManager(private val context: Context) {
    val audioManager: AudioManager = context.getSystemService(AudioManager::class.java)

    fun inputs(): List<AudioInput> = devices().map { AudioInput(label(it), isBluetooth(it)) }
    fun phone(): AudioDeviceInfo? = devices().firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }

    fun preferred(mode: InputMode): AudioDeviceInfo? =
        if (mode == InputMode.AUTO) devices().firstOrNull(::isBluetooth) ?: phone() else phone()

    fun label(device: AudioDeviceInfo): String = when {
        device.type == AudioDeviceInfo.TYPE_BUILTIN_MIC -> context.getString(R.string.input_builtin)
        isBluetooth(device) -> context.getString(R.string.input_bluetooth, device.productName)
        else -> device.productName.toString().ifBlank { context.getString(R.string.input_external) }
    }

    fun isBluetooth(device: AudioDeviceInfo): Boolean =
        device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            (Build.VERSION.SDK_INT >= 31 && device.type == AudioDeviceInfo.TYPE_BLE_HEADSET)

    private fun devices(): Array<AudioDeviceInfo> = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
}
