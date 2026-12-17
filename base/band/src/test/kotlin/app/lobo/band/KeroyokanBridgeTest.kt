package app.lobo.band

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

class KeroyokanBridgeTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun mergeIndexPrependsLoboSongsAndPreservesCloudSongs() {
        val cloud = """{"schema":"bandsync-index-v1","updatedAt":"2026-12-17T14:21:24.873Z","songs":[{"id":"c1","slug":"cloud-song","title":"Cloud Track","mode":"multitrack","bpm":107.1}]}"""
        val lobo = KeroyokanSongRecord(
            songId = "abc123",
            slug = KeroyokanManifestBuilder.slugFor("abc123"),
            title = "My Track",
            artist = "My Band",
            bpm = 128.0,
            durationSec = 32.0,
        )
        val mergedStr = KeroyokanManifestBuilder.mergeSongsIndexJson(cloud, listOf(lobo))
        val root = Json.parseToJsonElement(mergedStr).jsonObject
        assertEquals("bandsync-index-v1", root["schema"]!!.jsonPrimitive.content)
        val songs = root["songs"]!!.jsonArray
        assertEquals(2, songs.size)
        assertEquals("lobo-abc123", songs[0].jsonObject["slug"]!!.jsonPrimitive.content)
        assertEquals("cloud-song", songs[1].jsonObject["slug"]!!.jsonPrimitive.content)
    }

    @Test
    fun manifestPeaksAndWavChunkSlicingProduceValidBandSyncPayload() {
        val sr = BAND_SAMPLE_RATE
        val dir = File(tmp.root, "stems").apply { mkdirs() }
        // 18 seconds -> 2 chunks (15s + 3s)
        val totalFrames = sr * 18
        val left = FloatArray(totalFrames) { i -> (0.4 * sin(2.0 * PI * 440.0 * i / sr)).toFloat() }
        val right = FloatArray(totalFrames) { i -> (0.4 * sin(2.0 * PI * 660.0 * i / sr)).toFloat() }
        val drumsWav = File(dir, "drums.wav")
        StreamingWavWriter(drumsWav, sr, 2).use { it.writeStereoFloats(left, right) }
        val vocalsWav = File(dir, "vocals.wav")
        drumsWav.copyTo(vocalsWav, overwrite = true)

        val peaks = KeroyokanManifestBuilder.computeWaveformPeaks(drumsWav, bins = 240)
        assertEquals(240, peaks.size)
        assertTrue(peaks.max() >= 0.99f)

        val clickWav = File(dir, "click.wav")
        KeroyokanManifestBuilder.renderClickStemWav(BandMetronomeEngine(sr), totalFrames.toLong(), clickWav, sr)
        assertTrue(clickWav.isFile && clickWav.length() > 44L)

        val rec = KeroyokanSongRecord(
            songId = "demo1",
            slug = KeroyokanManifestBuilder.slugFor("demo1"),
            title = "Test Song",
            artist = "Lobo",
            bpm = 120.0,
            durationSec = 18.0,
            peaks = peaks,
            stemsDirPath = dir.absolutePath,
        )
        val manifestStr = KeroyokanManifestBuilder.buildSongManifestJson(rec)
        val manifest = Json.parseToJsonElement(manifestStr).jsonObject
        assertEquals("bandsync-song-v1", manifest["schema"]!!.jsonPrimitive.content)
        val tempo100 = manifest["tempos"]!!.jsonObject["100"]!!.jsonObject
        assertEquals(2, tempo100["chunkCount"]!!.jsonPrimitive.int)
        assertEquals(0.0, tempo100["guardSec"]!!.jsonPrimitive.double, 0.0001)
        assertEquals(240, manifest["peaks"]!!.jsonArray.size)

        // Chunk 0 should be exactly 15 seconds, Chunk 1 should be exactly 3 seconds
        val chunk0 = KeroyokanManifestBuilder.sliceWavChunkBytes(drumsWav, chunkIndex = 0)
        val chunk1 = KeroyokanManifestBuilder.sliceWavChunkBytes(drumsWav, chunkIndex = 1)
        val c0File = File(tmp.root, "c0.wav").apply { writeBytes(chunk0) }
        val c1File = File(tmp.root, "c1.wav").apply { writeBytes(chunk1) }
        assertEquals((15 * sr).toLong(), RandomAccessWavReader.parseHeader(c0File).totalFrames)
        assertEquals((3 * sr).toLong(), RandomAccessWavReader.parseHeader(c1File).totalFrames)
    }
}
