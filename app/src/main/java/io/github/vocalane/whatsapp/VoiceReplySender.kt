package io.github.vocalane.whatsapp

import io.github.vocalane.R
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.FileProvider
import io.github.vocalane.BuildConfig
import java.io.File

/**
 * Hands the recorded file to WhatsApp. When the chat id is known WhatsApp opens straight on that
 * chat (unofficial "jid" extra); otherwise its contact picker opens and the accessibility service
 * picks the chat by name. The accessibility service then presses Send.
 */
class VoiceReplySender(context: Context) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    fun send(conversation: IncomingConversation, file: File, mime: String, dryRun: Boolean = false): SendJob? {
        val now = SystemClock.elapsedRealtime()
        if (!SendCoordinator.accessibilityConnected.value) {
            val job = SendCoordinator.begin(conversation.packageName, conversation.chatName, false, now)
            SendCoordinator.fail(job.id, app.getString(R.string.a11y_off))
            return null
        }
        val uri = FileProvider.getUriForFile(app, "${BuildConfig.APPLICATION_ID}.files", file)
        // Some notifications carry no usable chat id: a favorite with the same name may have the number.
        // A dry run never passes the id: with it WhatsApp may send at once.
        val jid = if (dryRun) null else conversation.jid ?: FavoritesStore.favorites.value
            .firstOrNull { !conversation.isGroup && it.name.equals(conversation.chatName, ignoreCase = true) }?.jid
        val direct = jid != null
        val intent = Intent(Intent.ACTION_SEND)
            .setType(mime)
            .setPackage(conversation.packageName)
            .putExtra(Intent.EXTRA_STREAM, uri)
            // CLEAR_TASK: a "Forward to" screen left open by a failed send would come back with the old voice note.
            .addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            )
        intent.clipData = ClipData.newUri(app.contentResolver, app.getString(R.string.voice_clip_label), uri)
        if (direct) intent.putExtra("jid", jid)

        val job = SendCoordinator.begin(conversation.packageName, conversation.chatName, direct, now, dryRun)
        // Locked, or in the pocket with the screen off (Smart Lock may keep it unlocked): lock it again at the end.
        // A phone somebody is using is left alone.
        val inUse = app.getSystemService(PowerManager::class.java).isInteractive &&
            !app.getSystemService(KeyguardManager::class.java).isKeyguardLocked
        if (!inUse) SendCoordinator.markUnlocked(job.id)
        try {
            // Allowed from the background because our accessibility and notification services are bound by the system.
            // The trampoline wakes the screen and removes the Smart Lock keyguard before opening WhatsApp.
            app.startActivity(UnlockAndSendActivity.intent(app, job.id, intent))
        } catch (_: ActivityNotFoundException) {
            SendCoordinator.fail(job.id, app.getString(R.string.whatsapp_missing))
            return null
        } catch (_: RuntimeException) {
            SendCoordinator.fail(job.id, app.getString(R.string.whatsapp_blocked))
            return null
        }
        main.postDelayed({
            SendCoordinator.fail(job.id, app.getString(R.string.send_unconfirmed))
        }, SendCoordinator.TIMEOUT_MS)
        return job
    }
}
