package io.github.vocalane.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class OggOpusWriterTest {
    /** 20 ms packets, like the phone's encoder makes. */
    private fun packets(n: Int, size: Int = 40) = List(n) { ByteArray(size).also { p -> p[0] = 0x48 } }

    private data class Page(val flags: Int, val granule: Long, val packets: Int, val crcOk: Boolean)

    private fun pages(data: ByteArray): List<Page> {
        val found = mutableListOf<Page>()
        var at = 0
        while (at < data.size) {
            val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val segments = data[at + 26].toInt() and 0xFF
            val lacing = (0 until segments).map { data[at + 27 + it].toInt() and 0xFF }
            val size = 27 + segments + lacing.sum()
            val page = data.copyOfRange(at, at + size)
            for (i in 22..25) page[i] = 0
            found += Page(data[at + 5].toInt(), b.getLong(at + 6), lacing.count { it < 255 }, OggOpusWriter.crc(page) == b.getInt(at + 22))
            at += size
        }
        return found
    }

    @Test
    fun timesFlagsAndChecksumsAreRight() {
        val out = ByteArrayOutputStream()
        OggOpusWriter.write(out, packets(120), 16_000, 38_000, 7)
        val pages = pages(out.toByteArray())
        assertTrue(pages.all { it.crcOk })
        assertEquals(listOf(2, 0, 0, 0, 4), pages.map { it.flags })
        assertEquals(listOf(0L, 0L, 48_000L, 96_000L, 312L + 38_000 * 3), pages.map { it.granule })
        assertEquals(120, pages.drop(2).sumOf { it.packets })
    }

    @Test
    fun longPacketsAndShortNotesWork() {
        val out = ByteArrayOutputStream()
        OggOpusWriter.write(out, packets(1, size = 255), 16_000, 100, 7)
        assertEquals(listOf(1, 1, 1), pages(out.toByteArray()).map { it.packets })
        assertEquals(960L, OggOpusWriter.duration(byteArrayOf(0x48)))
        assertEquals(960L, OggOpusWriter.duration(byteArrayOf(0xB8.toByte())))
    }
}
