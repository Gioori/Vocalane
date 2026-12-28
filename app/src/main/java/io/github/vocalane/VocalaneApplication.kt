package io.github.vocalane

import android.app.Application
import androidx.annotation.MainThread
import io.github.vocalane.audio.Phase
import io.github.vocalane.audio.RecordingState
import io.github.vocalane.data.RecordingRepository
import io.github.vocalane.data.SettingsRepository
import io.github.vocalane.whatsapp.ConversationStore
import io.github.vocalane.audio.VoiceNoteEncoder
import io.github.vocalane.data.Consent
import io.github.vocalane.whatsapp.FavoritesStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class VocalaneApplication : Application() {
    val recordings by lazy { RecordingRepository(this) }
    val settings by lazy { SettingsRepository(this) }

    private val mutableState = MutableStateFlow(RecordingState())
    val state = mutableState.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        Consent.init(this)
        ConversationStore.init(this)
        FavoritesStore.init(this)
        VoiceNoteEncoder.cleanOld(File(filesDir, "replies"))
        if (recordings.removeInterruptedDrafts()) {
            transition(RecordingState(Phase.ERROR, message = getString(R.string.rec_killed)))
        }
    }

    @MainThread
    fun transition(next: RecordingState): Boolean {
        if (!state.value.phase.allows(next.phase)) return false
        mutableState.value = next
        return true
    }

    @MainThread
    fun updateCapture(elapsedMs: Long, amplitude: Float, route: String?, message: String?) {
        val current = state.value
        if (current.phase != Phase.RECORDING) return
        mutableState.value = current.copy(
            elapsedMs = elapsedMs, amplitude = amplitude, route = route, message = message
        )
    }
}
