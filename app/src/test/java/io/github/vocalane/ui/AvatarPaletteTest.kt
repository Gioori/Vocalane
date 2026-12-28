package io.github.vocalane.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class AvatarPaletteTest {
    @Test
    fun initialsSkipEmojiAndPunctuation() {
        assertEquals("AS", AvatarPalette.initials("Alex Smith"))
        assertEquals("S", AvatarPalette.initials("Sam🎸"))
        assertEquals("FC", AvatarPalette.initials("Film Club 🍿 [..]"))
        assertEquals("?", AvatarPalette.initials(""))
    }
}
