package io.github.vocalane.whatsapp

/** Pure helpers, kept free of Android types so they run in JVM tests. */
object WhatsAppIds {
    val PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")

    private val JID = Regex("""^(\d{6,20})@(s\.whatsapp\.net|lid|g\.us)$""")
    private val GROUP_JID = Regex("""^\d{6,20}(-\d+)?@g\.us$""")
    private val SHARE_WORDS = listOf(
        "condividere con", "inviare a", "share with", "send to", "compartir con", "enviar a",
        "partager avec", "envoyer à", "compartilhar com", "partilhar com", "enviar para"
    )
    /** German puts the verb last: "Mit Alex teilen?", "An Alex senden?". */
    private val GERMAN_SHARE = Regex("""\b(mit|an) (.+) (teilen|senden)\?""", RegexOption.IGNORE_CASE)
    private val QUOTES = Regex("""["“”„«»]""")
    private val COUNTER = Regex("""[\s\u00A0\u202F]*\(\d+[\s\u00A0\u202F]+\S+\)\s*$""")

    /**
     * Returns the first value that looks like a WhatsApp chat id (jid).
     * WhatsApp usually puts it in the notification shortcut id or tag.
     * One-to-one chats now have a "@lid" id instead of the number. In a group only the group's own id counts:
     * the sender's would open the private chat with them.
     */
    fun jidFrom(candidates: List<String?>, isGroup: Boolean = false): String? = candidates.asSequence()
        .filterNotNull()
        .map { it.trim().removePrefix("tel:") }
        .firstOrNull { if (isGroup) GROUP_JID.matches(it) else JID.matches(it) || GROUP_JID.matches(it) }

    /**
     * International phone number ("+39 333 123 4567", "0039 333...") -> WhatsApp chat id. Null when it isn't one:
     * a national number must first be completed with the phone's own country.
     */
    fun jidForPhone(raw: String): String? {
        val trimmed = raw.trim()
        val digits = trimmed.filter(Char::isDigit)
        val international = when {
            trimmed.startsWith("+") -> digits
            digits.startsWith("00") -> digits.drop(2)
            else -> return null
        }
        return if (international.length in 8..15) "$international@s.whatsapp.net" else null
    }

    /** Contact picker row vs. saved name: "Alex (You)" matches "Alex", case ignored. */
    fun sameChatName(rowText: String?, chatName: String): Boolean {
        val row = plain(rowText ?: return false)
        val name = plain(chatName)
        if (name.isEmpty()) return false
        return row.equals(name, ignoreCase = true) ||
            (row.startsWith(name, ignoreCase = true) && row.substring(name.length).trimStart().startsWith("("))
    }

    /** Without the invisible marks, emoji variants, odd spaces and "~" that differ between notifications and lists. */
    fun plain(name: String): String = name
        .replace(Regex("""[\p{Cf}\uFE0E\uFE0F]"""), "")
        .replace(Regex("""[\s\u00A0\u202F]+"""), " ")
        .trim().removePrefix("~").trim()

    /** WhatsApp's "share with …?" question. When it was given the chat's id ([direct]) the name may be written differently. */
    fun isShareQuestion(question: String, chatName: String, direct: Boolean): Boolean {
        fun simple(text: String) = plain(plain(text).replace(QUOTES, " ")).replace(" ?", "?")
        val text = simple(question)
        val name = simple(chatName)
        val german = GERMAN_SHARE.find(text)
        if (name.isNotEmpty() && (text.contains(" $name?", ignoreCase = true) ||
                german?.groupValues?.get(2).equals(name, ignoreCase = true))) return true
        return direct && (german != null || SHARE_WORDS.any { text.contains(it, ignoreCase = true) })
    }

    /** What to type in WhatsApp's search: only letters and digits, since emoji can make it find nothing. */
    fun searchText(name: String): String =
        plain(name).replace(Regex("""[^\p{L}\p{M}\p{N}+'.\- ]"""), " ").replace(Regex(" +"), " ").trim()
            .ifEmpty { plain(name) }

    /** "Family (3 messages)" -> "Family". */
    fun cleanTitle(title: String): String = title.replace(COUNTER, "").trim()
}
