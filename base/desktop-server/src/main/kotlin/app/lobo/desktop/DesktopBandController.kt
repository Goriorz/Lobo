package app.lobo.desktop

import app.lobo.band.BandJson
import app.lobo.band.BandMetronomeEngine
import app.lobo.band.BandStemSeparator
import app.lobo.band.KeroyokanManifestBuilder
import app.lobo.band.KeroyokanSongRecord
import app.lobo.band.RandomAccessWavReader
import app.lobo.band.TimeSignature
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Manages Lobo Band songs on Desktop: imports local 16-bit PCM WAV tracks, separates 4 phase-coherent
 * stems (`drums`, `vocals`, `bass`, `other`) via [BandStemSeparator], renders a beat-locked click
 * stem via [BandMetronomeEngine], and exposes 100% spec-compatible `bandsync-index-v1`,
 * `bandsync-song-v1`, and 15-second WAV chunks for `https://band.keroyokan.com` (BS-01 BANDSYNC).
 */
class DesktopBandController(
    dataDir: File,
) {
    private val bandRoot = File(dataDir, "band-songs").apply { mkdirs() }
    private val indexFile = File(bandRoot, "keroyokan-index.json")
    private val lock = Any()
    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    fun listSongs(): List<KeroyokanSongRecord> = synchronized(lock) {
        if (!indexFile.isFile) return emptyList()
        runCatching {
            BandJson.decodeFromString(ListSerializer(KeroyokanSongRecord.serializer()), indexFile.readText())
                .filter { File(it.stemsDirPath).isDirectory }
        }.getOrDefault(emptyList())
    }

    fun findBySlug(slug: String): KeroyokanSongRecord? =
        listSongs().firstOrNull { it.slug == slug }

    fun deleteBySlug(slug: String): Boolean = synchronized(lock) {
        val current = listSongs()
        val target = current.firstOrNull { it.slug == slug } ?: return false
        runCatching { File(target.stemsDirPath).deleteRecursively() }
        saveSongsLocked(current.filterNot { it.slug == slug })
        true
    }

    /**
     * Separates [wavFile] into 4 stems + renders click track + computes 240 waveform peaks and
     * registers the song so it appears immediately inside BS-01 BANDSYNC's `TRACKS` bank.
     */
    fun importWavSong(
        wavFile: File,
        title: String,
        artist: String = "",
        bpm: Double = 120.0,
        meter: String = "4/4",
        onProgress: (Float) -> Unit = {},
    ): KeroyokanSongRecord {
        require(wavFile.isFile) { "WAV file not found: ${wavFile.absolutePath}" }
        val songId = UUID.randomUUID().toString().replace("-", "").take(12)
        val slug = KeroyokanManifestBuilder.slugFor(songId)
        val stemsDir = File(bandRoot, slug).apply { mkdirs() }

        val info = RandomAccessWavReader(wavFile).use { it.info }
        val sr = info.sampleRate
        val totalFrames = info.totalFrames
        val durationSec = totalFrames.toDouble() / sr.toDouble()

        val clampedBpm = bpm.coerceIn(30.0, 300.0)
        val parts = meter.split("/")
        val ts = TimeSignature.fromParts(
            parts.getOrNull(0)?.toIntOrNull() ?: 4,
            parts.getOrNull(1)?.toIntOrNull() ?: 4,
        )

        // 1. Separate into 4 stems (drums, vocals, bass, other).
        BandStemSeparator.separateWavToStems(
            inputWav = wavFile,
            outputDir = stemsDir,
            onProgress = { p -> onProgress(p * 0.80f) },
        )

        // 2. Render beat-locked click stem.
        val metro = BandMetronomeEngine(sampleRate = sr).apply {
            this.bpm = clampedBpm
            this.timeSignature = ts
            this.countInBars = 0
        }
        KeroyokanManifestBuilder.renderClickStemWav(
            metronome = metro,
            durationFrames = totalFrames,
            outFile = File(stemsDir, "click.wav"),
            sampleRate = sr,
        )
        onProgress(0.90f)

        // 3. Compute 240 waveform peaks for BS-01 BANDSYNC timeline.
        val peaks = KeroyokanManifestBuilder.computeWaveformPeaks(wavFile, bins = 240)
        onProgress(1.0f)

        val record = KeroyokanSongRecord(
            songId = songId,
            slug = slug,
            title = title.trim().ifBlank { wavFile.nameWithoutExtension },
            artist = artist.trim(),
            bpm = clampedBpm,
            meter = ts.label,
            beatsPerBar = ts.numerator,
            durationSec = durationSec,
            sampleRate = sr,
            peaks = peaks,
            updatedAtIso = Instant.now().toString(),
            stemsDirPath = stemsDir.absolutePath,
        )

        synchronized(lock) {
            val updated = listOf(record) + listSongs().filterNot { it.slug == record.slug }
            saveSongsLocked(updated)
        }
        return record
    }

    /** Fetches live cloud `band.keroyokan.com/api/songs` and prepends Lobo's local songs. */
    fun mergedKeroyokanIndexJson(fetchCloud: Boolean = true): String {
        val cloudJson = if (fetchCloud) {
            runCatching {
                val req = Request.Builder()
                    .url("https://band.keroyokan.com/api/songs")
                    .header("Accept", "application/json")
                    .header("User-Agent", "LoboDesktop/1.0")
                    .build()
                http.newCall(req).execute().use { resp -> if (resp.isSuccessful) resp.body?.string() else null }
            }.getOrNull()
        } else null
        return KeroyokanManifestBuilder.mergeSongsIndexJson(cloudJson, listSongs())
    }

    fun songManifestJson(slug: String): String? {
        val song = findBySlug(slug) ?: return null
        return KeroyokanManifestBuilder.buildSongManifestJson(song)
    }

    fun sliceStemChunk(slug: String, stemId: String, chunkIndex: Int): ByteArray? {
        val song = findBySlug(slug) ?: return null
        val stemsDir = File(song.stemsDirPath)
        val stemFile = KeroyokanManifestBuilder.stemFileFor(stemsDir, stemId)
        if (!stemFile.isFile) return null
        return KeroyokanManifestBuilder.sliceWavChunkBytes(stemFile, chunkIndex)
    }

    private fun saveSongsLocked(songs: List<KeroyokanSongRecord>) {
        bandRoot.mkdirs()
        indexFile.writeText(BandJson.encodeToString(ListSerializer(KeroyokanSongRecord.serializer()), songs))
    }
}
