package io.github.vocalane.whatsapp

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * A chat that is always on the car display, even without new messages (e.g. your own).
 * With [jid] WhatsApp opens straight on the chat; without it the contact picker is searched by [name].
 */
data class FavoriteContact(val name: String, val jid: String?) {
    val key: String get() = jid ?: "name:$name"
}

object FavoritesStore {
    const val MAX = 12
    private const val PREFS = "favorites"
    private const val KEY = "list"

    private var prefs: SharedPreferences? = null
    private val mutableFavorites = MutableStateFlow<List<FavoriteContact>>(emptyList())
    val favorites: StateFlow<List<FavoriteContact>> = mutableFavorites.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = store
        mutableFavorites.value = try {
            val array = JSONArray(store.getString(KEY, "[]"))
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                FavoriteContact(o.getString("name"), o.optString("jid").takeUnless { o.isNull("jid") || it.isBlank() })
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Adds or replaces (same chat id or same name). Returns false when the list is full. */
    @Synchronized
    fun add(favorite: FavoriteContact): Boolean {
        val others = mutableFavorites.value.filterNot {
            it.key == favorite.key || it.name.equals(favorite.name, ignoreCase = true)
        }
        if (others.size >= MAX) return false
        save(others + favorite)
        return true
    }

    @Synchronized
    fun remove(favorite: FavoriteContact) = save(mutableFavorites.value.filterNot { it == favorite })

    @Synchronized
    fun clear() = save(emptyList())

    private fun save(list: List<FavoriteContact>) {
        mutableFavorites.value = list
        val json = JSONArray().apply {
            list.forEach { put(JSONObject().put("name", it.name).put("jid", it.jid ?: JSONObject.NULL)) }
        }
        prefs?.edit { putString(KEY, json.toString()) }
    }
}
