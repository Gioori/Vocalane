package io.github.vocalane.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLevelTest {
    private fun pcm(vararg samples: Int) =
        samples.flatMap { listOf(it.toByte(), (it shr 8).toByte()) }.toByteArray()

    @Test fun softRecordingGetsLouderWithinTheLimit() {
        assertArrayEquals(pcm(600, -600, 0), louder(pcm(100, -100, 0)))
        assertArrayEquals(pcm(26_000, -13_000), louder(pcm(13_000, -6_500)))
    }

    @Test fun loudOrSilentRecordingIsUntouched() {
        assertArrayEquals(pcm(32_767, -32_768), louder(pcm(32_767, -32_768)))
        assertArrayEquals(pcm(0, 0), louder(pcm(0, 0)))
        assertEquals(0, louder(ByteArray(0)).size)
    }

    @Test fun softVoiceCountsOnThePhoneButNotInTheCar() {
        val quiet = pcm(*IntArray(1_600) { 10 })
        val voice = pcm(*IntArray(1_600) { if (it % 2 == 0) 250 else -250 })
        val phone = SilenceDetector(16_000, minSpeechMs = 100, minLevel = 120.0)
        val car = SilenceDetector(16_000)
        for (d in listOf(phone, car)) { d.feed(quiet, quiet.size); repeat(3) { d.feed(voice, voice.size) } }
        assertTrue(phone.heardSpeech)
        assertFalse(car.heardSpeech)
    }
}
