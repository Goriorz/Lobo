package app.lobo.band

import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Metadata parsed from a standard PCM WAV file header. */
data class WavInfo(
    val sampleRate: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val dataOffset: Long,
    val dataSizeBytes: Long,
) {
    val bytesPerFrame: Int get() = channels * (bitsPerSample / 8)
    val totalFrames: Long get() = if (bytesPerFrame > 0) dataSizeBytes / bytesPerFrame else 0L
    val durationMs: Long get() = if (sampleRate > 0) (totalFrames * 1000L) / sampleRate else 0L
}

/**
 * Streaming 16-bit PCM WAV writer. Writes placeholder header on open and finalizes RIFF/data
 * sizes cleanly on [close], keeping memory usage flat for arbitrarily long songs.
 */
class StreamingWavWriter(
    private val file: File,
    val sampleRate: Int = BAND_SAMPLE_RATE,
    val channels: Int = 2,
) : Closeable {
    private val out: BufferedOutputStream
    private var dataBytesWritten: Long = 0L
    private var closed = false
    private var byteBuf = ByteArray(16_384)

    init {
        file.parentFile?.mkdirs()
        out = BufferedOutputStream(FileOutputStream(file), 65_536)
        writeHeaderPlaceholder()
    }

    private fun writeHeaderPlaceholder() {
        out.write(buildHeader(sampleRate, channels, 0L))
    }

    /** Writes interleaved signed 16-bit PCM samples. */
    fun writeShorts(samples: ShortArray, count: Int = samples.size) {
        if (count <= 0) return
        val needed = count * 2
        if (byteBuf.size < needed) byteBuf = ByteArray(needed)
        var bi = 0
        for (i in 0 until count) {
            val s = samples[i].toInt()
            byteBuf[bi++] = (s and 0xFF).toByte()
            byteBuf[bi++] = ((s ushr 8) and 0xFF).toByte()
        }
        out.write(byteBuf, 0, needed)
        dataBytesWritten += needed
    }

    /** Writes stereo planar float buffers `[0, frames)` clamped to [-1, 1] as interleaved 16-bit PCM. */
    fun writeStereoFloats(left: FloatArray, right: FloatArray, offset: Int = 0, frames: Int = min(left.size, right.size) - offset) {
        if (frames <= 0) return
        val needed = frames * 4
        if (byteBuf.size < needed) byteBuf = ByteArray(needed)
        var bi = 0
        for (i in 0 until frames) {
            val li = (left[offset + i].coerceIn(-1f, 1f) * 32767f).roundToInt()
            val ri = (right[offset + i].coerceIn(-1f, 1f) * 32767f).roundToInt()
            byteBuf[bi++] = (li and 0xFF).toByte()
            byteBuf[bi++] = ((li ushr 8) and 0xFF).toByte()
            byteBuf[bi++] = (ri and 0xFF).toByte()
            byteBuf[bi++] = ((ri ushr 8) and 0xFF).toByte()
        }
        out.write(byteBuf, 0, needed)
        dataBytesWritten += needed
    }

    override fun close() {
        if (closed) return
        closed = true
        out.flush()
        out.close()
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0L)
            raf.write(buildHeader(sampleRate, channels, dataBytesWritten))
        }
    }

    companion object {
        const val HEADER_BYTES = 44

        fun buildHeader(sampleRate: Int, channels: Int, dataBytes: Long): ByteArray {
            val bitsPerSample = 16
            val byteRate = sampleRate * channels * (bitsPerSample / 8)
            val blockAlign = channels * (bitsPerSample / 8)
            val riffSize = min(0xFFFFFFFFL, 36L + dataBytes)
            val clampedData = min(0xFFFFFFFFL, dataBytes)
            val h = ByteArray(HEADER_BYTES)
            // RIFF
            h[0] = 'R'.code.toByte(); h[1] = 'I'.code.toByte(); h[2] = 'F'.code.toByte(); h[3] = 'F'.code.toByte()
            putLeInt(h, 4, riffSize.toInt())
            // WAVE
            h[8] = 'W'.code.toByte(); h[9] = 'A'.code.toByte(); h[10] = 'V'.code.toByte(); h[11] = 'E'.code.toByte()
            // fmt 
            h[12] = 'f'.code.toByte(); h[13] = 'm'.code.toByte(); h[14] = 't'.code.toByte(); h[15] = ' '.code.toByte()
            putLeInt(h, 16, 16) // PCM chunk size
            putLeShort(h, 20, 1) // PCM format
            putLeShort(h, 22, channels)
            putLeInt(h, 24, sampleRate)
            putLeInt(h, 28, byteRate)
            putLeShort(h, 32, blockAlign)
            putLeShort(h, 34, bitsPerSample)
            // data
            h[36] = 'd'.code.toByte(); h[37] = 'a'.code.toByte(); h[38] = 't'.code.toByte(); h[39] = 'a'.code.toByte()
            putLeInt(h, 40, clampedData.toInt())
            return h
        }

        private fun putLeInt(b: ByteArray, off: Int, v: Int) {
            b[off] = (v and 0xFF).toByte()
            b[off + 1] = ((v ushr 8) and 0xFF).toByte()
            b[off + 2] = ((v ushr 16) and 0xFF).toByte()
            b[off + 3] = ((v ushr 24) and 0xFF).toByte()
        }

        private fun putLeShort(b: ByteArray, off: Int, v: Int) {
            b[off] = (v and 0xFF).toByte()
            b[off + 1] = ((v ushr 8) and 0xFF).toByte()
        }
    }
}

/**
 * Random-access 16-bit PCM WAV reader for low-memory real-time stem mixing and chunked DSP/ONNX
 * stem separation.
 */
class RandomAccessWavReader(file: File) : Closeable {
    private val raf = RandomAccessFile(file, "r")
    val info: WavInfo = parseHeader(raf)
    private var byteBuf = ByteArray(16_384)

    fun readStereoFloats(frameStart: Long, frameCount: Int, leftOut: FloatArray, rightOut: FloatArray, outOffset: Int = 0): Int {
        if (frameStart >= info.totalFrames || frameCount <= 0) return 0
        val avail = min(frameCount.toLong(), info.totalFrames - frameStart).toInt()
        val bpf = info.bytesPerFrame
        val byteCount = avail * bpf
        if (byteBuf.size < byteCount) byteBuf = ByteArray(byteCount)
        raf.seek(info.dataOffset + frameStart * bpf)
        var read = 0
        while (read < byteCount) {
            val n = raf.read(byteBuf, read, byteCount - read)
            if (n <= 0) break
            read += n
        }
        val actualFrames = read / bpf
        val inv = 1f / 32768f
        if (info.channels == 1) {
            for (i in 0 until actualFrames) {
                val bi = i * 2
                val s = ((byteBuf[bi].toInt() and 0xFF) or (byteBuf[bi + 1].toInt() shl 8)).toShort().toFloat() * inv
                leftOut[outOffset + i] = s
                rightOut[outOffset + i] = s
            }
        } else {
            for (i in 0 until actualFrames) {
                val bi = i * bpf
                val l = ((byteBuf[bi].toInt() and 0xFF) or (byteBuf[bi + 1].toInt() shl 8)).toShort().toFloat() * inv
                val r = ((byteBuf[bi + 2].toInt() and 0xFF) or (byteBuf[bi + 3].toInt() shl 8)).toShort().toFloat() * inv
                leftOut[outOffset + i] = l
                rightOut[outOffset + i] = r
            }
        }
        return actualFrames
    }

    /** Reads interleaved stereo 16-bit samples directly (fast path for real-time audio mixer). */
    fun readStereoShorts(frameStart: Long, frameCount: Int, out: ShortArray): Int {
        if (frameStart >= info.totalFrames || frameCount <= 0) return 0
        val avail = min(frameCount.toLong(), info.totalFrames - frameStart).toInt()
        val bpf = info.bytesPerFrame
        val byteCount = avail * bpf
        if (byteBuf.size < byteCount) byteBuf = ByteArray(byteCount)
        raf.seek(info.dataOffset + frameStart * bpf)
        var read = 0
        while (read < byteCount) {
            val n = raf.read(byteBuf, read, byteCount - read)
            if (n <= 0) break
            read += n
        }
        val actualFrames = read / bpf
        if (info.channels == 1) {
            for (i in 0 until actualFrames) {
                val bi = i * 2
                val s = ((byteBuf[bi].toInt() and 0xFF) or (byteBuf[bi + 1].toInt() shl 8)).toShort()
                out[i * 2] = s
                out[i * 2 + 1] = s
            }
        } else {
            for (i in 0 until actualFrames) {
                val bi = i * bpf
                out[i * 2] = ((byteBuf[bi].toInt() and 0xFF) or (byteBuf[bi + 1].toInt() shl 8)).toShort()
                out[i * 2 + 1] = ((byteBuf[bi + 2].toInt() and 0xFF) or (byteBuf[bi + 3].toInt() shl 8)).toShort()
            }
        }
        return actualFrames
    }

    override fun close() {
        raf.close()
    }

    companion object {
        fun parseHeader(file: File): WavInfo = RandomAccessFile(file, "r").use { parseHeader(it) }

        private fun parseHeader(raf: RandomAccessFile): WavInfo {
            val fileLen = raf.length()
            if (fileLen < 44L) throw IOException("WAV file too small: $fileLen bytes")
            raf.seek(0L)
            val riff = ByteArray(12)
            raf.readFully(riff)
            if (String(riff, 0, 4) != "RIFF" || String(riff, 8, 4) != "WAVE") {
                throw IOException("Not a valid RIFF/WAVE file")
            }
            var sampleRate = BAND_SAMPLE_RATE
            var channels = 2
            var bitsPerSample = 16
            var dataOffset = -1L
            var dataSize = 0L
            val chunkHead = ByteArray(8)
            var pos = 12L
            while (pos + 8L <= fileLen) {
                raf.seek(pos)
                raf.readFully(chunkHead)
                val id = String(chunkHead, 0, 4)
                val size = readLeUInt(chunkHead, 4)
                pos += 8L
                if (id == "fmt " && size >= 16L) {
                    val fmt = ByteArray(16)
                    raf.readFully(fmt)
                    val audioFormat = readLeUShort(fmt, 0)
                    if (audioFormat != 1) throw IOException("Unsupported WAV format code: $audioFormat (PCM 16-bit required)")
                    channels = readLeUShort(fmt, 2)
                    sampleRate = readLeUInt(fmt, 4).toInt()
                    bitsPerSample = readLeUShort(fmt, 14)
                    if (bitsPerSample != 16) throw IOException("Unsupported WAV bit depth: $bitsPerSample")
                } else if (id == "data") {
                    dataOffset = pos
                    dataSize = min(size, max(0L, fileLen - pos))
                    break
                }
                pos += size + (size and 1L)
            }
            if (dataOffset < 0L) throw IOException("WAV file missing data chunk")
            return WavInfo(sampleRate, channels, bitsPerSample, dataOffset, dataSize)
        }

        private fun readLeUShort(b: ByteArray, off: Int): Int =
            (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

        private fun readLeUInt(b: ByteArray, off: Int): Long =
            (b[off].toLong() and 0xFFL) or
                ((b[off + 1].toLong() and 0xFFL) shl 8) or
                ((b[off + 2].toLong() and 0xFFL) shl 16) or
                ((b[off + 3].toLong() and 0xFFL) shl 24)
    }
}

/**
 * Exports a custom stem mix (with optional sample-accurate metronome click baked in) to a standard
 * stereo 16-bit WAV file.
 */
object BandMixExporter {
    fun exportMix(
        stemFiles: Map<StemType, File>,
        mixState: BandMixState,
        outFile: File,
        metronome: BandMetronomeEngine? = null,
        includeClick: Boolean = false,
        onProgress: (Float) -> Unit = {},
    ): File {
        val readers = stemFiles.mapValues { RandomAccessWavReader(it.value) }
        try {
            val sampleRate = readers.values.firstOrNull()?.info?.sampleRate ?: BAND_SAMPLE_RATE
            val totalFrames = readers.values.maxOfOrNull { it.info.totalFrames } ?: 0L
            require(totalFrames > 0L) { "No audio frames to export" }

            val chunkFrames = 4096
            val scratch = ShortArray(chunkFrames * 2)
            val mixL = FloatArray(chunkFrames)
            val mixR = FloatArray(chunkFrames)
            val clickL = FloatArray(chunkFrames)
            val clickR = FloatArray(chunkFrames)
            val gDrums = mixState.effectiveGain(StemType.DRUMS)
            val gVocals = mixState.effectiveGain(StemType.VOCALS)
            val gBass = mixState.effectiveGain(StemType.BASS)
            val gOther = mixState.effectiveGain(StemType.OTHER)
            val gClick = if (includeClick) mixState.effectiveClickGain() else 0f

            StreamingWavWriter(outFile, sampleRate = sampleRate, channels = 2).use { writer ->
                var frame = 0L
                val invShort = 1f / 32768f
                while (frame < totalFrames) {
                    val n = min(chunkFrames.toLong(), totalFrames - frame).toInt()
                    mixL.fill(0f, 0, n)
                    mixR.fill(0f, 0, n)

                    for ((stem, reader) in readers) {
                        val g = when (stem) {
                            StemType.DRUMS -> gDrums
                            StemType.VOCALS -> gVocals
                            StemType.BASS -> gBass
                            StemType.OTHER -> gOther
                        }
                        if (g <= 0.0001f) continue
                        val got = reader.readStereoShorts(frame, n, scratch)
                        for (i in 0 until got) {
                            mixL[i] += scratch[i * 2] * invShort * g
                            mixR[i] += scratch[i * 2 + 1] * invShort * g
                        }
                    }

                    if (includeClick && metronome != null && gClick > 0.0001f) {
                        clickL.fill(0f, 0, n)
                        clickR.fill(0f, 0, n)
                        metronome.renderBlock(frame, n, clickL, clickR, includeCountIn = false)
                        applyIemRoutingInPlace(mixL, mixR, clickL, clickR, gClick, mixState.iemRouting, n)
                    }

                    // Soft clip to keep hot mixes clean without harsh digital clipping.
                    for (i in 0 until n) {
                        mixL[i] = softClip(mixL[i])
                        mixR[i] = softClip(mixR[i])
                    }
                    writer.writeStereoFloats(mixL, mixR, 0, n)
                    frame += n
                    onProgress((frame.toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f))
                }
            }
            return outFile
        } finally {
            readers.values.forEach { runCatching { it.close() } }
        }
    }

    /** Routes music & click according to stereo or split-mono IEM mode. */
    fun applyIemRoutingInPlace(
        musicL: FloatArray,
        musicR: FloatArray,
        clickL: FloatArray,
        clickR: FloatArray,
        clickGain: Float,
        routing: IemRouting,
        frames: Int,
    ) {
        when (routing) {
            IemRouting.STEREO -> {
                for (i in 0 until frames) {
                    musicL[i] += clickL[i] * clickGain
                    musicR[i] += clickR[i] * clickGain
                }
            }
            IemRouting.CLICK_LEFT_MUSIC_RIGHT -> {
                for (i in 0 until frames) {
                    val monoMusic = (musicL[i] + musicR[i]) * 0.5f
                    val monoClick = (clickL[i] + clickR[i]) * 0.5f * clickGain
                    musicL[i] = monoClick
                    musicR[i] = monoMusic
                }
            }
            IemRouting.CLICK_RIGHT_MUSIC_LEFT -> {
                for (i in 0 until frames) {
                    val monoMusic = (musicL[i] + musicR[i]) * 0.5f
                    val monoClick = (clickL[i] + clickR[i]) * 0.5f * clickGain
                    musicL[i] = monoMusic
                    musicR[i] = monoClick
                }
            }
        }
    }

    fun softClip(x: Float): Float = when {
        x > 1f -> 1f
        x < -1f -> -1f
        x > 0.85f || x < -0.85f -> kotlin.math.tanh(x.toDouble()).toFloat()
        else -> x
    }
}
