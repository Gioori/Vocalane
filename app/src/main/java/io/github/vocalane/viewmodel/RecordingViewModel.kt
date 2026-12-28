package io.github.vocalane.viewmodel

import io.github.vocalane.R
import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.vocalane.VocalaneApplication
import io.github.vocalane.audio.AudioPlayer
import io.github.vocalane.audio.AudioRoutingManager
import io.github.vocalane.audio.Phase
import io.github.vocalane.audio.RecordingService
import io.github.vocalane.audio.RecordingState
import io.github.vocalane.car.CarMediaService
import io.github.vocalane.data.Consent
import io.github.vocalane.data.Recording
import io.github.vocalane.data.Settings
import io.github.vocalane.whatsapp.ConversationStore
import io.github.vocalane.whatsapp.FavoritesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class RecordingViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VocalaneApplication
    private val repository = app.recordings
    private val routing = AudioRoutingManager(app)
    val player = AudioPlayer(app)
    val state = app.state
    val settings = app.settings.values.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    private val mutableFiles = MutableStateFlow<List<Recording>>(emptyList())
    val files = mutableFiles.asStateFlow()
    private val mutableInputs = MutableStateFlow(routing.inputs())
    val inputs = mutableInputs.asStateFlow()
    private val mutableNotice = MutableStateFlow<String?>(null)
    val notice = mutableNotice.asStateFlow()

    private val audioCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) = refreshInputs()
        override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) = refreshInputs()
    }

    init {
        routing.audioManager.registerAudioDeviceCallback(audioCallback, Handler(Looper.getMainLooper()))
        viewModelScope.launch {
            app.settings.values.first().let { prefs ->
                try {
                    withContext(Dispatchers.IO) {
                        if (prefs.cleanup) repository.cleanExpired(state.value.file)
                    }
                } catch (_: IOException) {
                    report(app.getString(R.string.temp_cleanup_failed))
                }
                refreshFiles()
            }
        }
        viewModelScope.launch {
            var lastFile: File? = null
            state.collect {
                if (it.file != lastFile) {
                    lastFile = it.file
                    refreshFiles()
                }
            }
        }
    }

    fun refreshInputs() {
        mutableInputs.value = routing.inputs()
    }

    private fun refreshFiles() {
        mutableFiles.value = repository.list()
    }

    fun report(message: String?) {
        mutableNotice.value = message
    }

    fun updateSettings(change: (Settings) -> Settings) = viewModelScope.launch {
        try {
            app.settings.update(change)
        } catch (_: IOException) {
            report(app.getString(R.string.settings_save_failed))
        }
    }

    fun start(context: Context) {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            report(app.getString(R.string.allow_mic_settings))
            return
        }
        if (!app.transition(RecordingState(Phase.PREPARING))) return
        report(null)
        player.clear()
        try {
            RecordingService.begin(context, settings.value.input, settings.value.quality)
        } catch (_: RuntimeException) {
            app.transition(RecordingState(Phase.ERROR, message = app.getString(R.string.start_visible)))
        }
    }

    fun end(context: Context, discard: Boolean = false) {
        if (state.value.phase != Phase.RECORDING) return
        try {
            RecordingService.end(context, discard)
        } catch (_: RuntimeException) {
            report(app.getString(R.string.service_failed))
        }
    }

    fun open(file: File) {
        if (state.value.busy) return
        val duration = repository.durationMs(file)
        if (duration <= 0) {
            report(app.getString(R.string.file_damaged))
            return
        }
        player.clear()
        report(null)
        app.transition(RecordingState())
        app.transition(RecordingState(Phase.READY_TO_SHARE, duration, file = file))
    }

    fun closePreview() {
        player.clear()
        app.transition(RecordingState())
    }

    fun keep(file: File) {
        try {
            repository.keep(file)
            refreshFiles()
        } catch (_: Exception) {
            report(app.getString(R.string.keep_failed))
        }
    }

    fun delete(file: File) {
        val current = state.value.file == file
        if (current) player.clear()
        try {
            repository.delete(file)
            if (current) closePreview()
            refreshFiles()
        } catch (_: Exception) {
            report(app.getString(R.string.delete_failed))
        }
    }

    /** "Delete all data": chats, favorites, recordings, settings and consent. */
    fun eraseAll() {
        if (state.value.busy) return
        closePreview()
        CarMediaService.disarm(app)
        ConversationStore.clear()
        FavoritesStore.clear()
        repository.eraseAll()
        refreshFiles()
        updateSettings { Settings() }
        Consent.withdraw()
    }

    fun share(launch: (File) -> Unit) {
        val current = state.value
        val file = current.file ?: return
        if (!app.transition(current.copy(phase = Phase.SHARING))) return
        player.pause()
        try {
            launch(file)
        } finally {
            app.transition(current)
        }
    }

    override fun onCleared() {
        routing.audioManager.unregisterAudioDeviceCallback(audioCallback)
        player.clear()
    }
}
