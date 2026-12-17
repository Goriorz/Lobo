package com.music.spotui.band

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import android.os.SystemClock
import app.lobo.band.BAND_SAMPLE_RATE
import app.lobo.band.BandBeatSnapshot
import app.lobo.band.BandMetronomeEngine
import app.lobo.band.BandMixExporter
import app.lobo.band.BandMixState
import app.lobo.band.BandStemSeparator
import app.lobo.band.RandomAccessWavReader
import app.lobo.band.StemType
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Low-latency single-[AudioTrack] 5-channel mixer for Lobo Band:
 * sums **Drums + Vocals + Bass + Other + Sample-Accurate Metronome Click** in one PCM render loop,
 * guaranteeing zero inter-stem or click drift (< 0.05 ms) and supporting split-mono IEM routing
 * (`Click Left / Music Right`) as well as scheduled wall-clock synchronized start for Band Sync.
 */
class BandAudioEngine(
    val metronome: BandMetronomeEngine = BandMetronomeEngine(BAND_SAMPLE_RATE),
    private val onBeatUpdate: (BandBeatSnapshot) -> Unit,
    private val onTrackEnded: () -> Unit,
) {
    @Volatile var mixState: BandMixState = BandMixState()

    @Volatile private var stemFiles: Map<StemType, File> = emptyMap()
    @Volatile private var totalSongFrames: Long = 0L

    private val running = AtomicBoolean(false)
    private val timelineFrame = AtomicLong(0L)
    private val pendingSeekFrame = AtomicLong(Long.MIN_VALUE)
    @Volatile private var renderThread: Thread? = null

    /** Optional synchronized timeline reference for guests in a Band Sync room (local uptimeMs at timeline frame 0). */
    @Volatile private var syncOriginLocalMs: Long = Long.MIN_VALUE

    val isPlaying: Boolean get() = running.get()
    val hasStems: Boolean get() = stemFiles.isNotEmpty() && totalSongFrames > 0L

    fun loadStems(files: BandStemSeparator.StemFiles?) {
        stop()
        if (files == null || !files.allExist()) {
            stemFiles = emptyMap()
            totalSongFrames = 0L
            timelineFrame.set(0L)
            return
        }
        val map = files.asMap()
        val frames = map.values.maxOfOrNull { runCatching { RandomAccessWavReader.parseHeader(it).totalFrames }.getOrDefault(0L) } ?: 0L
        stemFiles = map
        totalSongFrames = frames
        timelineFrame.set(0L)
    }

    fun loadCustomStemMap(map: Map<StemType, File>) {
        stop()
        val valid = map.filterValues { it.isFile }
        val frames = valid.values.maxOfOrNull { runCatching { RandomAccessWavReader.parseHeader(it).totalFrames }.getOrDefault(0L) } ?: 0L
        stemFiles = valid
        totalSongFrames = frames
        timelineFrame.set(0L)
    }

    fun currentPositionMs(): Long = (timelineFrame.get() * 1000L) / BAND_SAMPLE_RATE

    fun seekToMs(ms: Long) {
        val clamped = if (hasStems) ms.coerceIn(0L, (totalSongFrames * 1000L) / BAND_SAMPLE_RATE) else ms.coerceAtLeast(0L)
        val f = (clamped * BAND_SAMPLE_RATE) / 1000L
        timelineFrame.set(f)
        pendingSeekFrame.set(f)
        onBeatUpdate(metronome.beatSnapshotAt(f, running.get()))
    }

    /**
     * Starts playback either immediately or at a synchronized future [startAtLocalEpochMs]
     * (calculated from the Band Leader's `startAtServerMs` via `BandClockSync`).
     *
     * When [withCountIn] is true and [startPositionMs] == 0, playback starts at `-countInSamples()`
     * so all musicians hear the count-in bars together before Beat 1 of the song drops!
     */
    fun start(
        startPositionMs: Long = currentPositionMs(),
        withCountIn: Boolean = true,
        startAtLocalEpochMs: Long? = null,
    ) {
        stop()
        val baseFrame = if (startPositionMs <= 10L && withCountIn && metronome.countInBars > 0) {
            -metronome.countInSamples()
        } else {
            (startPositionMs.coerceAtLeast(0L) * BAND_SAMPLE_RATE) / 1000L
        }
        timelineFrame.set(baseFrame)
        pendingSeekFrame.set(Long.MIN_VALUE)
        syncOriginLocalMs = if (startAtLocalEpochMs != null) {
            val baseMs = (baseFrame * 1000L) / BAND_SAMPLE_RATE
            startAtLocalEpochMs - baseMs
        } else {
            Long.MIN_VALUE
        }
        running.set(true)

        val thread = Thread({ renderLoop(startAtLocalEpochMs) }, "lobo-band-audio").apply {
            isDaemon = true
            start()
        }
        renderThread = thread
    }

    fun stop() {
        running.set(false)
        syncOriginLocalMs = Long.MIN_VALUE
        val t = renderThread
        renderThread = null
        if (t != null && t !== Thread.currentThread()) {
            runCatching { t.join(500) }
        }
        onBeatUpdate(metronome.beatSnapshotAt(timelineFrame.get(), isPlaying = false))
    }

    private fun renderLoop(startAtLocalEpochMs: Long?) {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }

        val readers = HashMap<StemType, RandomAccessWavReader>()
        var track: AudioTrack? = null
        try {
            for ((stem, file) in stemFiles) {
                if (file.isFile) readers[stem] = RandomAccessWavReader(file)
            }

            val minBuf = AudioTrack.getMinBufferSize(
                BAND_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)
            // Keep latency tight (~23–46 ms) while staying glitch-free during stem file reads.
            val bufferBytes = maxOf(minBuf, 4096 * 2)
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(BAND_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build(),
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()

            // Wait accurately until scheduled synchronized Band Sync start time (if in the future).
            if (startAtLocalEpochMs != null) {
                while (running.get()) {
                    val waitMs = startAtLocalEpochMs - System.currentTimeMillis()
                    if (waitMs <= 0L) break
                    if (waitMs > 12L) {
                        Thread.sleep(min(waitMs - 6L, 50L))
                    } else {
                        // Tight spin for the last few milliseconds so band phones fire together.
                        Thread.yield()
                    }
                }
                if (!running.get()) return
                // If we joined late (startAtLocalEpochMs already passed), fast-forward frame to catch up!
                val lateMs = System.currentTimeMillis() - startAtLocalEpochMs
                if (lateMs > 25L) {
                    timelineFrame.addAndGet((lateMs * BAND_SAMPLE_RATE) / 1000L)
                }
            }

            track.play()

            val blockFrames = 1024 // ~23.2 ms per mix block
            val stemScratch = ShortArray(blockFrames * 2)
            val mixL = FloatArray(blockFrames)
            val mixR = FloatArray(blockFrames)
            val clickL = FloatArray(blockFrames)
            val clickR = FloatArray(blockFrames)
            val pcmOut = ShortArray(blockFrames * 2)
            val invShort = 1f / 32768f

            var lastUiEmitMs = 0L
            var lastDriftCheckMs = SystemClock.elapsedRealtime()

            while (running.get()) {
                val seek = pendingSeekFrame.getAndSet(Long.MIN_VALUE)
                if (seek != Long.MIN_VALUE) {
                    timelineFrame.set(seek)
                }

                // Gentle drift correction for Band Sync guests (> 45 ms drift snaps back cleanly).
                val origin = syncOriginLocalMs
                val nowMono = SystemClock.elapsedRealtime()
                if (origin != Long.MIN_VALUE && nowMono - lastDriftCheckMs >= 1_500L) {
                    lastDriftCheckMs = nowMono
                    val expectedMs = System.currentTimeMillis() - origin
                    val expectedFrame = (expectedMs * BAND_SAMPLE_RATE) / 1000L
                    val curFrame = timelineFrame.get()
                    val driftMs = abs(((expectedFrame - curFrame) * 1000L) / BAND_SAMPLE_RATE)
                    if (driftMs > 45L && (!hasStems || expectedFrame < totalSongFrames)) {
                        timelineFrame.set(expectedFrame)
                    }
                }

                val frame = timelineFrame.get()
                if (hasStems && frame >= totalSongFrames) {
                    running.set(false)
                    onTrackEnded()
                    break
                }

                val framesToRender = if (hasStems && frame >= 0L) {
                    min(blockFrames.toLong(), totalSongFrames - frame).toInt().coerceAtLeast(1)
                } else {
                    blockFrames
                }

                val mix = mixState
                val gDrums = mix.effectiveGain(StemType.DRUMS)
                val gVocals = mix.effectiveGain(StemType.VOCALS)
                val gBass = mix.effectiveGain(StemType.BASS)
                val gOther = mix.effectiveGain(StemType.OTHER)
                val gClick = mix.effectiveClickGain()

                mixL.fill(0f, 0, framesToRender)
                mixR.fill(0f, 0, framesToRender)
                clickL.fill(0f, 0, framesToRender)
                clickR.fill(0f, 0, framesToRender)

                // Mix stems for non-negative timeline positions (during count-in frames < 0, stems stay silent!)
                if (readers.isNotEmpty() && frame + framesToRender > 0L) {
                    val audioStartOffset = if (frame < 0L) (-frame).toInt() else 0
                    val songFrameStart = if (frame < 0L) 0L else frame
                    val songReadCount = framesToRender - audioStartOffset
                    if (songReadCount > 0) {
                        for ((stem, reader) in readers) {
                            val g = when (stem) {
                                StemType.DRUMS -> gDrums
                                StemType.VOCALS -> gVocals
                                StemType.BASS -> gBass
                                StemType.OTHER -> gOther
                            }
                            if (g <= 0.0001f) continue
                            val got = reader.readStereoShorts(songFrameStart, songReadCount, stemScratch)
                            for (i in 0 until got) {
                                val dst = audioStartOffset + i
                                mixL[dst] += stemScratch[i * 2] * invShort * g
                                mixR[dst] += stemScratch[i * 2 + 1] * invShort * g
                            }
                        }
                    }
                }

                // Mix sample-accurate metronome click
                if (gClick > 0.0001f) {
                    metronome.renderBlock(frame, framesToRender, clickL, clickR, includeCountIn = true)
                }
                BandMixExporter.applyIemRoutingInPlace(mixL, mixR, clickL, clickR, gClick, mix.iemRouting, framesToRender)

                // Soft clip & convert to interleaved 16-bit PCM
                for (i in 0 until framesToRender) {
                    pcmOut[i * 2] = (BandMixExporter.softClip(mixL[i]) * 32767f).roundToInt().toShort()
                    pcmOut[i * 2 + 1] = (BandMixExporter.softClip(mixR[i]) * 32767f).roundToInt().toShort()
                }

                val written = track.write(pcmOut, 0, framesToRender * 2, AudioTrack.WRITE_BLOCKING)
                if (written < 0) break

                val nextFrame = frame + framesToRender
                timelineFrame.set(nextFrame)

                if (nowMono - lastUiEmitMs >= 33L) {
                    lastUiEmitMs = nowMono
                    onBeatUpdate(metronome.beatSnapshotAt(nextFrame, isPlaying = true))
                }
            }
        } catch (_: Throwable) {
            // Cleaned up in finally
        } finally {
            running.set(false)
            readers.values.forEach { runCatching { it.close() } }
            runCatching {
                track?.pause()
                track?.flush()
                track?.release()
            }
            onBeatUpdate(metronome.beatSnapshotAt(timelineFrame.get(), isPlaying = false))
        }
    }
}
