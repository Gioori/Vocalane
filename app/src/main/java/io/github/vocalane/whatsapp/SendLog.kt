package io.github.vocalane.whatsapp

import android.util.Log
import io.github.vocalane.BuildConfig

/** Steps of a send, for developers: debug builds only, never saved. Never pass names, numbers or messages. */
object SendLog {
    fun add(message: String) {
        if (BuildConfig.DEBUG) Log.i("VocalaneSend", message)
    }
}
