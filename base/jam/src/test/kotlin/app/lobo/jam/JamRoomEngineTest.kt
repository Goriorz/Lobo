package app.lobo.jam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JamRoomEngineTest {

    private var now = 1_000_000L

    private fun track(title: String, spId: String = "", ytmId: String = "", dur: Long = 180_000L) = JamTrack(
        title = title,
        artist = "Artist",
        durationMs = dur,
        spotifyId = spId,
        ytmVideoId = ytmId,
    )

    @Test
    fun enforcesPermissionModesAcrossPlaybackAndQueue() {
        val engine = JamRoomEngine(
            roomCode = "ABC123",
            roomName = "Test Jam",
            mode = JamTransportMode.ONLINE,
            initialHostId = "host-1",
            initialPermissionMode = JamPermissionMode.HOST_ONLY,
            clock = { now },
        )
        engine.join("host-1", "Host", "Spotify", requestHost = true)
        engine.join("guest-1", "Guest", "YT Music")

        // HOST_ONLY: guest cannot add to queue or control playback.
        val qDenied = engine.handle("guest-1", JamClientMessage(type = JamClientMessage.QUEUE_ADD, track = track("Song A", spId = "sp1")))
        assertTrue(qDenied is JamRoomEngine.Result.Rejected)

        val playDenied = engine.handle("guest-1", JamClientMessage(type = JamClientMessage.CONTROL, action = JamControlAction.PAUSE))
        assertTrue(playDenied is JamRoomEngine.Result.Rejected)

        // Host switches to QUEUE_ONLY: guest can add to queue, still cannot pause.
        val switched = engine.handle("host-1", JamClientMessage(type = JamClientMessage.SET_PERMISSION, permissionMode = JamPermissionMode.QUEUE_ONLY))
        assertTrue(switched is JamRoomEngine.Result.Broadcast)

        // Host starts a song first.
        engine.handle("host-1", JamClientMessage(type = JamClientMessage.SET_PLAYBACK, track = track("Now", spId = "sp0"), isPlaying = true, positionMs = 0L))

        val qAllowed = engine.handle("guest-1", JamClientMessage(type = JamClientMessage.QUEUE_ADD, track = track("Guest Song", ytmId = "yt1")))
        assertTrue(qAllowed is JamRoomEngine.Result.Broadcast)
        assertEquals(1, engine.snapshot().queue.size)
        assertEquals("Guest", engine.snapshot().queue.first().addedByName)

        val pauseStillDenied = engine.handle("guest-1", JamClientMessage(type = JamClientMessage.CONTROL, action = JamControlAction.PAUSE))
        assertTrue(pauseStillDenied is JamRoomEngine.Result.Rejected)

        // Host switches to COLLABORATIVE: guest can pause and seek.
        engine.handle("host-1", JamClientMessage(type = JamClientMessage.SET_PERMISSION, permissionMode = JamPermissionMode.COLLABORATIVE))
        val pauseOk = engine.handle("guest-1", JamClientMessage(type = JamClientMessage.CONTROL, action = JamControlAction.PAUSE, positionMs = 12_000L))
        assertTrue(pauseOk is JamRoomEngine.Result.Broadcast)
        assertFalse(engine.snapshot().playback.isPlaying)
        assertEquals(12_000L, engine.snapshot().playback.positionMs)
    }

    @Test
    fun nextAndPreviousMaintainHistoryAndQueueOrder() {
        val engine = JamRoomEngine("K7M9P2", "Night Jam", JamTransportMode.LAN, "host", clock = { now })
        engine.join("host", "Host", "Spotify", requestHost = true)
        engine.handle("host", JamClientMessage(type = JamClientMessage.SET_PLAYBACK, track = track("Track 1", spId = "1"), isPlaying = true, positionMs = 0L))
        engine.handle("host", JamClientMessage(type = JamClientMessage.QUEUE_ADD, track = track("Track 2", spId = "2")))
        engine.handle("host", JamClientMessage(type = JamClientMessage.QUEUE_ADD, track = track("Track 3", spId = "3")))

        now += 10_000L
        engine.handle("host", JamClientMessage(type = JamClientMessage.CONTROL, action = JamControlAction.NEXT))
        assertEquals("Track 2", engine.snapshot().playback.track?.title)
        assertEquals(listOf("Track 3"), engine.snapshot().queue.map { it.title })
        assertEquals(listOf("Track 1"), engine.snapshot().history.map { it.title })

        // Past 3 s: previous restarts Track 2.
        now += 5_000L
        engine.handle("host", JamClientMessage(type = JamClientMessage.CONTROL, action = JamControlAction.PREVIOUS))
        assertEquals("Track 2", engine.snapshot().playback.track?.title)
        assertEquals(0L, engine.snapshot().playback.positionMs)

        // Under 3 s: previous pops Track 1 from history and pushes Track 2 back to queue front.
        now += 1_000L
        engine.handle("host", JamClientMessage(type = JamClientMessage.CONTROL, action = JamControlAction.PREVIOUS))
        assertEquals("Track 1", engine.snapshot().playback.track?.title)
        assertEquals(listOf("Track 2", "Track 3"), engine.snapshot().queue.map { it.title })
    }

    @Test
    fun onlinePromotesNextHostWhileLanClosesWhenHostLeaves() {
        val online = JamRoomEngine("ON1234", "Online", JamTransportMode.ONLINE, "host", clock = { now })
        online.join("host", "Host", "Spotify", requestHost = true)
        now += 100L
        online.join("g1", "Alice", "YT Music")
        now += 100L
        online.join("g2", "Bob", "Extensions")

        val promoted = online.leave("host")
        assertTrue(promoted is JamRoomEngine.Result.Broadcast)
        assertEquals("g1", online.snapshot().hostId)
        assertTrue(online.snapshot().member("g1")!!.isHost)

        val lan = JamRoomEngine("LN1234", "LAN", JamTransportMode.LAN, "host", clock = { now })
        lan.join("host", "Host", "Spotify", requestHost = true)
        lan.join("g1", "Alice", "YT Music")
        val closed = lan.leave("host")
        assertTrue(closed is JamRoomEngine.Result.RoomClosed)
    }
}
