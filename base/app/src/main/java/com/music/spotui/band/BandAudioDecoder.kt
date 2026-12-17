package com.music.spotui.band

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import app.lobo.band.BAND_SAMPLE_RATE
import app.lobo.band.RandomAccessWavReader
import app.lobo.band.StreamingWavWriter
import app.myspoti.automix.Features
import app.myspoti.automix.TrackAnalysis
import com.music.spotui.automix.AutoMix
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.offline.ExtStreamCache
import com.music.spotui.data.offline.OfflineSongKey
import com.music.spotui.data.offline.OfflineStore
import com.music.spotui.di.Graph
import com.music.spotui.extensions.ExtensionAudio
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Decodes any Lobo audio source (encrypted/public Downloads, Local Files, Document Picker files,
 * or audio-extension streams) straight to a stereo 44.1 kHz 16-bit PCM WAV file on disk, and
 * optionally runs Lobo's bundled Beat This! AI ONNX analyzer to extract BPM, beat grid, downbeats,
 * and key.
 */
@OptIn(UnstableApi::class)
object BandAudioDecoder {

    data class DecodedResult(
        val wavFile: File,
        val durationMs: Long,
        val totalFrames: Long,
    )

    data class BeatGridResult(
        val bpm: Double,
        val key: Int,
        val beatsSec: DoubleArray,
        val barStartsSec: DoubleArray,
    )

    /**
     * Resolves a [SongsModel] from anywhere in Lobo into a decodable audio [Uri]:
     * 1. Offline downloaded track (decrypted seamlessly via [ExtStreamCache])
     * 2. Local device file (`content://` / `file://`)
     * 3. Audio-source extension stream (`myspoti-ext://`)
     * Returns null when the track is only playable via Spotify's encrypted Web Player DRM.
     */
    fun resolvePlayableAudioUri(song: SongsModel): Uri? {
        val key = OfflineSongKey.of(song)
        OfflineStore.tracks[key]?.let { off ->
            val f = OfflineStore.audioFile(off)
            if (f.isFile) return Uri.fromFile(f)
        }
        val raw = song.uri.trim()
        if (raw.startsWith("content://") || raw.startsWith("file://")) {
            return Uri.parse(raw)
        }
        val extUri = ExtensionAudio.uri(song)
        val resolved = runCatching { ExtensionAudio.resolve(extUri, ahead = false) }.getOrNull()
        if (resolved != null) return extUri
        return null
    }

    fun queryDisplayName(context: Context, uri: Uri): String {
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val name = c.getString(0)
                        if (!name.isNullOrBlank()) return name.substringBeforeLast('.')
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.ifBlank { "Audio" } ?: "Audio"
    }

    /**
     * Decodes [uri] to a stereo 44.1 kHz 16-bit PCM WAV file at [destWav].
     * Uses streaming MediaExtractor + MediaCodec with linear resampling so peak RAM stays small.
     */
    fun decodeToStereoWav(
        context: Context,
        uri: Uri,
        destWav: File,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): DecodedResult {
        val extractor = MediaExtractor()
        var customSource: DataSourceMediaBridge? = null
        try {
            if (uri.scheme == "content") {
                extractor.setDataSource(context, uri, null)
            } else {
                // Uses Lobo's own data source chain (handles OfflineCrypto, file://, and ExtensionAudio).
                customSource = DataSourceMediaBridge(context, uri, isCancelled)
                extractor.setDataSource(customSource)
            }

            val trackIndex = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("No audio track found in source")

            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: throw IOException("Unknown audio MIME type")
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else -1L
            var inRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var inChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var pcmEncoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }

            val resampler = StreamingStereoResampler(destWav, BAND_SAMPLE_RATE)
            var totalWritten = 0L

            try {
                if (mime == "audio/raw") {
                    val buf = ByteBuffer.allocateDirect(65_536).order(ByteOrder.LITTLE_ENDIAN)
                    while (true) {
                        if (isCancelled()) throw InterruptedException("Decode cancelled")
                        buf.clear()
                        val n = extractor.readSampleData(buf, 0)
                        if (n <= 0) break
                        buf.limit(n)
                        resampler.pushBuffer(buf, inRate, inChannels, pcmEncoding)
                        val pts = extractor.sampleTime
                        if (durationUs > 0L && pts >= 0L) {
                            onProgress((pts.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f))
                        }
                        if (!extractor.advance()) break
                    }
                } else {
                    val codec = MediaCodec.createDecoderByType(mime)
                    try {
                        codec.configure(format, null, null, 0)
                        codec.start()
                        val info = MediaCodec.BufferInfo()
                        var inputDone = false
                        var outputDone = false
                        while (!outputDone) {
                            if (isCancelled()) throw InterruptedException("Decode cancelled")
                            if (!inputDone) {
                                val inIdx = codec.dequeueInputBuffer(10_000)
                                if (inIdx >= 0) {
                                    val inBuf = codec.getInputBuffer(inIdx)!!
                                    val sampleSize = extractor.readSampleData(inBuf, 0)
                                    if (sampleSize < 0) {
                                        codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                        inputDone = true
                                    } else {
                                        codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                        extractor.advance()
                                    }
                                }
                            }
                            when (val outIdx = codec.dequeueOutputBuffer(info, 10_000)) {
                                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                    val nf = codec.outputFormat
                                    if (nf.containsKey(MediaFormat.KEY_SAMPLE_RATE)) inRate = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                    if (nf.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) inChannels = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                                    if (nf.containsKey(MediaFormat.KEY_PCM_ENCODING)) pcmEncoding = nf.getInteger(MediaFormat.KEY_PCM_ENCODING)
                                }
                                MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                                else -> if (outIdx >= 0) {
                                    val outBuf = codec.getOutputBuffer(outIdx)
                                    if (outBuf != null && info.size > 0) {
                                        outBuf.position(info.offset)
                                        outBuf.limit(info.offset + info.size)
                                        outBuf.order(ByteOrder.LITTLE_ENDIAN)
                                        resampler.pushBuffer(outBuf, inRate, inChannels, pcmEncoding)
                                    }
                                    codec.releaseOutputBuffer(outIdx, false)
                                    if (durationUs > 0L && info.presentationTimeUs >= 0L) {
                                        onProgress((info.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f))
                                    }
                                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                        outputDone = true
                                    }
                                }
                            }
                        }
                    } finally {
                        runCatching { codec.stop() }
                        runCatching { codec.release() }
                    }
                }
                totalWritten = resampler.finish()
            } finally {
                runCatching { resampler.close() }
            }

            if (totalWritten < BAND_SAMPLE_RATE) {
                throw IOException("Decoded audio is too short (< 1 second)")
            }
            val actualDurationMs = (totalWritten * 1000L) / BAND_SAMPLE_RATE
            onProgress(1f)
            return DecodedResult(destWav, actualDurationMs, totalWritten)
        } finally {
            runCatching { extractor.release() }
            runCatching { customSource?.close() }
        }
    }

    /**
     * Runs Lobo's bundled Beat This! AI ONNX analyzer on [wavFile] (44.1 kHz stereo -> 22.05 kHz
     * mid/side) to extract exact BPM, beat timestamps, bar downbeats, and musical key.
     */
    fun analyzeBeatGrid(
        wavFile: File,
        isCancelled: () -> Boolean = { false },
    ): BeatGridResult? {
        return runCatching {
            RandomAccessWavReader(wavFile).use { reader ->
                val sr = reader.info.sampleRate
                val totalFrames = reader.info.totalFrames
                if (totalFrames < sr * 5L) return null
                // Cap analysis to first 10 minutes so RAM stays modest (~26 MB max for 22.05 kHz mid+side).
                val maxInFrames = min(totalFrames, sr.toLong() * 600L)
                val targetRate = Features.RATE // 22050 Hz
                val ratio = sr.toDouble() / targetRate.toDouble()
                val outLen = (maxInFrames / ratio).toInt().coerceAtLeast(1)
                val mid = FloatArray(outLen)
                val side = FloatArray(outLen)

                val chunk = 8192
                val lBuf = FloatArray(chunk)
                val rBuf = FloatArray(chunk)
                var inPos = 0L
                var outIdx = 0
                var accM = 0.0
                var accS = 0.0
                var accCnt = 0
                var phase = 0.0

                while (inPos < maxInFrames && outIdx < outLen) {
                    if (isCancelled()) throw InterruptedException("Beat analysis cancelled")
                    val n = min(chunk.toLong(), maxInFrames - inPos).toInt()
                    val got = reader.readStereoFloats(inPos, n, lBuf, rBuf, 0)
                    if (got <= 0) break
                    for (i in 0 until got) {
                        val m = 0.5 * (lBuf[i] + rBuf[i])
                        val s = 0.5 * (lBuf[i] - rBuf[i])
                        accM += m
                        accS += s
                        accCnt++
                        phase += 1.0
                        if (phase >= ratio && outIdx < outLen) {
                            mid[outIdx] = (accM / accCnt).toFloat()
                            side[outIdx] = (accS / accCnt).toFloat()
                            outIdx++
                            accM = 0.0
                            accS = 0.0
                            accCnt = 0
                            phase -= ratio
                        }
                    }
                    inPos += got
                }

                if (outIdx < targetRate * 5) return null
                val analysis: TrackAnalysis = AutoMix.analyzePcmForBand(mid, side, outIdx, isCancelled)
                val bpm = analysis.bpm.takeIf { it.isFinite() && it in 30.0..300.0 } ?: 120.0
                BeatGridResult(
                    bpm = bpm,
                    key = analysis.key,
                    beatsSec = analysis.beats,
                    barStartsSec = analysis.barStarts,
                )
            }
        }.getOrNull()
    }

    fun formatMusicalKey(key: Int): String {
        if (key !in 0..23) return ""
        val names = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
        return if (key < 12) "${names[key]} maj" else "${names[key - 12]} min"
    }

    /** Streams arbitrary input PCM buffers into a 44.1 kHz stereo 16-bit WAV file. */
    private class StreamingStereoResampler(
        destWav: File,
        private val outRate: Int,
    ) : AutoCloseable {
        private val writer = StreamingWavWriter(destWav, sampleRate = outRate, channels = 2)
        private var outL = FloatArray(8192)
        private var outR = FloatArray(8192)
        private var outCount = 0
        private var totalFrames = 0L

        private var prevL = 0f
        private var prevR = 0f
        private var hasPrev = false
        private var fracPos = 0.0

        private var shortScratch = ShortArray(0)
        private var floatScratch = FloatArray(0)

        fun pushBuffer(buf: ByteBuffer, inRate: Int, channels: Int, pcmEncoding: Int) {
            val isFloat = pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT
            val bytesPerSample = if (isFloat) 4 else 2
            val values = buf.remaining() / bytesPerSample
            val frames = values / channels.coerceAtLeast(1)
            if (frames <= 0) return

            if (isFloat) {
                if (floatScratch.size < values) floatScratch = FloatArray(values)
                buf.asFloatBuffer().get(floatScratch, 0, values)
            } else {
                if (shortScratch.size < values) shortScratch = ShortArray(values)
                buf.asShortBuffer().get(shortScratch, 0, values)
            }

            val step = inRate.toDouble() / outRate.toDouble()
            for (i in 0 until frames) {
                val base = i * channels
                val rawL = if (isFloat) floatScratch[base] else shortScratch[base] / 32768f
                val rawR = if (channels <= 1) rawL else {
                    if (isFloat) floatScratch[base + 1] else shortScratch[base + 1] / 32768f
                }
                val curL = if (rawL.isFinite()) rawL.coerceIn(-1f, 1f) else 0f
                val curR = if (rawR.isFinite()) rawR.coerceIn(-1f, 1f) else 0f

                if (inRate == outRate) {
                    emit(curL, curR)
                } else {
                    if (!hasPrev) {
                        prevL = curL
                        prevR = curR
                        hasPrev = true
                        emit(curL, curR)
                        fracPos = step
                    } else {
                        while (fracPos <= 1.0) {
                            val t = fracPos.toFloat()
                            emit(prevL + (curL - prevL) * t, prevR + (curR - prevR) * t)
                            fracPos += step
                        }
                        fracPos -= 1.0
                        prevL = curL
                        prevR = curR
                    }
                }
            }
        }

        private fun emit(l: Float, r: Float) {
            outL[outCount] = l
            outR[outCount] = r
            outCount++
            totalFrames++
            if (outCount >= outL.size) flush()
        }

        private fun flush() {
            if (outCount > 0) {
                writer.writeStereoFloats(outL, outR, 0, outCount)
                outCount = 0
            }
        }

        fun finish(): Long {
            flush()
            return totalFrames
        }

        override fun close() {
            flush()
            writer.close()
        }
    }

    /** Lightweight MediaDataSource bridge backed by Lobo's ExtStreamCache / OfflineCrypto DataSource. */
    private class DataSourceMediaBridge(
        context: Context,
        private val uri: Uri,
        private val cancelled: () -> Boolean,
    ) : MediaDataSource() {
        private val dataSource = ExtStreamCache.Factory(context).createDataSource()
        private var currentPos = -1L
        private var totalSize = -1L
        private var sizeKnown = false

        @Synchronized
        override fun getSize(): Long {
            if (!sizeKnown) {
                runCatching { dataSource.close() }
                val len = dataSource.open(DataSpec.Builder().setUri(uri).build())
                totalSize = if (len >= 0) len else -1L
                currentPos = 0L
                sizeKnown = true
            }
            return totalSize
        }

        @Synchronized
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (cancelled()) throw IOException("Decode cancelled")
            if (size <= 0) return 0
            if (position < 0L) return -1
            if (sizeKnown && totalSize >= 0L && position >= totalSize) return -1

            if (currentPos != position) {
                runCatching { dataSource.close() }
                val rem = dataSource.open(DataSpec.Builder().setUri(uri).setPosition(position).build())
                if (!sizeKnown && rem >= 0L) {
                    totalSize = position + rem
                    sizeKnown = true
                }
                currentPos = position
            }
            var total = 0
            while (total < size) {
                if (cancelled()) throw IOException("Decode cancelled")
                val r = dataSource.read(buffer, offset + total, size - total)
                if (r == C.RESULT_END_OF_INPUT || r < 0) break
                total += r
                currentPos += r
            }
            return if (total == 0) -1 else total
        }

        @Synchronized
        override fun close() {
            runCatching { dataSource.close() }
            currentPos = -1L
        }
    }
}
