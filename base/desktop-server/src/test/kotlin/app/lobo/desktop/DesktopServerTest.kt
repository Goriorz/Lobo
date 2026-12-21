package app.lobo.desktop

import app.lobo.band.StreamingWavWriter
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

class DesktopServerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun browserDiscoveryCoversWindowsAndMacOs() {
        val winPaths = DesktopBrowserManager.candidatePaths(
            os = "windows",
            env = mapOf("ProgramFiles" to "C:\\PF", "ProgramFiles(x86)" to "C:\\PF86", "LOCALAPPDATA" to "C:\\Local"),
            userHome = "C:\\Users\\Test",
        )
        assertTrue(winPaths.any { it.first == "Microsoft Edge" && it.second.endsWith("msedge.exe") })
        assertTrue(winPaths.any { it.first == "Google Chrome" && it.second.endsWith("chrome.exe") })

        val macPaths = DesktopBrowserManager.candidatePaths(os = "macos", env = emptyMap(), userHome = "/Users/test")
        assertTrue(macPaths.any { it.first == "Google Chrome" && it.second.contains("Google Chrome.app") })
        assertTrue(macPaths.any { it.first == "Microsoft Edge" && it.second.contains("Microsoft Edge.app") })
    }

    @Test
    fun desktopLogoResolverMatchesHindiaAndNormalizesDarkBufferedImage() {
        val hindiaLogopedia = """
            {
              "query": {
                "pages": [
                  {
                    "title": "Hindia",
                    "thumbnail": {"source": "https://static.wikia.nocookie.net/logopedia/images/a/ab/Hindia_logo.svg/revision/latest/scale-to-width-down/800"},
                    "categories": [
                      {"title": "Category:Music"},
                      {"title": "Category:Musicians from Indonesia"}
                    ]
                  }
                ]
              }
            }
        """.trimIndent()
        val match = DesktopLogoResolver.parseLogopediaQueryPages(
            hindiaLogopedia,
            DesktopLogoResolver.Kind.ARTIST,
            "Hindia",
        )
        assertNotNull(match)
        assertEquals("Hindia", match!!.pageTitle)

        // Black wordmark on transparent canvas -> trimmed and inverted to bright white.
        val img = BufferedImage(100, 60, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.color = Color(12, 12, 12, 255)
        g.fillRect(20, 20, 60, 20)
        g.dispose()

        val processed = DesktopLogoResolver.processBufferedImage(img)
        assertNotNull(processed)
        assertEquals(64, processed!!.width)
        assertEquals(24, processed.height)
        val center = processed.getRGB(processed.width / 2, processed.height / 2)
        val r = (center ushr 16) and 0xFF
        assertTrue("Expected inverted white pixel, got r=$r", r >= 240)

        // Opaque colorful gradient photo -> rejected.
        val photo = BufferedImage(80, 80, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until 80) for (x in 0 until 80) {
            photo.setRGB(x, y, (0xFF shl 24) or ((x * 3) shl 16) or ((y * 3) shl 8) or 140)
        }
        assertNull(DesktopLogoResolver.processBufferedImage(photo, allowOpaque = false))
    }

    @Test
    fun bandControllerSeparatesWavAndServesKeroyokanManifestAndChunks() {
        val dataDir = tmp.newFolder("lobo-data")
        val wavFile = File(tmp.root, "rehearsal.wav")
        // Write 1.5s stereo 44.1kHz test sine tone WAV.
        val sr = 44_100
        val frames = sr * 3 / 2
        val left = FloatArray(frames) { i -> (0.4 * sin(2.0 * PI * 440.0 * i / sr)).toFloat() }
        val right = FloatArray(frames) { i -> (0.4 * sin(2.0 * PI * 220.0 * i / sr)).toFloat() }
        StreamingWavWriter(wavFile, sampleRate = sr, channels = 2).use { writer ->
            writer.writeStereoFloats(left, right, 0, frames)
        }

        val band = DesktopBandController(dataDir)
        val rec = band.importWavSong(wavFile, title = "Secukupnya", artist = "Hindia", bpm = 118.0, meter = "4/4")
        assertTrue(rec.slug.startsWith("lobo-"))
        assertEquals(240, rec.peaks.size)

        val indexJson = JSONObject(band.mergedKeroyokanIndexJson(fetchCloud = false))
        assertEquals("bandsync-index-v1", indexJson.getString("schema"))
        assertEquals(1, indexJson.getJSONArray("songs").length())

        val manifestJson = JSONObject(requireNotNull(band.songManifestJson(rec.slug)))
        assertEquals("bandsync-song-v1", manifestJson.getString("schema"))
        assertTrue(manifestJson.getBoolean("hasBakedClick"))

        val chunk = requireNotNull(band.sliceStemChunk(rec.slug, "drums", 0))
        assertTrue("Expected RIFF WAV header", chunk.size > 44 && chunk[0] == 'R'.code.toByte() && chunk[1] == 'I'.code.toByte())
    }

    @Test
    fun desktopServerRespondsToHealthAndBandIndex() {
        val dataDir = tmp.newFolder("srv-data")
        val srv = LoboDesktopServer(dataDir = dataDir, appVersion = "1.0.0-beta.7", bindPort = 0).start()
        try {
            val client = OkHttpClient()
            val health = client.newCall(Request.Builder().url("http://127.0.0.1:${srv.port}/api/health").build())
                .execute().use { resp ->
                    assertEquals(200, resp.code)
                    JSONObject(resp.body!!.string())
                }
            assertTrue(health.getBoolean("ok"))
            assertEquals("1.0.0-beta.7", health.getString("version"))

            val bandRes = client.newCall(Request.Builder().url("http://127.0.0.1:${srv.port}/api/band/keroyokan/songs?cloud=0").build())
                .execute().use { resp ->
                    assertEquals(200, resp.code)
                    JSONObject(resp.body!!.string())
                }
            assertEquals("bandsync-index-v1", bandRes.getString("schema"))
        } finally {
            srv.stop()
        }
    }
}
