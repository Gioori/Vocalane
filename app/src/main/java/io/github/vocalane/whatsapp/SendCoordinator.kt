package io.github.vocalane.whatsapp

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

sealed interface SendStatus {
    data object Idle : SendStatus
    data class Waiting(val jobId: Long, val chatName: String) : SendStatus
    data class Sent(val jobId: Long, val chatName: String) : SendStatus
    data class Failed(val jobId: Long, val reason: String) : SendStatus
}

/** A voice note handed to WhatsApp that the accessibility service still has to confirm. */
data class SendJob(
    val id: Long,
    val packageName: String,
    val chatName: String,
    /** true when WhatsApp was opened directly on the chat, false when its contact picker is shown. */
    val direct: Boolean,
    val startedAtMs: Long,
    /** true when the phone was locked or its screen was off before this send: lock it again when done. */
    val unlocked: Boolean = false,
    /** Test from the PC: stop when WhatsApp's send button appears, without pressing it. */
    val dryRun: Boolean = false
)

object SendCoordinator {
    const val TIMEOUT_MS = 30_000L

    private val ids = AtomicLong()

    @Volatile
    var job: SendJob? = null
        private set

    private val mutableStatus = MutableStateFlow<SendStatus>(SendStatus.Idle)
    val status: StateFlow<SendStatus> = mutableStatus.asStateFlow()

    private val mutableAccessibility = MutableStateFlow(false)
    val accessibilityConnected: StateFlow<Boolean> = mutableAccessibility.asStateFlow()

    /** Set by the accessibility service: locks the phone again. */
    @Volatile
    var relock: (() -> Unit)? = null

    /** Set by the accessibility service: covers the phone's screen while a send is open. */
    @Volatile
    var shield: ((Shield) -> Unit)? = null

    @Synchronized
    fun markUnlocked(jobId: Long) {
        val current = job ?: return
        if (current.id != jobId) return
        job = current.copy(unlocked = true)
        shield?.invoke(Shield.GUARD)
    }

    fun setAccessibilityConnected(connected: Boolean) {
        mutableAccessibility.value = connected
    }

    @Synchronized
    fun begin(packageName: String, chatName: String, direct: Boolean, nowMs: Long, dryRun: Boolean = false): SendJob {
        val next = SendJob(ids.incrementAndGet(), packageName, chatName, direct, nowMs, dryRun = dryRun)
        SendLog.add("#${next.id} start direct=$direct dryRun=$dryRun")
        job = next
        shield?.invoke(Shield.UPRIGHT)
        mutableStatus.value = SendStatus.Waiting(next.id, chatName)
        return next
    }

    @Synchronized
    fun succeed(jobId: Long) {
        val current = job ?: return
        if (current.id != jobId) return
        job = null
        // Lock first, then uncover the screen.
        if (current.unlocked) relock?.invoke()
        shield?.invoke(Shield.OFF)
        SendLog.add("#$jobId done")
        mutableStatus.value = SendStatus.Sent(jobId, current.chatName)
    }

    @Synchronized
    fun fail(jobId: Long, reason: String) {
        val current = job ?: return
        if (current.id != jobId) return
        job = null
        // Lock first, then uncover the screen.
        if (current.unlocked) relock?.invoke()
        shield?.invoke(Shield.OFF)
        SendLog.add("#$jobId failed: $reason")
        mutableStatus.value = SendStatus.Failed(jobId, reason)
    }
}
