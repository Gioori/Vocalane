package io.github.vocalane.ui

import kotlin.math.abs

/** Initials and a stable colour per contact, shared by the phone UI and the car display. Pure Kotlin. */
object AvatarPalette {
    /** ARGB, dark enough for white text on the car display and on the phone. */
    val COLORS = longArrayOf(
        0xFF116844, 0xFF1E6FA8, 0xFF8E44AD, 0xFFC0392B, 0xFFD35400,
        0xFF00897B, 0xFF5D4037, 0xFF3949AB, 0xFFAD1457, 0xFF607D8B
    ).map { it.toInt() }

    fun colorFor(name: String): Int = COLORS[abs(name.trim().lowercase().hashCode() % COLORS.size)]

    /** "Alex Smith" -> "AS", "Sam🎸" -> "S", "Film Club 🍿 [..]" -> "FC", "" -> "?". */
    fun initials(name: String): String {
        val words = name.split(Regex("""\s+"""))
            .map { word -> word.dropWhile { !it.isLetterOrDigit() } }
            .filter { it.isNotEmpty() && it.first().isLetterOrDigit() }
        if (words.isEmpty()) return "?"
        return words.take(2).joinToString("") { it.first().uppercaseChar().toString() }
    }
}
