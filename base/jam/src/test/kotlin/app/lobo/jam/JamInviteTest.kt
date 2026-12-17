package app.lobo.jam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class JamInviteTest {
    @Test
    fun roundTripsOnlineAndLanInviteUris() {
        val online = JamInvite(
            mode = JamTransportMode.ONLINE,
            roomCode = "K7M9P2",
            relayUrl = "wss://jam.example.com/ws",
            roomName = "Late Night Vibes",
        )
        val parsedOnline = JamInvite.parse(online.toUri())
        assertEquals(online, parsedOnline)

        val lan = JamInvite(
            mode = JamTransportMode.LAN,
            roomCode = "W4R8T2",
            host = "192.168.1.42",
            port = 48291,
            token = "secretToken123",
            roomName = "Kos Jam",
        )
        val parsedLan = JamInvite.parse(lan.toUri())
        assertEquals(lan, parsedLan)
    }

    @Test
    fun parsesBareRoomCodeAndLanShorthandAndChatText() {
        val fromCode = JamInvite.parse("lobo-k7m9p2", defaultRelayUrl = "wss://relay.lobo.app")
        assertNotNull(fromCode)
        assertEquals(JamTransportMode.ONLINE, fromCode!!.mode)
        assertEquals("K7M9P2", fromCode.roomCode)
        assertEquals("wss://relay.lobo.app", fromCode.relayUrl)

        val fromChat = JamInvite.parse("Join my Lobo Jam! lobo://jam?mode=online&code=Q9W8E7&relay=wss%3A%2F%2Fr.example.org")
        assertNotNull(fromChat)
        assertEquals("Q9W8E7", fromChat!!.roomCode)
        assertEquals("wss://r.example.org", fromChat.relayUrl)

        val fromLan = JamInvite.parse("192.168.43.1:50000/AB12CD")
        assertNotNull(fromLan)
        assertEquals(JamTransportMode.LAN, fromLan!!.mode)
        assertEquals("192.168.43.1", fromLan.host)
        assertEquals(50000, fromLan.port)
        assertEquals("AB12CD", fromLan.roomCode)

        assertNull(JamInvite.parse("not a valid invite link at all!"))
    }
}
