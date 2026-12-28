package io.github.vocalane.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether the user accepted the terms and the privacy notice. Until then nothing is read, recorded or sent. */
object Consent {
    /** Raise it when the texts change in a way the user must accept again. */
    private const val VERSION = 1
    private const val KEY = "accepted-version"
    private var prefs: SharedPreferences? = null

    private val mutableAccepted = MutableStateFlow(false)
    val accepted: StateFlow<Boolean> = mutableAccepted.asStateFlow()

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("consent", Context.MODE_PRIVATE)
        mutableAccepted.value = prefs?.getInt(KEY, 0) == VERSION
    }

    fun accept() {
        prefs?.edit { putInt(KEY, VERSION) }
        mutableAccepted.value = true
    }

    fun withdraw() {
        prefs?.edit { remove(KEY) }
        mutableAccepted.value = false
    }
}
