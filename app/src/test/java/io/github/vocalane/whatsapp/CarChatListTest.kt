package io.github.vocalane.whatsapp

import io.github.vocalane.R
import io.github.vocalane.car.timeAgo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarChatListTest {
    private fun recent(name: String, jid: String? = null) =
        IncomingConversation("k:$name", "com.whatsapp", name, 1L, jid, false)

    @Test
    fun onlyInternationalNumbersBecomeChatIds() {
        assertEquals("15550100123@s.whatsapp.net", WhatsAppIds.jidForPhone("+1 555 010 0123"))
        assertEquals("447700900123@s.whatsapp.net", WhatsAppIds.jidForPhone("0044 7700-900123"))
        assertNull("the country is unknown", WhatsAppIds.jidForPhone("555 0100"))
        assertNull(WhatsAppIds.jidForPhone("+12"))
        assertNull(WhatsAppIds.jidForPhone("abc"))
    }

    @Test
    fun favoriteMatchesTheSameChatByIdOrName() {
        val favorite = FavoriteContact("Alex", "15550100123@s.whatsapp.net")
        assertTrue(CarChatList.matches(favorite, recent("Alex Smith", "15550100123@s.whatsapp.net")))
        assertTrue(CarChatList.matches(favorite, recent("alex")))
        assertFalse(CarChatList.matches(favorite, recent("Sam", "15550100999@s.whatsapp.net")))
    }

    @Test
    fun favoriteKeepsItsChatId() {
        val chat = CarChatList.asConversation(FavoriteContact("Team", "120363000000000000@g.us"), "com.whatsapp")
        assertEquals("120363000000000000@g.us", chat.jid)
        assertTrue(chat.isGroup)
    }

    @Test
    fun saysHowLongAgo() {
        assertEquals(R.string.time_now to 0, timeAgo(59_000))
        assertEquals(R.string.time_minutes to 5, timeAgo(5 * 60_000L))
        assertEquals(R.string.time_hours to 3, timeAgo(3 * 3_600_000L))
        assertEquals(R.string.time_days to 2, timeAgo(49 * 3_600_000L))
    }
}
