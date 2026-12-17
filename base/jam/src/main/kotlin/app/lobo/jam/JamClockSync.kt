package app.lobo.jam

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * NTP-style clock offset estimator and playback drift calculator for Lobo Jam.
 *
 * Estimates `offsetMs = serverTimeMs - localTimeMs` by keeping the lowest-RTT samples in a
 * sliding window, reducing jitter on mobile/Wi-Fi networks.
 */
class JamClockSync(
    private val maxSamples: Int = 8,
    private val maxAcceptedRttMs: Long = 4_000L,
) {
    private data class Sample(val offsetMs: Long, val rttMs: Long)

    private val lock = Any()
    private val samples = ArrayDeque<Sample>()

    @Volatile
    var offsetMs: Long = 0L
        private set

    @Volatile
    var lastRttMs: Long = 0L
        private set

    @Volatile
    var synced: Boolean = false
        private set

    /**
     * Records a ping/pong exchange.
     * Assuming symmetric latency, the server timestamp corresponds to the midpoint of
     * [clientSentMs] and [clientReceivedMs].
     */
    fun recordPong(clientSentMs: Long, serverTimeMs: Long, clientReceivedMs: Long): Long {
        val rtt = (clientReceivedMs - clientSentMs).coerceAtLeast(0L)
        if (rtt > maxAcceptedRttMs) return offsetMs
        val midpoint = clientSentMs + rtt / 2L
        val sampleOffset = serverTimeMs - midpoint
        synchronized(lock) {
            if (samples.size >= maxSamples) samples.removeFirst()
            samples.addLast(Sample(sampleOffset, rtt))
            // Keep the lowest-RTT half of samples (minimum 1) and take their median offset.
            val bestCount = ((samples.size + 1) / 2).coerceAtLeast(1)
            val bestOffsets = samples.sortedBy { it.rttMs }.take(bestCount).map { it.offsetMs }.sorted()
            offsetMs = bestOffsets[bestOffsets.size / 2]
            lastRttMs = rtt
            synced = true
            return offsetMs
        }
    }

    /** Seeds an approximate offset from a welcome/room_state server timestamp when no pong yet. */
    fun seedFromServerTime(serverTimeMs: Long, localNowMs: Long) {
        if (synced || serverTimeMs <= 0L) return
        synchronized(lock) {
            if (!synced) {
                offsetMs = serverTimeMs - localNowMs
            }
        }
    }

    fun reset() {
        synchronized(lock) {
            samples.clear()
            offsetMs = 0L
            lastRttMs = 0L
            synced = false
        }
    }

    fun serverNowMs(localNowMs: Long = System.currentTimeMillis()): Long = localNowMs + offsetMs

    /**
     * Computes where [playback] should be positioned right now on the shared timeline.
     */
    fun expectedPositionMs(
        playback: JamPlaybackState,
        localNowMs: Long = System.currentTimeMillis(),
    ): Long {
        val base = playback.positionMs.coerceAtLeast(0L)
        val raw = if (!playback.isPlaying || playback.updatedAtServerMs <= 0L) {
            base
        } else {
            val elapsed = (serverNowMs(localNowMs) - playback.updatedAtServerMs).coerceAtLeast(0L)
            base + (elapsed * playback.playbackRate).roundToLong()
        }
        val dur = playback.track?.durationMs ?: 0L
        return if (dur > 0L) raw.coerceIn(0L, dur) else raw.coerceAtLeast(0L)
    }

    companion object {
        /** Ignore minor drift under this threshold while continuously playing to avoid audio stutter. */
        const val CONTINUOUS_DRIFT_THRESHOLD_MS = 1_200L

        /** Tighter threshold applied after an explicit seek/play/track transition. */
        const val EXPLICIT_SEEK_THRESHOLD_MS = 500L

        fun shouldSeekToCorrect(
            localPositionMs: Long,
            expectedPositionMs: Long,
            explicitJump: Boolean = false,
        ): Boolean {
            val threshold = if (explicitJump) EXPLICIT_SEEK_THRESHOLD_MS else CONTINUOUS_DRIFT_THRESHOLD_MS
            return abs(localPositionMs - expectedPositionMs) >= threshold
        }
    }
}
