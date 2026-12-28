package io.github.vocalane.audio

import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Writes Opus packets as an Ogg Opus file (RFC 7845). Android's own MediaMuxer gives the first page a wrong time and
 * never marks the end: Android plays that, but the reference library and some recipients' WhatsApp refuse the file.
 */
object OggOpusWriter {
    /** Encoder delay at 48 kHz: 6.5 ms, what libopus adds. Players skip it. */
    const val PRE_SKIP = 312
    private const val PACKETS_PER_PAGE = 50
    private const val FIRST = 2
    private const val LAST = 4

    /** [samples] is the length of the original recording, at [sampleRate]. */
    fun write(out: OutputStream, packets: List<ByteArray>, sampleRate: Int, samples: Long, serial: Int) {
        require(packets.isNotEmpty()) { "No audio" }
        val head = ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN)
            .put("OpusHead".toByteArray()).put(1).put(1)
            .putShort(PRE_SKIP.toShort()).putInt(sampleRate).putShort(0).put(0).array()
        val vendor = "Vocalane".toByteArray()
        val tags = ByteBuffer.allocate(16 + vendor.size).order(ByteOrder.LITTLE_ENDIAN)
            .put("OpusTags".toByteArray()).putInt(vendor.size).put(vendor).putInt(0).array()
        var sequence = 0
        out.write(page(listOf(head), FIRST, 0, serial, sequence++))
        out.write(page(listOf(tags), 0, 0, serial, sequence++))

        val end = PRE_SKIP + samples * 48_000 / sampleRate
        var position = 0L
        val pages = packets.chunked(PACKETS_PER_PAGE)
        pages.forEachIndexed { i, group ->
            val start = position
            position += group.sumOf(::duration)
            val last = i == pages.lastIndex
            // The last page may end early, to cut the padding of the last packet.
            val granule = if (last) end.coerceIn(minOf(start + 1, position), position) else position
            out.write(page(group, if (last) LAST else 0, granule, serial, sequence++))
        }
    }

    /** Samples at 48 kHz in a packet, from its first bytes (RFC 6716, section 3.1). */
    fun duration(packet: ByteArray): Long {
        if (packet.isEmpty()) return 0
        val toc = packet[0].toInt() and 0xFF
        val config = toc shr 3
        val frame = when {
            config < 12 -> longArrayOf(480, 960, 1920, 2880)[config and 3]
            config < 16 -> longArrayOf(480, 960)[config and 1]
            else -> longArrayOf(120, 240, 480, 960)[config and 3]
        }
        val frames = when (toc and 3) {
            0 -> 1
            1, 2 -> 2
            else -> if (packet.size > 1) packet[1].toInt() and 0x3F else 0
        }
        return frame * frames
    }

    private fun page(packets: List<ByteArray>, flags: Int, granule: Long, serial: Int, sequence: Int): ByteArray {
        val lacing = packets.flatMap { p -> List(p.size / 255) { 255 } + (p.size % 255) }
        require(lacing.size <= 255) { "Page too long" }
        val page = ByteBuffer.allocate(27 + lacing.size + packets.sumOf { it.size }).order(ByteOrder.LITTLE_ENDIAN)
            .put("OggS".toByteArray()).put(0).put(flags.toByte())
            .putLong(granule).putInt(serial).putInt(sequence).putInt(0).put(lacing.size.toByte())
        lacing.forEach { page.put(it.toByte()) }
        packets.forEach { page.put(it) }
        return page.putInt(22, crc(page.array())).array()
    }

    private val CRC_TABLE = IntArray(256) { i ->
        var r = i shl 24
        repeat(8) { r = if (r < 0) (r shl 1) xor 0x04C11DB7 else r shl 1 }
        r
    }

    fun crc(data: ByteArray): Int {
        var crc = 0
        for (b in data) crc = (crc shl 8) xor CRC_TABLE[(crc ushr 24) xor (b.toInt() and 0xFF)]
        return crc
    }
}
