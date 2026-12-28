package io.github.vocalane.car

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.os.Handler
import android.os.Looper

/**
 * Starts a recording like the car would, then cancels it after 4 seconds: nothing is ever sent.
 * Vocalane must be open on the phone. adb shell "am broadcast -n io.github.vocalane/.car.RecordTestReceiver --es id 'chat:...'"
 */
class RecordTestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        val app = context.applicationContext
        var browser: MediaBrowser? = null
        browser = MediaBrowser(app, ComponentName(app, CarMediaService::class.java), object : MediaBrowser.ConnectionCallback() {
            override fun onConnected() {
                val connected = browser ?: return
                val controls = MediaController(app, connected.sessionToken).transportControls
                controls.playFromMediaId(id, null)
                val main = Handler(Looper.getMainLooper())
                main.postDelayed({ controls.stop() }, 4_000)
                main.postDelayed({ connected.disconnect() }, 7_000)
            }
        }, null)
        browser.connect()
    }
}
