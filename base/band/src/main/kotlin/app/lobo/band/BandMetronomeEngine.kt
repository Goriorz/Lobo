package app.lobo.band

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sample-accurate PCM metronome synthesizer & beat scheduler running at [sampleRate] Hz.
 *
 * Supports:
 * - 4 distinct synthesized percussion/click sounds ([ClickSound]) with accent, regular beat,
 *   subdivision, and count-in timbres.
 * - Constant-tempo click grids (BPM + TimeSignature + Subdivision + BeatOffset + Count-In bars).
 * - Analyzed song beat grids (`beatsSec`, `barStartsSec` from Lobo's Beat This! ONNX analyzer)
 *   so the click locks directly onto real human/recorded grooves when enabled.
 */
class BandMetronomeEngine(
    val sampleRate: Int = BAND_SAMPLE_RATE,
) {
    @Volatile var bpm: Double = 120.0
    @Volatile var timeSignature: TimeSignature = TimeSignature.FOUR_FOUR
    @Volatile var subdivision: Subdivision = Subdivision.QUARTER
    @Volatile var accentBeatOne: Boolean = true
    @Volatile var clickSound: ClickSound = ClickSound.WOODBLOCK
    @Volatile var countInBars: Int = 1
    @Volatile var beatOffsetMs: Long = 0L
    @Volatile var followBeatGrid: Boolean = true

    @Volatile private var gridBeatsSec: DoubleArray = DoubleArray(0)
    @Volatile private var gridBarStartsSec: DoubleArray = DoubleArray(0)

    private val clickBank: Map<ClickSound, ClickVoiceSet> = ClickSound.entries.associateWith {
        synthesizeVoiceSet(it, sampleRate)
    }

    private data class ClickVoiceSet(
        val accent: FloatArray,
        val regular: FloatArray,
        val sub: FloatArray,
        val countInAccent: FloatArray,
        val countInRegular: FloatArray,
    )

    private data class Trigger(
        val sampleIndex: Long,
        val voice: FloatArray,
    )

    fun setAnalyzedGrid(beatsSec: DoubleArray, barStartsSec: DoubleArray) {
        gridBeatsSec = beatsSec.copyOf()
        gridBarStartsSec = barStartsSec.copyOf()
    }

    fun clearAnalyzedGrid() {
        gridBeatsSec = DoubleArray(0)
        gridBarStartsSec = DoubleArray(0)
    }

    fun hasAnalyzedGrid(): Boolean = gridBeatsSec.size >= 4

    /** Duration of the count-in in samples (0 if countInBars <= 0). */
    fun countInSamples(): Long {
        val bars = countInBars.coerceIn(0, 4)
        if (bars == 0) return 0L
        val samplesPerBeat = samplesPerBeat()
        return (bars.toDouble() * timeSignature.numerator * samplesPerBeat).roundToLong()
    }

    fun samplesPerBeat(): Double {
        val clampedBpm = bpm.coerceIn(30.0, 300.0)
        // For compound 6/8 or 7/8, treat eighth note as denominator unit when counting numerator clicks.
        val denomScale = if (timeSignature.denominator == 8) 0.5 else 1.0
        return (60.0 / clampedBpm) * denomScale * sampleRate
    }

    /**
     * Renders sample-accurate metronome clicks for timeline frame range `[timelineStartFrame, timelineStartFrame + frames)`.
     *
     * When [includeCountIn] is true, negative timeline frames `[-countInSamples(), 0)` render the
     * count-in bars before song frame 0 starts!
     */
    fun renderBlock(
        timelineStartFrame: Long,
        frames: Int,
        outL: FloatArray,
        outR: FloatArray,
        includeCountIn: Boolean = true,
    ) {
        if (frames <= 0) return
        val voices = clickBank.getValue(clickSound)
        val maxVoiceLen = max(voices.accent.size, max(voices.regular.size, voices.sub.size)).toLong()
        val windowStart = timelineStartFrame - maxVoiceLen
        val windowEnd = timelineStartFrame + frames

        val triggers = ArrayList<Trigger>(16)

        // 1. Count-in triggers in [-countInSamples, 0)
        if (includeCountIn && countInBars > 0 && windowStart < 0L) {
            val totalCountIn = countInSamples()
            val spb = samplesPerBeat()
            val beatsPerBar = timeSignature.numerator
            val totalCountInBeats = countInBars.coerceIn(0, 4) * beatsPerBar
            for (b in 0 until totalCountInBeats) {
                val sampleIdx = -totalCountIn + (b * spb).roundToLong()
                if (sampleIdx in windowStart until windowEnd) {
                    val isDown = (b % beatsPerBar) == 0
                    val voice = if (isDown && accentBeatOne) voices.countInAccent else voices.countInRegular
                    triggers.add(Trigger(sampleIdx, voice))
                }
            }
        }

        // 2. Main timeline triggers for frame >= 0 (or standalone mode)
        if (windowEnd > 0L) {
            val beats = gridBeatsSec
            if (followBeatGrid && beats.size >= 4) {
                collectAnalyzedGridTriggers(
                    beats = beats,
                    barStarts = gridBarStartsSec,
                    windowStart = max(0L, windowStart),
                    windowEnd = windowEnd,
                    voices = voices,
                    out = triggers,
                )
            } else {
                collectConstantBpmTriggers(
                    windowStart = max(0L, windowStart),
                    windowEnd = windowEnd,
                    voices = voices,
                    out = triggers,
                )
            }
        }

        // 3. Mix all active triggers into [outL, outR]
        for (t in triggers) {
            val voice = t.voice
            val relStart = t.sampleIndex - timelineStartFrame
            val dstStart = max(0L, relStart).toInt()
            val dstEnd = min(frames.toLong(), relStart + voice.size).toInt()
            val srcOffset = (dstStart - relStart).toInt()
            for (i in dstStart until dstEnd) {
                val s = voice[srcOffset + (i - dstStart)]
                outL[i] += s
                outR[i] += s
            }
        }
    }

    /** Returns live visual beat & bar position for UI LED indicators at [timelineFrame]. */
    fun beatSnapshotAt(timelineFrame: Long, isPlaying: Boolean): BandBeatSnapshot {
        val beatsPerBar = timeSignature.numerator
        val spb = samplesPerBeat()
        val subs = subdivision.clicksPerBeat

        if (timelineFrame < 0L) {
            val totalCountIn = max(1L, countInSamples())
            val elapsedInCountIn = (totalCountIn + timelineFrame).coerceAtLeast(0L)
            val beatIdx = floor(elapsedInCountIn / spb).toInt().coerceAtLeast(0)
            val totalBeats = max(1, countInBars * beatsPerBar)
            return BandBeatSnapshot(
                barNumber = (beatIdx / beatsPerBar) + 1,
                beatInBar = (beatIdx % beatsPerBar) + 1,
                subdivisionIndex = 0,
                isCountIn = true,
                countInRemaining = (totalBeats - beatIdx).coerceAtLeast(1),
                positionMs = (timelineFrame * 1000L) / sampleRate,
                isPlaying = isPlaying,
            )
        }

        val offsetSamples = (beatOffsetMs * sampleRate) / 1000L
        val posMs = (timelineFrame * 1000L) / sampleRate
        val beats = gridBeatsSec
        if (followBeatGrid && beats.size >= 4) {
            val sec = (timelineFrame - offsetSamples).toDouble() / sampleRate
            var idx = beats.binarySearch(sec)
            if (idx < 0) idx = (-idx - 2).coerceAtLeast(0)
            val barIdx = findBarIndex(beats[idx], gridBarStartsSec, idx, beatsPerBar)
            val beatInBar = computeBeatInBar(idx, beats, gridBarStartsSec, beatsPerBar)
            return BandBeatSnapshot(
                barNumber = barIdx + 1,
                beatInBar = beatInBar,
                subdivisionIndex = 0,
                isCountIn = false,
                countInRemaining = 0,
                positionMs = posMs,
                isPlaying = isPlaying,
            )
        }

        val adjusted = (timelineFrame - offsetSamples).coerceAtLeast(0L)
        val beatFloat = adjusted / spb
        val totalBeat = floor(beatFloat).toLong().coerceAtLeast(0L)
        val frac = beatFloat - totalBeat
        val subIdx = floor(frac * subs).toInt().coerceIn(0, subs - 1)
        return BandBeatSnapshot(
            barNumber = (totalBeat / beatsPerBar).toInt() + 1,
            beatInBar = (totalBeat % beatsPerBar).toInt() + 1,
            subdivisionIndex = subIdx,
            isCountIn = false,
            countInRemaining = 0,
            positionMs = posMs,
            isPlaying = isPlaying,
        )
    }

    private fun collectConstantBpmTriggers(
        windowStart: Long,
        windowEnd: Long,
        voices: ClickVoiceSet,
        out: MutableList<Trigger>,
    ) {
        val spb = samplesPerBeat()
        val subs = subdivision.clicksPerBeat
        val spSub = spb / subs
        val beatsPerBar = timeSignature.numerator
        val offsetSamples = (beatOffsetMs * sampleRate) / 1000L

        val firstSub = max(0L, floor((windowStart - offsetSamples) / spSub).toLong())
        val lastSub = floor((windowEnd - offsetSamples) / spSub).toLong()
        for (k in firstSub..lastSub) {
            val sampleIdx = offsetSamples + (k * spSub).roundToLong()
            if (sampleIdx < windowStart || sampleIdx >= windowEnd) continue
            val isMainBeat = (k % subs) == 0L
            val voice = if (isMainBeat) {
                val beatIdx = k / subs
                val isDownbeat = (beatIdx % beatsPerBar) == 0L
                if (isDownbeat && accentBeatOne) voices.accent else voices.regular
            } else {
                voices.sub
            }
            out.add(Trigger(sampleIdx, voice))
        }
    }

    private fun collectAnalyzedGridTriggers(
        beats: DoubleArray,
        barStarts: DoubleArray,
        windowStart: Long,
        windowEnd: Long,
        voices: ClickVoiceSet,
        out: MutableList<Trigger>,
    ) {
        val offsetSamples = (beatOffsetMs * sampleRate) / 1000L
        val subs = subdivision.clicksPerBeat
        val beatsPerBar = timeSignature.numerator
        val minSec = (windowStart - offsetSamples).toDouble() / sampleRate - 1.5
        val maxSec = (windowEnd - offsetSamples).toDouble() / sampleRate + 0.1

        var startIdx = beats.binarySearch(minSec)
        if (startIdx < 0) startIdx = (-startIdx - 1).coerceAtLeast(0)
        startIdx = (startIdx - 1).coerceAtLeast(0)

        for (i in startIdx until beats.size) {
            val beatSec = beats[i]
            if (beatSec > maxSec) break
            val beatSample = offsetSamples + (beatSec * sampleRate).roundToLong()
            val isDownbeat = isDownbeatAt(beatSec, i, barStarts, beatsPerBar)
            if (beatSample in windowStart until windowEnd) {
                val voice = if (isDownbeat && accentBeatOne) voices.accent else voices.regular
                out.add(Trigger(beatSample, voice))
            }
            if (subs > 1 && i + 1 < beats.size) {
                val nextSample = offsetSamples + (beats[i + 1] * sampleRate).roundToLong()
                val span = nextSample - beatSample
                if (span > 0L) {
                    for (s in 1 until subs) {
                        val subSample = beatSample + (span * s) / subs
                        if (subSample in windowStart until windowEnd) {
                            out.add(Trigger(subSample, voices.sub))
                        }
                    }
                }
            }
        }
    }

    private fun isDownbeatAt(beatSec: Double, beatIdx: Int, barStarts: DoubleArray, beatsPerBar: Int): Boolean {
        if (barStarts.isEmpty()) return (beatIdx % beatsPerBar) == 0
        var pos = barStarts.binarySearch(beatSec)
        if (pos >= 0) return true
        pos = -pos - 1
        if (pos in barStarts.indices && kotlin.math.abs(barStarts[pos] - beatSec) <= 0.045) return true
        if (pos - 1 in barStarts.indices && kotlin.math.abs(barStarts[pos - 1] - beatSec) <= 0.045) return true
        return false
    }

    private fun findBarIndex(beatSec: Double, barStarts: DoubleArray, beatIdx: Int, beatsPerBar: Int): Int {
        if (barStarts.isEmpty()) return beatIdx / beatsPerBar
        var pos = barStarts.binarySearch(beatSec + 0.045)
        if (pos < 0) pos = (-pos - 2).coerceAtLeast(0)
        return pos
    }

    private fun computeBeatInBar(beatIdx: Int, beats: DoubleArray, barStarts: DoubleArray, beatsPerBar: Int): Int {
        if (barStarts.isEmpty()) return (beatIdx % beatsPerBar) + 1
        val barIdx = findBarIndex(beats[beatIdx], barStarts, beatIdx, beatsPerBar)
        val barStartSec = barStarts[barIdx]
        var count = 0
        var j = beatIdx
        while (j >= 0 && beats[j] >= barStartSec - 0.045) {
            count++
            j--
        }
        return count.coerceIn(1, beatsPerBar)
    }

    companion object {
        private fun synthesizeVoiceSet(sound: ClickSound, sr: Int): ClickVoiceSet = when (sound) {
            ClickSound.WOODBLOCK -> ClickVoiceSet(
                accent = synthWoodblock(sr, freqHz = 1480.0, decayMs = 28.0, gain = 0.92f),
                regular = synthWoodblock(sr, freqHz = 980.0, decayMs = 24.0, gain = 0.72f),
                sub = synthWoodblock(sr, freqHz = 740.0, decayMs = 15.0, gain = 0.42f),
                countInAccent = synthWoodblock(sr, freqHz = 1760.0, decayMs = 34.0, gain = 0.95f),
                countInRegular = synthWoodblock(sr, freqHz = 1220.0, decayMs = 26.0, gain = 0.78f),
            )
            ClickSound.DIGITAL -> ClickVoiceSet(
                accent = synthDigitalBeep(sr, freqHz = 1760.0, durationMs = 22.0, gain = 0.85f),
                regular = synthDigitalBeep(sr, freqHz = 1174.7, durationMs = 18.0, gain = 0.65f),
                sub = synthDigitalBeep(sr, freqHz = 880.0, durationMs = 12.0, gain = 0.36f),
                countInAccent = synthDigitalBeep(sr, freqHz = 2093.0, durationMs = 28.0, gain = 0.90f),
                countInRegular = synthDigitalBeep(sr, freqHz = 1396.9, durationMs = 20.0, gain = 0.72f),
            )
            ClickSound.HIHAT -> ClickVoiceSet(
                accent = synthHiHat(sr, decayMs = 45.0, bright = true, gain = 0.85f),
                regular = synthHiHat(sr, decayMs = 24.0, bright = false, gain = 0.62f),
                sub = synthHiHat(sr, decayMs = 14.0, bright = false, gain = 0.35f),
                countInAccent = synthHiHat(sr, decayMs = 55.0, bright = true, gain = 0.92f),
                countInRegular = synthHiHat(sr, decayMs = 28.0, bright = true, gain = 0.72f),
            )
            ClickSound.RIMSHOT -> ClickVoiceSet(
                accent = synthRimshot(sr, freqHz = 520.0, clickFreqHz = 2400.0, decayMs = 35.0, gain = 0.92f),
                regular = synthRimshot(sr, freqHz = 390.0, clickFreqHz = 1900.0, decayMs = 26.0, gain = 0.70f),
                sub = synthRimshot(sr, freqHz = 320.0, clickFreqHz = 1500.0, decayMs = 16.0, gain = 0.40f),
                countInAccent = synthRimshot(sr, freqHz = 620.0, clickFreqHz = 2800.0, decayMs = 40.0, gain = 0.95f),
                countInRegular = synthRimshot(sr, freqHz = 450.0, clickFreqHz = 2100.0, decayMs = 28.0, gain = 0.76f),
            )
        }

        private fun synthWoodblock(sr: Int, freqHz: Double, decayMs: Double, gain: Float): FloatArray {
            val len = ((decayMs * 3.5 / 1000.0) * sr).toInt().coerceAtLeast(64)
            val tau = (decayMs / 1000.0) * sr
            val out = FloatArray(len)
            for (i in 0 until len) {
                val t = i.toDouble() / sr
                val attack = min(1.0, i / (0.0008 * sr))
                val env = attack * exp(-i / tau)
                val body = sin(2.0 * PI * freqHz * t) + 0.38 * sin(2.0 * PI * (freqHz * 2.71) * t) * exp(-i / (tau * 0.45))
                out[i] = (body * env * gain * 0.75).toFloat()
            }
            return out
        }

        private fun synthDigitalBeep(sr: Int, freqHz: Double, durationMs: Double, gain: Float): FloatArray {
            val len = ((durationMs / 1000.0) * sr).toInt().coerceAtLeast(64)
            val fade = max(1, (0.002 * sr).toInt())
            val out = FloatArray(len)
            for (i in 0 until len) {
                val t = i.toDouble() / sr
                val env = when {
                    i < fade -> i.toDouble() / fade
                    i > len - fade -> (len - i).toDouble() / fade
                    else -> 1.0
                }
                val wave = sin(2.0 * PI * freqHz * t) + 0.15 * sin(2.0 * PI * (freqHz * 2.0) * t)
                out[i] = (wave * env * gain * 0.82).toFloat()
            }
            return out
        }

        private fun synthHiHat(sr: Int, decayMs: Double, bright: Boolean, gain: Float): FloatArray {
            val len = ((decayMs * 3.0 / 1000.0) * sr).toInt().coerceAtLeast(64)
            val tau = (decayMs / 1000.0) * sr
            val rng = Random(if (bright) 1337 else 7331)
            val out = FloatArray(len)
            var prev = 0.0
            for (i in 0 until len) {
                val noise = rng.nextDouble(-1.0, 1.0)
                // Simple high-pass differentiator for crisp metallic hi-hat snap
                val hp = noise - (if (bright) 0.92 else 0.78) * prev
                prev = noise
                val t = i.toDouble() / sr
                val metallic = sin(2.0 * PI * 6800.0 * t) * 0.25 + sin(2.0 * PI * 9200.0 * t) * 0.2
                val env = exp(-i / tau)
                out[i] = ((hp * 0.75 + metallic) * env * gain * 0.7).toFloat()
            }
            return out
        }

        private fun synthRimshot(sr: Int, freqHz: Double, clickFreqHz: Double, decayMs: Double, gain: Float): FloatArray {
            val len = ((decayMs * 3.2 / 1000.0) * sr).toInt().coerceAtLeast(64)
            val tau = (decayMs / 1000.0) * sr
            val rng = Random(4242)
            val out = FloatArray(len)
            for (i in 0 until len) {
                val t = i.toDouble() / sr
                val env = exp(-i / tau)
                val snapEnv = exp(-i / (tau * 0.22))
                val body = sin(2.0 * PI * freqHz * t) * 0.55
                val crack = sin(2.0 * PI * clickFreqHz * t) * 0.45 * snapEnv
                val noise = rng.nextDouble(-1.0, 1.0) * 0.35 * snapEnv
                out[i] = ((body + crack + noise) * env * gain * 0.85).toFloat()
            }
            return out
        }
    }
}
