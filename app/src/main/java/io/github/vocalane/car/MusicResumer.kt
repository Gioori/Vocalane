package io.github.vocalane.car

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.util.Log
import io.github.vocalane.whatsapp.WhatsAppNotificationListener
import kotlinx.coroutines.delay

/**
 * Remembers which phone app was playing before a voice note and starts it again afterwards if it doesn't do so
 * by itself. The car's own radio isn't a phone app: it comes back when Vocalane gives up the audio focus.
 * Reading other apps' media sessions is allowed by the notification access Vocalane already has.
 */
class MusicResumer(private val context: Context) {
    private var player: MediaController? = null

    /** Call before taking the audio focus. Keeps the earlier player when nothing is playing now. */
    fun remember() {
        val now = SystemClock.elapsedRealtime()
        val sessions = try {
            context.getSystemService(MediaSessionManager::class.java)
                .getActiveSessions(ComponentName(context, WhatsAppNotificationListener::class.java))
        } catch (error: SecurityException) {
            Log.w("VocalaneMedia", "media sessions", error)
            return
        }.filter { it.packageName != context.packageName }
        val found = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            // Android Auto may pause the other app just before it tells us which chat was chosen.
            ?: sessions.firstOrNull {
                val state = it.playbackState
                state?.state == PlaybackState.STATE_PAUSED && now - state.lastPositionUpdateTime in 0..JUST_PAUSED_MS
            }
        if (found != null) player = found
    }

    /** Call after giving up the audio focus. */
    suspend fun resume() {
        val previous = player ?: return
        delay(GRACE_MS)
        player = null
        if (previous.playbackState?.state != PlaybackState.STATE_PLAYING) previous.transportControls.play()
    }

    private companion object {
        const val JUST_PAUSED_MS = 2_000L
        const val GRACE_MS = 1_000L
    }
}
