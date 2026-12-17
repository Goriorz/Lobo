package app.lobo.jam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JamClockSyncTest {
    @Test
    fun estimatesServerOffsetUsingLowestRttSamples() {
        val sync = JamClockSync()
        // True server clock is +500ms ahead of local clock.
        sync.recordPong(clientSentMs = 1_000L, serverTimeMs = 1_550L, clientReceivedMs = 1_100L) // rtt 100, offset +500
        sync.recordPong(clientSentMs = 2_000L, serverTimeMs = 2_700L, clientReceivedMs = 2_600L) // rtt 600 (noisy), offset +400
        sync.recordPong(clientSentMs = 3_000L, serverTimeMs = 3_520L, clientReceivedMs = 3_040L) // rtt 40, offset +500
        assertTrue(sync.synced)
        assertEquals(500L, sync.offsetMs)

        val pb = JamPlaybackState(
            track = JamTrack(title = "Song", artist = "Band", durationMs = 200_000L),
            isPlaying = true,
            positionMs = 10_000L,
            updatedAtServerMs = 4_500L,
            revision = 1L,
        )
        // Local time 5_000ms => server time 5_500ms => 1_000ms elapsed => 11_000ms expected.
        assertEquals(11_000L, sync.expectedPositionMs(pb, localNowMs = 5_000L))
    }

    @Test
    fun pausesAndClampsExpectedPositionAndAppliesDriftThresholds() {
        val sync = JamClockSync()
        val paused = JamPlaybackState(
            track = JamTrack(title = "Song", artist = "Band", durationMs = 60_000L),
            isPlaying = false,
            positionMs = 25_000L,
            updatedAtServerMs = 1_000L,
        )
        assertEquals(25_000L, sync.expectedPositionMs(paused, localNowMs = 99_000L))

        val pastEnd = paused.copy(isPlaying = true, positionMs = 55_000L, updatedAtServerMs = 1_000L)
        assertEquals(60_000L, sync.expectedPositionMs(pastEnd, localNowMs = 20_000L))

        assertFalse(JamClockSync.shouldSeekToCorrect(10_000L, 10_800L, explicitJump = false))
        assertTrue(JamClockSync.shouldSeekToCorrect(10_000L, 11_300L, explicitJump = false))
        assertTrue(JamClockSync.shouldSeekToCorrect(10_000L, 10_600L, explicitJump = true))
    }
}
