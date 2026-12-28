package io.github.vocalane.data

import io.github.vocalane.R
import androidx.annotation.StringRes
import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode(@StringRes val label: Int) { SYSTEM(R.string.theme_system), LIGHT(R.string.theme_light), DARK(R.string.theme_dark) }
enum class InputMode(@StringRes val label: Int) { AUTO(R.string.input_prefer_bt), PHONE(R.string.input_builtin) }
enum class Quality(@StringRes val label: Int, val bitrate: Int) {
    STANDARD(R.string.quality_standard, 64_000), HIGH(R.string.quality_high, 96_000)
}
data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val input: InputMode = InputMode.AUTO,
    val quality: Quality = Quality.STANDARD,
    val cleanup: Boolean = true,
    /** The driver's spoken yes/no may go to the phone's speech service, which may work online. Off by default. */
    val onlineSpeech: Boolean = false
)

private val Context.settingsStore by preferencesDataStore(name = "settings")

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.settingsStore
    private val theme = stringPreferencesKey("theme")
    private val input = stringPreferencesKey("input")
    private val quality = stringPreferencesKey("quality")
    private val cleanup = booleanPreferencesKey("cleanup")
    private val onlineSpeech = booleanPreferencesKey("onlineSpeech")

    val values = store.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }.map { preferences ->
        Settings(
            ThemeMode.entries.firstOrNull { it.name == preferences[theme] } ?: ThemeMode.SYSTEM,
            InputMode.entries.firstOrNull { it.name == preferences[input] } ?: InputMode.AUTO,
            Quality.entries.firstOrNull { it.name == preferences[quality] } ?: Quality.STANDARD,
            preferences[cleanup] ?: true,
            preferences[onlineSpeech] ?: false
        )
    }

    suspend fun update(change: (Settings) -> Settings) {
        store.edit { preferences: MutablePreferences ->
            val current = Settings(
                ThemeMode.entries.firstOrNull { it.name == preferences[theme] } ?: ThemeMode.SYSTEM,
                InputMode.entries.firstOrNull { it.name == preferences[input] } ?: InputMode.AUTO,
                Quality.entries.firstOrNull { it.name == preferences[quality] } ?: Quality.STANDARD,
                preferences[cleanup] ?: true,
                preferences[onlineSpeech] ?: false
            )
            val updated = change(current)
            preferences[theme] = updated.theme.name
            preferences[input] = updated.input.name
            preferences[quality] = updated.quality.name
            preferences[cleanup] = updated.cleanup
            preferences[onlineSpeech] = updated.onlineSpeech
        }
    }
}
