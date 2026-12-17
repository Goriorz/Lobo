package app.lobo.jam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class LanJamIntegrationTest {
    @Test
    fun lanHostAndGuestHandshakeAndSyncPlaybackOverTcp() {
        val hostStates = mutableListOf<JamServerMessage>()
        val server = LanJamServer(
            roomCode = "L0B099",
            roomName = "Local Test",
            hostMemberId = "host-1",
            hostName = "Host Phone",
            hostSourceLabel = "Spotify",
            bindAddress = "127.0.0.1",
            bindPort = 0,
            onHostState = { synchronized(hostStates) { hostStates += it } },
        ).start()

        val welcomeLatch = CountDownLatch(1)
        val syncLatch = CountDownLatch(1)
        val pongLatch = CountDownLatch(1)
        val syncedTitle = AtomicReference<String>("")

        lateinit var client: LanJamClient
        client = LanJamClient(
            host = "127.0.0.1",
            port = server.port,
            listener = object : JamTransportListener {
                override fun onConnected() {
                    client.send(
                        JamClientMessage(
                            type = JamClientMessage.HELLO,
                            memberId = "guest-1",
                            name = "Guest Phone",
                            sourceLabel = "YT Music",
                            roomCode = server.roomCode,
                            token = server.token,
                            role = "guest",
                        ),
                    )
                }

                override fun onMessage(message: JamServerMessage) {
                    when (message.type) {
                        JamServerMessage.WELCOME -> {
                            welcomeLatch.countDown()
                            client.send(JamClientMessage(type = JamClientMessage.PING, clientSentMs = 12345L))
                        }
                        JamServerMessage.PONG -> {
                            if (message.clientSentMs == 12345L) pongLatch.countDown()
                        }
                        JamServerMessage.ROOM_STATE -> {
                            val title = message.room?.playback?.track?.title.orEmpty()
                            if (title == "Bohemian Rhapsody") {
                                syncedTitle.set(title)
                                syncLatch.countDown()
                            }
                        }
                    }
                }

                override fun onDisconnected(reason: String, willReconnect: Boolean) = Unit
            },
        )

        try {
            client.connect()
            assertTrue("Guest should receive WELCOME", welcomeLatch.await(5, TimeUnit.SECONDS))
            assertTrue("Guest should receive PONG", pongLatch.await(5, TimeUnit.SECONDS))

            server.dispatchHostAction(
                JamClientMessage(
                    type = JamClientMessage.SET_PLAYBACK,
                    track = JamTrack(title = "Bohemian Rhapsody", artist = "Queen", spotifyId = "7tFiyTwD0nx5a1eklYtX2J", durationMs = 354_000L),
                    isPlaying = true,
                    positionMs = 15_000L,
                ),
            )
            assertTrue("Guest should receive synced track", syncLatch.await(5, TimeUnit.SECONDS))
            assertEquals("Bohemian Rhapsody", syncedTitle.get())
            assertEquals(2, server.currentState().members.size)
        } finally {
            client.close()
            server.stop()
        }
    }
}
