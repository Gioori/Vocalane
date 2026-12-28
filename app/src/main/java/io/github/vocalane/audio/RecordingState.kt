package io.github.vocalane.audio

import java.io.File

enum class Phase {
    IDLE, PREPARING, RECORDING, STOPPING, READY_TO_SHARE, SHARING, ERROR, CANCELLED;

    fun allows(next: Phase): Boolean = next in when (this) {
        IDLE -> setOf(PREPARING, READY_TO_SHARE, ERROR)
        PREPARING -> setOf(RECORDING, ERROR, CANCELLED)
        RECORDING -> setOf(STOPPING, CANCELLED, ERROR)
        STOPPING -> setOf(READY_TO_SHARE, ERROR)
        READY_TO_SHARE -> setOf(IDLE, PREPARING, SHARING)
        SHARING -> setOf(READY_TO_SHARE)
        ERROR, CANCELLED -> setOf(IDLE, PREPARING, READY_TO_SHARE)
    }
}

data class RecordingState(
    val phase: Phase = Phase.IDLE,
    val elapsedMs: Long = 0,
    val amplitude: Float = 0f,
    val route: String? = null,
    val message: String? = null,
    val file: File? = null
) {
    val busy: Boolean
        get() = phase in setOf(Phase.PREPARING, Phase.RECORDING, Phase.STOPPING, Phase.SHARING)
}
