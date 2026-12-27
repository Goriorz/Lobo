package com.music.spotui.social

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScrobbleManagerTest {
    @Test fun scrobbleThresholdFollowsStandardRule() {
        assertNull(ScrobbleManager.scrobbleThresholdMs(29_999L))
        assertEquals(15_000L, ScrobbleManager.scrobbleThresholdMs(30_000L))
        assertEquals(90_000L, ScrobbleManager.scrobbleThresholdMs(180_000L))
        // Tracks longer than 8 minutes cap at 4 minutes (240,000 ms).
        assertEquals(240_000L, ScrobbleManager.scrobbleThresholdMs(600_000L))
    }

    @Test fun lastFmSignatureSortsKeysAndIgnoresFormat() {
        val sigA = ScrobbleManager.lastFmSignature(
            mapOf("b" to "2", "a" to "1", "format" to "json"),
            secret = "secret",
        )
        val sigB = ScrobbleManager.lastFmSignature(
            mapOf("a" to "1", "b" to "2"),
            secret = "secret",
        )
        assertEquals(sigB, sigA)
        assertEquals(32, sigA.length)
    }
}
