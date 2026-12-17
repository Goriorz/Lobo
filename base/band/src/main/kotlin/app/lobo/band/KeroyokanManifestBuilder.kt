package app.lobo.band

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Persistent metadata for a Lobo-processed song exposed directly into BS-01 BANDSYNC
 * (`https://band.keroyokan.com`) via `/api/songs`, `/api/songs/{slug}/manifest`, and
 * `/api/songs/{slug}/chunk/{tempoPct}/{stemId}/{chunkIndex}`.
 */
@Serializable
data class KeroyokanSongRecord(
    val songId: String,
    val slug: String,
    val title: String,
    val artist: String = "",
    val bpm: Double = 120.0,
    val meter: String = "4/4",
    val beatsPerBar: Int = 4,
    val durationSec: Double = 0.0,
    val sampleRate: Int = BAND_SAMPLE_RATE,
    val beats: List<Double> = emptyList(),
    val downbeats: List<Double> = emptyList(),
    val peaks: List<Float> = emptyList(),
    val updatedAtIso: String = "",
    /** Directory holding drums.wav, bass.wav, other.wav, vocals.wav, and click.wav. */
    val stemsDirPath: String = "",
)

/**
 * Generates 100% spec-compatible `bandsync-index-v1`, `bandsync-song-v1`, 240-bin waveform peaks,
 * and on-the-fly 15-second PCM WAV stem chunks for BS-01 BANDSYNC (`band.keroyokan.com`).
 */
object KeroyokanManifestBuilder {
    const val LOBO_SLUG_PREFIX = "lobo-"
    const val CHUNK_DURATION_SEC = 15

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    /** Stem slots matching BS-01 BANDSYNC's exact role-preset categories (`drums`, `bass`, `other`, `vocals`, `click`). */
    val STEM_DEFS: List<Triple<String, String, String>> = listOf(
        Triple("drums", "Drums", "drums"),
        Triple("bass", "Bass", "bass"),
        Triple("other_synth", "Other / Synth", "other"),
        Triple("vocals", "Vocals", "vocals"),
        Triple("click", "Click & Count-In", "click"),
    )

    fun slugFor(songId: String): String = "$LOBO_SLUG_PREFIX${songId.lowercase().replace(Regex("[^a-z0-9_-]"), "")}"

    fun isLoboSlug(slug: String): Boolean = slug.startsWith(LOBO_SLUG_PREFIX)

    fun stemFileFor(stemsDir: File, stemId: String): File = when (stemId) {
        "drums" -> File(stemsDir, "drums.wav")
        "bass" -> File(stemsDir, "bass.wav")
        "other_synth", "other", "guitar", "piano" -> File(stemsDir, "other.wav")
        "vocals" -> File(stemsDir, "vocals.wav")
        "click" -> File(stemsDir, "click.wav")
        else -> File(stemsDir, "$stemId.wav")
    }

    /** Computes [bins] normalized peak magnitudes in `[0f, 1f]` for BS-01 BANDSYNC's waveform bar. */
    fun computeWaveformPeaks(wavFile: File, bins: Int = 240): List<Float> {
        if (!wavFile.isFile || bins <= 0) return List(max(1, bins)) { 0f }
        return RandomAccessWavReader(wavFile).use { reader ->
            val totalFrames = reader.info.totalFrames
            if (totalFrames <= 0L) return@use List(bins) { 0f }
            val framesPerBin = max(1L, totalFrames / bins)
            val peaks = FloatArray(bins)
            val scratch = ShortArray(4096 * 2)
            var maxPeak = 1e-6f
            for (b in 0 until bins) {
                val start = (b.toLong() * totalFrames) / bins
                val end = min(totalFrames, start + framesPerBin)
                // Sample up to 4096 frames per bin evenly for fast computation (~15ms per song).
                val readLen = min(4096L, end - start).toInt().coerceAtLeast(1)
                val got = reader.readStereoShorts(start, readLen, scratch)
                var localMax = 0f
                for (i in 0 until got * 2) {
                    val v = abs(scratch[i].toInt()) / 32768f
                    if (v > localMax) localMax = v
                }
                peaks[b] = localMax
                if (localMax > maxPeak) maxPeak = localMax
            }
            peaks.map { p -> ((p / maxPeak).coerceIn(0f, 1f) * 1000f).roundToInt() / 1000f }
        }
    }

    /**
     * Renders a sample-accurate click WAV track for [durationFrames] using [metronome] so
     * BS-01 BANDSYNC's `CLK` channel has a crisp, beat-grid-locked click stream.
     */
    fun renderClickStemWav(
        metronome: BandMetronomeEngine,
        durationFrames: Long,
        outFile: File,
        sampleRate: Int = BAND_SAMPLE_RATE,
    ): File {
        val block = 4096
        val clickL = FloatArray(block)
        val clickR = FloatArray(block)
        StreamingWavWriter(outFile, sampleRate = sampleRate, channels = 2).use { writer ->
            var pos = 0L
            while (pos < durationFrames) {
                val n = min(block.toLong(), durationFrames - pos).toInt()
                clickL.fill(0f, 0, n)
                clickR.fill(0f, 0, n)
                metronome.renderBlock(pos, n, clickL, clickR, includeCountIn = false)
                writer.writeStereoFloats(clickL, clickR, 0, n)
                pos += n
            }
        }
        return outFile
    }

    /**
     * Slices `[chunkIndex * chunkDurationSec .. (chunkIndex + 1) * chunkDurationSec)` directly out
     * of a 16-bit stereo WAV stem and wraps it in a standalone 44-byte RIFF/WAVE payload ready for
     * `AudioContext.decodeAudioData()` with `guardSec = 0.0`.
     */
    fun sliceWavChunkBytes(
        wavFile: File,
        chunkIndex: Int,
        chunkDurationSec: Int = CHUNK_DURATION_SEC,
    ): ByteArray {
        require(chunkIndex >= 0) { "Negative chunk index: $chunkIndex" }
        RandomAccessWavReader(wavFile).use { reader ->
            val sr = reader.info.sampleRate
            val totalFrames = reader.info.totalFrames
            val startFrame = chunkIndex.toLong() * chunkDurationSec * sr
            val wantedFrames = if (startFrame >= totalFrames) {
                0
            } else {
                min(chunkDurationSec.toLong() * sr, totalFrames - startFrame).toInt()
            }
            val actualFrames = max(1, wantedFrames)
            val dataBytes = actualFrames.toLong() * 4L // stereo 16-bit PCM = 4 bytes/frame
            val baos = ByteArrayOutputStream(StreamingWavWriter.HEADER_BYTES + dataBytes.toInt())
            baos.write(StreamingWavWriter.buildHeader(sampleRate = sr, channels = 2, dataBytes = dataBytes))

            if (wantedFrames > 0) {
                val bufFrames = 4096
                val shorts = ShortArray(bufFrames * 2)
                val raw = ByteArray(bufFrames * 4)
                var remaining = wantedFrames
                var pos = startFrame
                while (remaining > 0) {
                    val step = min(bufFrames, remaining)
                    val got = reader.readStereoShorts(pos, step, shorts)
                    if (got <= 0) break
                    var bi = 0
                    for (i in 0 until got * 2) {
                        val s = shorts[i].toInt()
                        raw[bi++] = (s and 0xFF).toByte()
                        raw[bi++] = ((s ushr 8) and 0xFF).toByte()
                    }
                    baos.write(raw, 0, got * 4)
                    pos += got
                    remaining -= got
                }
            } else {
                // Single silent stereo frame so decodeAudioData never throws on trailing edge.
                baos.write(ByteArray(4))
            }
            return baos.toByteArray()
        }
    }

    /**
     * Merges Lobo's prepared songs (prefixed `lobo-...`) on top of the live cloud `GET /api/songs`
     * response from `https://band.keroyokan.com/api/songs`, preserving all live cloud songs intact.
     */
    fun mergeSongsIndexJson(cloudJson: String?, loboSongs: List<KeroyokanSongRecord>): String {
        val cloudItems = mutableListOf<JsonElement>()
        var updatedAt = loboSongs.firstOrNull()?.updatedAtIso.orEmpty().ifBlank { "2026-12-17T00:00:00.000Z" }
        if (!cloudJson.isNullOrBlank()) {
            runCatching {
                val root = json.parseToJsonElement(cloudJson).jsonObject
                root["updatedAt"]?.let { if (it is JsonPrimitive) updatedAt = it.content }
                root["songs"]?.jsonArray?.forEach { elem ->
                    cloudItems.add(elem)
                }
            }
        }
        val loboItems = loboSongs.map { buildIndexEntry(it) }
        val merged = buildJsonObject {
            put("schema", "bandsync-index-v1")
            put("updatedAt", updatedAt)
            put("songs", JsonArray(loboItems + cloudItems))
        }
        return json.encodeToString(JsonObject.serializer(), merged)
    }

    private fun buildIndexEntry(song: KeroyokanSongRecord): JsonObject {
        val displayTitle = if (song.artist.isNotBlank()) "${song.title} — ${song.artist} [Lobo]" else "${song.title} [Lobo]"
        return buildJsonObject {
            put("id", "lobo-${song.songId}")
            put("slug", song.slug)
            put("title", displayTitle)
            put("mode", "multitrack")
            put("bpm", round1(song.bpm))
            put("meter", song.meter)
            put("durationSec", round4(song.durationSec))
            put("stemCount", availableStems(song).size)
            put("cueTrackCount", 0)
            put("hasChart", false)
            put("hasBeatGrid", song.beats.size >= 4)
            put("availableTempos", buildJsonArray { add(JsonPrimitive(100)) })
            put("updatedAt", song.updatedAtIso.ifBlank { "2026-12-17T00:00:00.000Z" })
        }
    }

    /**
     * Builds the exact `bandsync-song-v1` JSON manifest for `GET /api/songs/{slug}/manifest`.
     */
    fun buildSongManifestJson(song: KeroyokanSongRecord): String {
        val dur = max(0.5, song.durationSec)
        val chunkCount = max(1, ceil(dur / CHUNK_DURATION_SEC.toDouble()).toInt())
        val stems = availableStems(song)
        val beatsPerBar = song.beatsPerBar.coerceIn(2, 12)
        val beats = if (song.beats.size >= 4) song.beats else synthesizeUniformBeats(song.bpm, dur)
        val beatNums = beats.indices.map { (it % beatsPerBar) + 1 }
        val downbeats = if (song.downbeats.isNotEmpty()) song.downbeats else beats.filterIndexed { i, _ -> i % beatsPerBar == 0 }
        val introBeatDur = (60.0 / song.bpm.coerceIn(30.0, 300.0))
        val peaks = if (song.peaks.isNotEmpty()) song.peaks else List(240) { 0.35f }
        val ts = song.updatedAtIso.ifBlank { "2026-12-17T00:00:00.000Z" }
        val displayTitle = if (song.artist.isNotBlank()) "${song.title} — ${song.artist}" else song.title

        val obj = buildJsonObject {
            put("schema", "bandsync-song-v1")
            put("id", "lobo-${song.songId}")
            put("slug", song.slug)
            put("title", displayTitle)
            put("mode", "multitrack")
            put("bpm", round1(song.bpm))
            put("meter", song.meter)
            put("durationSec", round4(dur))
            put("hasBakedClick", stems.any { it.first == "click" })
            put("countInBars", 1)
            put("countInMode", "click")
            put("beatsPerBar", beatsPerBar)
            put("createdAt", ts)
            put("updatedAt", ts)
            put("beatGrid", buildJsonObject {
                put("bpm", round1(song.bpm))
                put("bpmMin", round1(song.bpm))
                put("bpmMax", round1(song.bpm))
                put("meter", song.meter)
                put("beatsPerBar", beatsPerBar)
                put("introBeatDurSec", round4(introBeatDur))
                put("leadPadSec", 0.0)
                put("countInMode", "click")
                put("beats", buildJsonArray { beats.forEach { add(JsonPrimitive(round4(it))) } })
                put("beatNums", buildJsonArray { beatNums.forEach { add(JsonPrimitive(it)) } })
                put("downbeats", buildJsonArray { downbeats.forEach { add(JsonPrimitive(round4(it))) } })
                put("countInBeats", buildJsonArray {})
            })
            put("peaks", buildJsonArray { peaks.forEach { add(JsonPrimitive(it)) } })
            put("sections", buildJsonArray {
                add(buildJsonObject {
                    put("id", "sec-start")
                    put("name", "Song Start (Bar 1)")
                    put("timeSec", 0.0)
                    put("color", "#34d399")
                })
            })
            put("stems", buildJsonArray {
                stems.forEach { (id, name, category) ->
                    add(buildJsonObject {
                        put("id", id)
                        put("name", name)
                        put("category", category)
                        put("channels", 2)
                        put("durationSec", round4(dur))
                        put("originalFile", "$id.wav")
                    })
                }
            })
            put("cueTracks", buildJsonArray {})
            put("chart", buildJsonObject {
                put("source", "Lobo Band")
                put("offsetMs", 0)
                put("lines", buildJsonArray {})
            })
            put("tempos", buildJsonObject {
                put("100", buildJsonObject {
                    put("pct", 100)
                    put("ratio", 1.0)
                    put("sampleRate", song.sampleRate)
                    put("format", "wav")
                    put("chunkDurationSec", CHUNK_DURATION_SEC)
                    put("guardSec", 0.0)
                    put("durationSec", round4(dur))
                    put("chunkCount", chunkCount)
                    put("stems", buildJsonObject {
                        val stemsDir = File(song.stemsDirPath)
                        stems.forEach { (id, _, _) ->
                            val fileBytes = stemFileFor(stemsDir, id).takeIf { it.isFile }?.length()
                                ?: (dur * song.sampleRate * 4).toLong()
                            put(id, buildJsonObject {
                                put("chunkCount", chunkCount)
                                put("totalBytes", fileBytes)
                            })
                        }
                    })
                })
            })
        }
        return json.encodeToString(JsonObject.serializer(), obj)
    }

    private fun availableStems(song: KeroyokanSongRecord): List<Triple<String, String, String>> {
        val dir = File(song.stemsDirPath)
        if (!dir.isDirectory) return STEM_DEFS
        val present = STEM_DEFS.filter { (id, _, _) -> stemFileFor(dir, id).isFile }
        return present.ifEmpty { STEM_DEFS }
    }

    private fun synthesizeUniformBeats(bpm: Double, durationSec: Double): List<Double> {
        val step = 60.0 / bpm.coerceIn(30.0, 300.0)
        val out = ArrayList<Double>()
        var t = 0.0
        while (t < durationSec) {
            out.add(t)
            t += step
        }
        return out
    }

    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
    private fun round4(v: Double): Double = (v * 10_000.0).roundToInt() / 10_000.0
}
