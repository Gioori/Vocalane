package io.github.vocalane.whatsapp

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class IncomingConversation(
    val key: String,
    val packageName: String,
    val chatName: String,
    val receivedAt: Long,
    val jid: String?,
    val isGroup: Boolean
)

/**
 * Recent WhatsApp chats seen in notifications. Kept in the app's private storage so the list on the car
 * display survives the phone killing or freezing Vocalane. Only the last [MAX] chats of the last
 * [MAX_AGE_MS] are kept: name, chat id and time, never the message. Nothing leaves the phone.
 */
object ConversationStore {
    private const val MAX = 20
    private const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
    private const val PREFS = "conversations"
    private const val KEY = "recent"

    private var prefs: SharedPreferences? = null

    private val mutableConversations = MutableStateFlow<List<IncomingConversation>>(emptyList())
    val conversations: StateFlow<List<IncomingConversation>> = mutableConversations.asStateFlow()

    private val mutableListenerConnected = MutableStateFlow(false)
    val listenerConnected: StateFlow<Boolean> = mutableListenerConnected.asStateFlow()

    /** Loads the saved list. Called once from Application.onCreate. */
    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val store = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = store
        val saved = try {
            decode(store.getString(KEY, null))
        } catch (_: Exception) {
            emptyList()
        }
        val merged = (mutableConversations.value + saved).distinctBy { it.key }
        mutableConversations.value = prune(merged, System.currentTimeMillis())
    }

    @Synchronized
    fun upsert(conversation: IncomingConversation) {
        val next = prune(
            listOf(conversation) + mutableConversations.value.filterNot {
                it.key == conversation.key ||
                    // The same chat, saved before its id was known.
                    (it.jid == null && !it.isGroup && !conversation.isGroup &&
                        it.packageName == conversation.packageName && it.chatName == conversation.chatName)
            },
            System.currentTimeMillis()
        )
        mutableConversations.value = next
        prefs?.edit { putString(KEY, encode(next)) }
    }

    fun setListenerConnected(connected: Boolean) {
        mutableListenerConnected.value = connected
    }

    /** Forgets everything, on disk too. */
    @Synchronized
    fun clear() {
        mutableConversations.value = emptyList()
        prefs?.edit { remove(KEY) }
    }

    private fun prune(list: List<IncomingConversation>, now: Long) = list
        .filter { now - it.receivedAt < MAX_AGE_MS }
        .sortedByDescending { it.receivedAt }
        .take(MAX)

    private fun encode(list: List<IncomingConversation>): String = JSONArray().apply {
        list.forEach { c ->
            put(
                JSONObject()
                    .put("key", c.key)
                    .put("pkg", c.packageName)
                    .put("chat", c.chatName)
                    .put("at", c.receivedAt)
                    .put("jid", c.jid ?: JSONObject.NULL)
                    .put("group", c.isGroup)
            )
        }
    }.toString()

    private fun decode(raw: String?): List<IncomingConversation> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = JSONArray(raw)
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            IncomingConversation(
                key = o.getString("key"),
                packageName = o.getString("pkg"),
                chatName = o.getString("chat"),
                receivedAt = o.getLong("at"),
                jid = o.optString("jid").takeUnless { o.isNull("jid") },
                isGroup = o.getBoolean("group")
            )
        }
    }
}
