package io.github.vocalane.audio

import org.junit.Assert.*
import org.junit.Test

class RecordingStateTest {
    @Test fun successfulRecordingAndShare() {
        val path = listOf(
            Phase.IDLE, Phase.PREPARING, Phase.RECORDING, Phase.STOPPING,
            Phase.READY_TO_SHARE, Phase.SHARING, Phase.READY_TO_SHARE
        )
        path.zipWithNext().forEach { (from, to) -> assertTrue("$from -> $to", from.allows(to)) }
    }

    @Test fun duplicateStartIsRejected() {
        assertFalse(Phase.PREPARING.allows(Phase.PREPARING))
        assertFalse(Phase.RECORDING.allows(Phase.PREPARING))
        assertFalse(Phase.STOPPING.allows(Phase.PREPARING))
    }

    @Test fun cannotShareAnUnfinishedCapture() {
        listOf(Phase.IDLE, Phase.PREPARING, Phase.RECORDING, Phase.STOPPING, Phase.ERROR, Phase.CANCELLED)
            .forEach { assertFalse(it.allows(Phase.SHARING)) }
    }

    @Test fun activeCaptureCanFail() {
        listOf(Phase.PREPARING, Phase.RECORDING, Phase.STOPPING)
            .forEach { assertTrue(it.allows(Phase.ERROR)) }
    }

    @Test fun cancelAndRetry() {
        assertTrue(Phase.RECORDING.allows(Phase.CANCELLED))
        assertTrue(Phase.CANCELLED.allows(Phase.PREPARING))
        assertTrue(Phase.ERROR.allows(Phase.PREPARING))
    }

    @Test fun cannotReturnCancelledRecordingAsValid() {
        assertFalse(Phase.RECORDING.allows(Phase.READY_TO_SHARE))
        assertFalse(Phase.CANCELLED.allows(Phase.SHARING))
    }

    @Test fun onlyActiveOperationsAreBusy() {
        val busy = setOf(Phase.PREPARING, Phase.RECORDING, Phase.STOPPING, Phase.SHARING)
        Phase.entries.forEach { assertEquals(it in busy, RecordingState(it).busy) }
    }

    @Test fun eachTransitionMatchesTheSpecification() {
        val expected = mapOf(
            Phase.IDLE to setOf(Phase.PREPARING, Phase.READY_TO_SHARE, Phase.ERROR),
            Phase.PREPARING to setOf(Phase.RECORDING, Phase.ERROR, Phase.CANCELLED),
            Phase.RECORDING to setOf(Phase.STOPPING, Phase.CANCELLED, Phase.ERROR),
            Phase.STOPPING to setOf(Phase.READY_TO_SHARE, Phase.ERROR),
            Phase.READY_TO_SHARE to setOf(Phase.IDLE, Phase.PREPARING, Phase.SHARING),
            Phase.SHARING to setOf(Phase.READY_TO_SHARE),
            Phase.ERROR to setOf(Phase.IDLE, Phase.PREPARING, Phase.READY_TO_SHARE),
            Phase.CANCELLED to setOf(Phase.IDLE, Phase.PREPARING, Phase.READY_TO_SHARE)
        )
        Phase.entries.forEach { from ->
            Phase.entries.forEach { to -> assertEquals("$from -> $to", to in expected.getValue(from), from.allows(to)) }
        }
    }
}
