package com.music.spotui.di

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Live Karaoke vocal reduction level for the local player (0f = off / bit-exact bypass,
 * 1f = maximum center-channel vocal attenuation). Read directly on the ExoPlayer audio thread.
 */
object Karaoke {
    const val MIN_LEVEL = 0f
    const val MAX_LEVEL = 1f
    @Volatile var level: Float = 0f
}

/**
 * Frequency-selective Mid/Side **Karaoke Vocal Attenuation** stage for ExoPlayer (`LocalPlayer`).
 *
 * Unlike naive `L - R` subtraction (which hollows out bass & kick drums), this processor splits
 * the stereo Mid signal `(L + R) / 2` into three bands via smooth 1-pole filters:
 * - **Low band (< ~180 Hz)**: bass & kick drum — preserved 100% intact in the center!
 * - **Vocal band (~180 Hz – 6.5 kHz)**: center-panned lead vocals — smoothly attenuated by [level].
 * - **Air band (> ~6.5 kHz)**: cymbals & shimmer — preserved cleanly.
 *
 * Stereo instrumentation in the Side channel `(L - R) / 2` is slightly lifted to maintain energy,
 * and a fast `-0.1 dBFS` peak limiter prevents clipping. When [level] is `0f` (settled), input
 * samples are copied verbatim bit-for-bit with zero DSP overhead.
 */
@UnstableApi
class KaraokeProcessor(private val source: () -> Float = { Karaoke.level }) : BaseAudioProcessor() {
    private var isFloat = false
    private var reduction = 0f
    private var lowAlpha = 0f
    private var highAlpha = 0f
    private var lowState = 0f
    private var highState = 0f
    private var limiterGain = 1f
    private var release = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val enc = inputAudioFormat.encoding
        if ((enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) ||
            inputAudioFormat.channelCount != 2 ||
            inputAudioFormat.sampleRate <= 0
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        isFloat = enc == C.ENCODING_PCM_FLOAT
        val sr = inputAudioFormat.sampleRate.toFloat()
        lowAlpha = (1.0 - exp(-2.0 * PI * LOW_CUTOFF_HZ / sr)).toFloat().coerceIn(0.001f, 0.99f)
        highAlpha = (1.0 - exp(-2.0 * PI * HIGH_CUTOFF_HZ / sr)).toFloat().coerceIn(0.001f, 0.99f)
        release = 1f - exp(-1f / (0.2f * sr))
        return inputAudioFormat
    }

    override fun onFlush() {
        reduction = target()
        lowState = 0f
        highState = 0f
        limiterGain = 1f
    }

    override fun onReset() {
        reduction = 0f
        lowState = 0f
        highState = 0f
        limiterGain = 1f
    }

    private fun target(): Float = source().coerceIn(Karaoke.MIN_LEVEL, Karaoke.MAX_LEVEL)

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val tgt = target()
        if (tgt <= SETTLED && reduction <= SETTLED && limiterGain > 1f - SETTLED) {
            reduction = 0f
            lowState = 0f
            highState = 0f
            limiterGain = 1f
            val out = replaceOutputBuffer(inputBuffer.remaining())
            out.put(inputBuffer)
            out.flip()
            return
        }
        val frameBytes = if (isFloat) 8 else 4
        val frames = inputBuffer.remaining() / frameBytes
        if (frames == 0) return
        val out = replaceOutputBuffer(frames * frameBytes)
        inputBuffer.order(ByteOrder.nativeOrder())

        var left = frames
        while (left > 0) {
            val block = min(left, GLIDE_FRAMES)
            reduction += (tgt - reduction) * GLIDE_RATE
            if (abs(tgt - reduction) < SETTLED) reduction = tgt
            val vocalKeep = 1f - reduction * MAX_VOCAL_CUT
            val sideBoost = 1f + reduction * SIDE_COMPENSATION
            val unwinding = reduction <= SETTLED
            if (unwinding) limiterGain += (1f - limiterGain) * GLIDE_RATE

            repeat(block) {
                val l = if (isFloat) inputBuffer.float else inputBuffer.short * (1f / 32768f)
                val r = if (isFloat) inputBuffer.float else inputBuffer.short * (1f / 32768f)
                val mid = (l + r) * 0.5f
                val side = (l - r) * 0.5f

                // 3-band split on Mid channel: preserve bass (<180 Hz) & air (>6.5 kHz), cut vocal mid band!
                lowState += lowAlpha * (mid - lowState)
                highState += highAlpha * (mid - highState)
                val midLow = lowState
                val midVocal = highState - lowState
                val midHigh = mid - highState

                val outMid = midLow + midHigh + midVocal * vocalKeep
                val outSide = side * sideBoost

                var outL = outMid + outSide
                var outR = outMid - outSide

                if (!unwinding) {
                    val peak = max(abs(outL), abs(outR))
                    limiterGain += (1f - limiterGain) * release
                    if (peak * limiterGain > CEILING) limiterGain = CEILING / peak
                }
                outL *= limiterGain
                outR *= limiterGain

                if (isFloat) {
                    out.putFloat(outL)
                    out.putFloat(outR)
                } else {
                    out.putShort((outL * 32768f).roundToInt().coerceIn(-32768, 32767).toShort())
                    out.putShort((outR * 32768f).roundToInt().coerceIn(-32768, 32767).toShort())
                }
            }
            if (abs(lowState) < 1e-12f) lowState = 0f
            if (abs(highState) < 1e-12f) highState = 0f
            left -= block
        }
        out.flip()
    }

    companion object {
        private const val LOW_CUTOFF_HZ = 180.0
        private const val HIGH_CUTOFF_HZ = 6_500.0
        private const val MAX_VOCAL_CUT = 0.96f
        private const val SIDE_COMPENSATION = 0.24f
        private const val GLIDE_FRAMES = 64
        private const val GLIDE_RATE = 0.08f
        private const val SETTLED = 0.001f
        private const val CEILING = 0.9886f
    }
}
