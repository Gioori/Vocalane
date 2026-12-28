package io.github.vocalane.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StartToneTest {
    @Test
    fun `silence first, then an audible tone`() {
        val pcm = StartTone.pcm(16_000)
        val lead = 16 * StartTone.LEAD_MS * 2
        assertEquals(lead + 16 * StartTone.TONE_MS * 2, pcm.size)
        assertTrue(pcm.take(lead).all { it == 0.toByte() })
        val loudest = (lead until pcm.size step 2).maxOf { (pcm[it].toInt() and 0xFF) or (pcm[it + 1].toInt() shl 8) }
        assertTrue(loudest > 15_000)
    }

    private fun noise(ms: Int) = ByteArray(16 * ms * 2).also { out ->
        val random = java.util.Random(1)
        for (i in 0 until out.size / 2) {
            val v = (random.nextGaussian() * 300).toInt()
            out[2 * i] = v.toByte()
            out[2 * i + 1] = (v shr 8).toByte()
        }
    }

    @Test
    fun `tone is cut out however late it comes`() {
        val tone = StartTone.pcm(16_000).let { it.copyOfRange(16 * StartTone.LEAD_MS * 2, it.size) }
        for (late in listOf(0, 90, 700, 1_800)) {
            val kept = StartTone.removeFrom(noise(late) + tone + noise(3_000), 16_000).size / 32
            assertTrue("late $late kept $kept", kept in 2_900..2_960)
        }
    }

    @Test
    fun `recording without the tone is left alone`() {
        val pcm = noise(3_000)
        assertTrue(StartTone.removeFrom(pcm, 16_000) === pcm)
    }
}
