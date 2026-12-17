package app.lobo.band

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class BandMetronomeAndSyncTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun metronomeRendersAccentsSubdivisionsAndCountIn() {
        val sr = BAND_SAMPLE_RATE
        val metro = BandMetronomeEngine(sr).apply {
            bpm = 120.0 // 0.5 s = 22050 samples per beat
            timeSignature = TimeSignature.FOUR_FOUR
            subdivision = Subdivision.EIGHTH
            countInBars = 1
            accentBeatOne = true
            clickSound = ClickSound.WOODBLOCK
        }
        assertEquals(88_200L, metro.countInSamples())

        // Count-in bar snapshot
        val ciSnap = metro.beatSnapshotAt(-88_000L, isPlaying = true)
        assertTrue(ciSnap.isCountIn)
        assertEquals(1, ciSnap.beatInBar)
        assertEquals(4, ciSnap.countInRemaining)

        // Render 1 second starting at frame 0 (2 beats + 2 eighth subdivisions)
        val outL = FloatArray(sr)
        val outR = FloatArray(sr)
        metro.renderBlock(0L, sr, outL, outR, includeCountIn = true)
        val beat0Peak = peak(outL, 0, 1000)
        val sub0Peak = peak(outL, 11_025, 12_025)
        val beat1Peak = peak(outL, 22_050, 23_050)
        val silencePeak = peak(outL, 5_000, 9_000)

        assertTrue("Beat 1 accent should be louder than regular beat 2 ($beat0Peak vs $beat1Peak)", beat0Peak > beat1Peak)
        assertTrue("Beat 2 should be louder than eighth subdivision ($beat1Peak vs $sub0Peak)", beat1Peak > sub0Peak)
        assertTrue("Silence between clicks should be ~0, got $silencePeak", silencePeak < 0.01f)
    }

    @Test
    fun tapTempoComputesAccurateBpm() {
        val tap = TapTempoTracker()
        assertEquals(null, tap.tap(1_000L))
        val bpm1 = tap.tap(1_500L) // 500 ms -> 120 BPM
        assertNotNull(bpm1)
        assertEquals(120.0, bpm1!!, 0.01)
        val bpm2 = tap.tap(2_000L)
        assertEquals(120.0, bpm2!!, 0.01)
    }

    @Test
    fun lanBandSyncBroadcastsTempoAndTransfersAudio() {
        val clock = BandClockSync(clockMs = { 10_000L })
        clock.recordPong(clientSentMs = 9_980L, serverRecvMs = 10_500L, serverSentMs = 10_502L, clientRecvMs = 10_000L)
        assertEquals(511L, clock.offsetMs)
        assertEquals(18L, clock.bestRttMs)

        val sharedWav = File(tmp.root, "host_song.wav")
        StreamingWavWriter(sharedWav, BAND_SAMPLE_RATE, 2).use { w ->
            w.writeStereoFloats(FloatArray(4410) { 0.2f }, FloatArray(4410) { -0.2f })
        }

        val server = BandSyncServer(
            roomCode = "BAND42",
            roomName = "Studio A",
            hostMemberId = "host-1",
            hostName = "Adila",
            hostRoleLabel = "Drums",
            bindAddress = "127.0.0.1",
            onStateChanged = {},
        )
        server.audioServer.setSharedAudio("song-1", sharedWav)
        server.setHostHasAudio(true)

        val welcomed = CountDownLatch(1)
        val stateUpdated = CountDownLatch(1)
        val ponged = CountDownLatch(1)
        var latestRoom: BandSyncState? = null

        val client = BandSyncClient(
            host = "127.0.0.1",
            port = server.port,
            listener = object : BandSyncClientListener {
                override fun onConnected() {}
                override fun onMessage(message: BandServerMessage) {
                    when (message.type) {
                        BandServerMessage.WELCOME -> {
                            latestRoom = message.room
                            welcomed.countDown()
                        }
                        BandServerMessage.STATE -> {
                            latestRoom = message.room
                            if (message.room?.isPlaying == true && abs(message.room.bpm - 138.0) < 0.1) {
                                stateUpdated.countDown()
                            }
                        }
                        BandServerMessage.PONG -> ponged.countDown()
                    }
                }
                override fun onDisconnected(reason: String) {}
            },
        )

        try {
            client.connect()
            Thread.sleep(150)
            assertTrue(
                client.send(
                    BandClientMessage(
                        type = BandClientMessage.HELLO,
                        memberId = "guest-1",
                        name = "Budi",
                        roleLabel = "Bass",
                        token = server.token,
                    ),
                ),
            )
            assertTrue("Client should receive WELCOME", welcomed.await(5, TimeUnit.SECONDS))
            assertEquals(2, latestRoom?.members?.size)

            assertTrue(client.send(BandClientMessage(type = BandClientMessage.PING, clientSentMs = System.currentTimeMillis())))
            assertTrue("Client should receive PONG", ponged.await(5, TimeUnit.SECONDS))

            // Host broadcasts play + BPM change + song info
            server.updateHostState {
                it.copy(
                    bpm = 138.0,
                    timeSigNum = 3,
                    timeSigDen = 4,
                    songId = "song-1",
                    songTitle = "Demo Song",
                    isPlaying = true,
                    positionMs = 0L,
                    startAtServerMs = System.currentTimeMillis() + 600L,
                )
            }
            assertTrue("Client should receive updated BandSyncState", stateUpdated.await(5, TimeUnit.SECONDS))
            assertEquals(138.0, latestRoom!!.bpm, 0.01)
            assertEquals(TimeSignature.THREE_FOUR, latestRoom!!.timeSignature)
            assertFalse(latestRoom!!.isHost("guest-1"))

            // Download shared audio over LAN from host
            val downloaded = File(tmp.root, "guest_song.wav")
            val ok = BandLanAudioServer.downloadFromHost(
                host = "127.0.0.1",
                port = latestRoom!!.audioTransferPort,
                token = server.token,
                songId = "song-1",
                destFile = downloaded,
            )
            assertTrue("LAN audio download should succeed", ok)
            assertEquals(sharedWav.length(), downloaded.length())
        } finally {
            client.close()
            server.close()
        }
    }

    private fun peak(arr: FloatArray, from: Int, to: Int): Float {
        var m = 0f
        for (i in from until to) {
            val a = abs(arr[i])
            if (a > m) m = a
        }
        return m
    }
}
