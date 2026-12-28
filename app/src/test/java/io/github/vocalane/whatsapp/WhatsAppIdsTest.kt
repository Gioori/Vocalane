package io.github.vocalane.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppIdsTest {
    @Test
    fun findsChatIdAmongCandidates() {
        assertEquals("15550100123@s.whatsapp.net", WhatsAppIds.jidFrom(listOf(null, "abc", "15550100123@s.whatsapp.net")))
        assertEquals("15550100123-1600000000@g.us", WhatsAppIds.jidFrom(listOf("15550100123-1600000000@g.us")))
        assertNull(WhatsAppIds.jidFrom(listOf("Alex Smith", "12345@example.com", "")))
    }

    @Test
    fun acceptsPrivateChatIdsButNotTheSenderOfAGroup() {
        assertEquals("257900000000000@lid", WhatsAppIds.jidFrom(listOf("257900000000000@lid")))
        assertNull(WhatsAppIds.jidFrom(listOf(null, "257900000000000@lid"), isGroup = true))
        assertEquals("120363000000000000@g.us", WhatsAppIds.jidFrom(listOf("257900000000000@lid", "120363000000000000@g.us"), isGroup = true))
    }

    @Test
    fun recognisesTheShareQuestion() {
        val question = "Share with Alex\uD83C\uDFB8?"
        assertTrue(WhatsAppIds.isShareQuestion(question, "Alex\uD83C\uDFB8", direct = false))
        assertFalse(WhatsAppIds.isShareQuestion(question, "Sam", direct = false))
        assertTrue(WhatsAppIds.isShareQuestion("Vuoi condividere con +1 555 010 0123?", "Alex", direct = true))
        assertFalse(WhatsAppIds.isShareQuestion("Delete this chat?", "Alex", direct = true))
        listOf("¿Compartir con Alex?", "Mit Alex teilen?", "Mit „Alex“ teilen?", "Partager avec Alex\u00A0?", "Partager avec «\u00A0Alex\u00A0»\u00A0?", "Compartilhar com Alex?", "Share with \"Alex\"?").forEach {
            assertTrue(it, WhatsAppIds.isShareQuestion(it, "Alex", direct = false))
            assertFalse(it, WhatsAppIds.isShareQuestion(it, "Sam", direct = false))
        }
        assertFalse(WhatsAppIds.isShareQuestion("Mit Alex Smith teilen?", "Alex", direct = false))
        assertFalse(WhatsAppIds.isShareQuestion("Diesen Chat löschen?", "Alex", direct = true))
    }

    @Test
    fun stripsMessageCounterFromTitle() {
        assertEquals("Family", WhatsAppIds.cleanTitle("Family (3 messages)"))
        assertEquals("Alex Smith", WhatsAppIds.cleanTitle("Alex Smith"))
    }

    @Test
    fun matchesNamesDespiteInvisibleMarks() {
        assertTrue(WhatsAppIds.sameChatName("Film club", "\u200eFilm club"))
        assertTrue(WhatsAppIds.sameChatName("Alex \u2764\uFE0F", "Alex\u00A0\u2764"))
        assertTrue(WhatsAppIds.sameChatName("Alex (You)", "alex"))
        assertFalse(WhatsAppIds.sameChatName("Friends of Alex", "Alex"))
        assertFalse(WhatsAppIds.sameChatName("Alex", "\u200e"))
        assertFalse(WhatsAppIds.sameChatName(null, "Alex"))
    }

    @Test
    fun searchTextHasNoEmoji() {
        assertEquals("Alex", WhatsAppIds.searchText("Alex\uD83C\uDFB8"))
        assertEquals("Plan 3.0", WhatsAppIds.searchText("Plan 3.0"))
        assertEquals("\uD83C\uDFB8", WhatsAppIds.searchText("\uD83C\uDFB8"))
    }
}
