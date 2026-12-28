package io.github.vocalane.whatsapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.vocalane.audio.StartTone
import io.github.vocalane.audio.VoiceNoteEncoder
import java.io.File
import kotlin.concurrent.thread

/**
 * Send test from the PC with a voice note of three beeps. Without "real" it stops before Send and never uses the chat id.
 * adb shell "am broadcast -n io.github.vocalane/.whatsapp.SendTestReceiver --es name 'Alex'"
 * Really sends: add --ez real true, and --es jid <id> to open the chat by id.
 */
class SendTestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra("name") ?: return
        val real = intent.getBooleanExtra("real", false)
        val app = context.applicationContext
        val pending = goAsync()
        thread {
            val note = VoiceNoteEncoder.encode(StartTone.pcm(RATE).let { it + it + it }, RATE, File(app.filesDir, "replies"))
            val chat = IncomingConversation(
                "test", "com.whatsapp", name, 0, intent.getStringExtra("jid"), false
            )
            VoiceReplySender(app).send(chat, note.file, note.mime, dryRun = !real)
            pending.finish()
        }
    }

    private companion object {
        const val RATE = 16_000
    }
}
