package io.github.vocalane.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceConfirmTest {
    private val rate = 16_000

    /** [ms] of a constant-amplitude signal, 16-bit little endian. */
    private fun tone(ms: Int, amplitude: Int): ByteArray {
        val samples = rate * ms / 1000
        return ByteArray(samples * 2).also { out ->
            for (i in 0 until samples) {
                val v = if (i % 2 == 0) amplitude else -amplitude
                out[2 * i] = (v and 0xFF).toByte()
                out[2 * i + 1] = (v shr 8).toByte()
            }
        }
    }

    private fun feed(detector: SilenceDetector, pcm: ByteArray): Boolean {
        var stopped = false
        pcm.toList().chunked(640).forEach { chunk -> if (detector.feed(chunk.toByteArray(), chunk.size)) stopped = true }
        return stopped
    }

    @Test fun stopsAfterFiveSecondsOfQuietFollowingSpeech() {
        val d = SilenceDetector(rate)
        assertFalse(feed(d, tone(500, 100)))    // car noise
        assertFalse(feed(d, tone(2_000, 6_000))) // talking
        assertTrue(d.heardSpeech)
        assertFalse(feed(d, tone(4_800, 120)))   // pause shorter than 5 s
        assertTrue(feed(d, tone(400, 120)))      // now 5 s of quiet
    }

    @Test fun shortPausesDoNotStop() {
        val d = SilenceDetector(rate)
        repeat(4) {
            assertFalse(feed(d, tone(1_000, 5_000)))
            assertFalse(feed(d, tone(3_000, 100)))
        }
    }

    @Test fun silenceOnlyMeansNobodySpoke() {
        val d = SilenceDetector(rate)
        assertFalse(feed(d, tone(9_000, 200)))  // more time to start talking
        assertTrue(feed(d, tone(1_200, 200)))
        assertFalse(d.heardSpeech)
    }

    @Test fun understandsItalianAndEnglishAnswers() {
        assertEquals(VoiceAnswer.Answer.YES, VoiceAnswer.match(listOf("Sì")))
        assertEquals(VoiceAnswer.Answer.YES, VoiceAnswer.match(listOf("sì invialo pure")))
        assertEquals(VoiceAnswer.Answer.YES, VoiceAnswer.match(listOf("yes please")))
        assertEquals(VoiceAnswer.Answer.NO, VoiceAnswer.match(listOf("no grazie")))
        assertEquals(VoiceAnswer.Answer.NO, VoiceAnswer.match(listOf("Annulla")))
        assertEquals(VoiceAnswer.Answer.REPLAY, VoiceAnswer.match(listOf("fammelo riascoltare")))
        assertEquals(VoiceAnswer.Answer.REPLAY, VoiceAnswer.match(listOf("listen")))
        assertEquals(VoiceAnswer.Answer.YES, VoiceAnswer.match(listOf("boh", "si")))
        assertNull(VoiceAnswer.match(listOf("che ore sono")))
        assertNull(VoiceAnswer.match(emptyList()))
    }

    @Test fun understandsTheOtherLanguages() {
        fun check(expected: VoiceAnswer.Answer, vararg said: String) =
            said.forEach { assertEquals(it, expected, VoiceAnswer.match(listOf(it))) }
        check(VoiceAnswer.Answer.YES, "sí", "envíalo", "ja", "ja bitte senden", "oui", "oui envoyez", "sim", "sim pode enviar")
        check(VoiceAnswer.Answer.NO, "cancelar", "nein", "nicht senden", "non", "n'envoie pas", "não", "não envie", "don't send it")
        check(VoiceAnswer.Answer.REPLAY, "escuchar", "anhören", "écouter", "ouvir")
    }
}
