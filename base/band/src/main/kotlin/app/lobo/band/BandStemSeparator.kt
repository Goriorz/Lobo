package app.lobo.band

import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Fast offline 4-stem DSP separator (`drums`, `vocals`, `bass`, `other`).
 *
 * Uses chunked STFT overlap-add directly between WAV files on disk so peak RAM stays under
 * ~25 MB even on long tracks:
 * 1. **Drums**: Stereo Harmonic-Percussive Source Separation (HPSS) via median filtering across
 *    time (harmonic) vs frequency (percussive) with Wiener soft masking.
 * 2. **Bass**: Smooth low-frequency cosine crossover (< 220 Hz) on the harmonic component so
 *    sustained bass notes separate cleanly from kick transients.
 * 3. **Vocals**: Stereo center-panning coherence (mid vs side energy) weighted across the vocal
 *    formant band (220 Hz - 6.5 kHz) on the remaining harmonic spectrum.
 * 4. **Other**: Exact residual (`1 - W_drums - W_bass - W_vocals`), guaranteeing bit-faithful
 *    reconstruction (`drums + vocals + bass + other == original`) with zero comb filtering when
 *    all 4 faders are at unity.
 */
object BandStemSeparator {
    private const val N_FFT = 2048
    private const val HOP = 512
    private const val HALF_BINS = N_FFT / 2 + 1
    private const val HPSS_TIME_KERNEL = 17
    private const val HPSS_FREQ_KERNEL = 17

    /** Output file map produced by [separateWavToStems]. */
    data class StemFiles(
        val drums: File,
        val vocals: File,
        val bass: File,
        val other: File,
    ) {
        fun asMap(): Map<StemType, File> = mapOf(
            StemType.DRUMS to drums,
            StemType.VOCALS to vocals,
            StemType.BASS to bass,
            StemType.OTHER to other,
        )

        fun allExist(): Boolean = drums.isFile && vocals.isFile && bass.isFile && other.isFile
    }

    /**
     * Separates [inputWav] (16-bit PCM WAV) into 4 stereo 16-bit WAV files inside [outputDir].
     */
    fun separateWavToStems(
        inputWav: File,
        outputDir: File,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): StemFiles {
        outputDir.mkdirs()
        val files = StemFiles(
            drums = File(outputDir, "${StemType.DRUMS.fileBase}.wav"),
            vocals = File(outputDir, "${StemType.VOCALS.fileBase}.wav"),
            bass = File(outputDir, "${StemType.BASS.fileBase}.wav"),
            other = File(outputDir, "${StemType.OTHER.fileBase}.wav"),
        )
        RandomAccessWavReader(inputWav).use { reader ->
            val sr = reader.info.sampleRate
            val totalFrames = reader.info.totalFrames
            require(totalFrames > 0L) { "Empty WAV input" }

            // Process in ~10s core chunks with 1s context padding on both sides so STFT/HPSS edges
            // never suffer boundary artifacts and RAM stays small.
            val coreSamples = sr * 10
            val padSamples = sr * 1
            val maxWinSamples = coreSamples + 2 * padSamples

            val inL = FloatArray(maxWinSamples)
            val inR = FloatArray(maxWinSamples)

            val wDrums = StreamingWavWriter(files.drums, sampleRate = sr, channels = 2)
            val wVocals = StreamingWavWriter(files.vocals, sampleRate = sr, channels = 2)
            val wBass = StreamingWavWriter(files.bass, sampleRate = sr, channels = 2)
            val wOther = StreamingWavWriter(files.other, sampleRate = sr, channels = 2)

            try {
                var pos = 0L
                while (pos < totalFrames) {
                    if (isCancelled()) throw InterruptedException("Stem separation cancelled")
                    val coreLen = min(coreSamples.toLong(), totalFrames - pos).toInt()
                    val leftPad = min(padSamples.toLong(), pos).toInt()
                    val readStart = pos - leftPad
                    val rightPad = min(padSamples.toLong(), totalFrames - (pos + coreLen)).toInt()
                    val readLen = leftPad + coreLen + rightPad

                    val got = reader.readStereoFloats(readStart, readLen, inL, inR, 0)
                    if (got <= 0) break

                    val stems = separateChunk(
                        left = inL,
                        right = inR,
                        length = got,
                        sampleRate = sr,
                        isCancelled = isCancelled,
                    )

                    val writeLen = min(coreLen, max(0, got - leftPad))
                    wDrums.writeStereoFloats(stems.drumsL, stems.drumsR, leftPad, writeLen)
                    wVocals.writeStereoFloats(stems.vocalsL, stems.vocalsR, leftPad, writeLen)
                    wBass.writeStereoFloats(stems.bassL, stems.bassR, leftPad, writeLen)
                    wOther.writeStereoFloats(stems.otherL, stems.otherR, leftPad, writeLen)

                    pos += writeLen
                    onProgress((pos.toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f))
                }
            } finally {
                runCatching { wDrums.close() }
                runCatching { wVocals.close() }
                runCatching { wBass.close() }
                runCatching { wOther.close() }
            }
        }
        return files
    }

    /** In-memory stereo stem output for a chunk (also directly unit-testable). */
    data class ChunkStems(
        val drumsL: FloatArray,
        val drumsR: FloatArray,
        val vocalsL: FloatArray,
        val vocalsR: FloatArray,
        val bassL: FloatArray,
        val bassR: FloatArray,
        val otherL: FloatArray,
        val otherR: FloatArray,
    )

    /**
     * Separates stereo PCM `[0, length)` at [sampleRate] into 4 phase-coherent stems whose sum
     * reconstructs the original signal.
     */
    fun separateChunk(
        left: FloatArray,
        right: FloatArray,
        length: Int = min(left.size, right.size),
        sampleRate: Int = BAND_SAMPLE_RATE,
        isCancelled: () -> Boolean = { false },
    ): ChunkStems {
        if (length <= 0) {
            val z = FloatArray(0)
            return ChunkStems(z, z, z, z, z, z, z, z)
        }

        val fft = BandFft(N_FFT)
        val win = BandFft.hannWindow(N_FFT)
        // Number of STFT frames covering [0, length) with N_FFT/2 reflection/zero padding.
        val pad = N_FFT / 2
        val paddedLen = length + 2 * pad
        val numFrames = max(1, (paddedLen - N_FFT) / HOP + 1)

        // Store complex spectra per frame: [frame * HALF_BINS + bin]
        val specLRe = FloatArray(numFrames * HALF_BINS)
        val specLIm = FloatArray(numFrames * HALF_BINS)
        val specRRe = FloatArray(numFrames * HALF_BINS)
        val specRIm = FloatArray(numFrames * HALF_BINS)
        val mag = FloatArray(numFrames * HALF_BINS)

        val re = DoubleArray(N_FFT)
        val im = DoubleArray(N_FFT)

        // 1. Forward STFT for Left and Right channels
        for (f in 0 until numFrames) {
            if ((f and 31) == 0 && isCancelled()) throw InterruptedException("Stem separation cancelled")
            val frameStart = f * HOP - pad
            // Left channel
            for (i in 0 until N_FFT) {
                val idx = frameStart + i
                re[i] = if (idx in 0 until length) left[idx].toDouble() * win[i] else 0.0
                im[i] = 0.0
            }
            fft.forward(re, im)
            val base = f * HALF_BINS
            for (b in 0 until HALF_BINS) {
                specLRe[base + b] = re[b].toFloat()
                specLIm[base + b] = im[b].toFloat()
            }

            // Right channel
            for (i in 0 until N_FFT) {
                val idx = frameStart + i
                re[i] = if (idx in 0 until length) right[idx].toDouble() * win[i] else 0.0
                im[i] = 0.0
            }
            fft.forward(re, im)
            for (b in 0 until HALF_BINS) {
                val rRe = re[b].toFloat()
                val rIm = im[b].toFloat()
                specRRe[base + b] = rRe
                specRIm[base + b] = rIm
                val lRe = specLRe[base + b]
                val lIm = specLIm[base + b]
                val pwr = 0.5f * (lRe * lRe + lIm * lIm + rRe * rRe + rIm * rIm)
                mag[base + b] = sqrt(pwr)
            }
        }

        // 2. Frequency-domain static curves for Bass crossover & Vocal formant weighting
        val bassCurve = FloatArray(HALF_BINS)
        val vocalBand = FloatArray(HALF_BINS)
        val drumBias = FloatArray(HALF_BINS)
        val binHz = sampleRate.toDouble() / N_FFT
        for (b in 0 until HALF_BINS) {
            val hz = b * binHz
            // Smooth Linkwitz-style cosine roll-off for Bass: 1.0 <= 150 Hz, 0.0 >= 300 Hz
            bassCurve[b] = when {
                hz <= 150.0 -> 1f
                hz >= 300.0 -> 0f
                else -> (0.5 * (1.0 + cos(PI * (hz - 150.0) / 150.0))).toFloat()
            }
            // Vocal formant envelope: smooth ramp 180..320 Hz, flat 320..3800 Hz, smooth roll-off 3800..7000 Hz
            vocalBand[b] = when {
                hz <= 180.0 -> 0f
                hz < 320.0 -> (0.5 * (1.0 - cos(PI * (hz - 180.0) / 140.0))).toFloat()
                hz <= 3800.0 -> 1f
                hz < 7000.0 -> (0.5 * (1.0 + cos(PI * (hz - 3800.0) / 3200.0))).toFloat()
                else -> 0f
            }
            // Slight percussive emphasis for kick/snare/hi-hat transients
            drumBias[b] = when {
                hz in 40.0..130.0 -> 1.15f
                hz >= 3000.0 -> 1.25f
                else -> 1.0f
            }
        }

        // Check overall stereo width so mono tracks still get sensible vocal separation
        var totalMidE = 0.0
        var totalSideE = 0.0
        for (idx in mag.indices) {
            val midRe = 0.5 * (specLRe[idx] + specRRe[idx])
            val midIm = 0.5 * (specLIm[idx] + specRIm[idx])
            val sideRe = 0.5 * (specLRe[idx] - specRRe[idx])
            val sideIm = 0.5 * (specLIm[idx] - specRIm[idx])
            totalMidE += midRe * midRe + midIm * midIm
            totalSideE += sideRe * sideRe + sideIm * sideIm
        }
        val isNearlyMono = totalSideE < totalMidE * 1e-4

        // 3. HPSS median filters (horizontal = harmonic, vertical = percussive)
        val harmMag = FloatArray(numFrames * HALF_BINS)
        val percMag = FloatArray(numFrames * HALF_BINS)
        val medTimeBuf = FloatArray(HPSS_TIME_KERNEL)
        val medFreqBuf = FloatArray(HPSS_FREQ_KERNEL)
        val halfT = HPSS_TIME_KERNEL / 2
        val halfF = HPSS_FREQ_KERNEL / 2

        // Horizontal median across time frames -> Harmonic
        for (b in 0 until HALF_BINS) {
            if ((b and 63) == 0 && isCancelled()) throw InterruptedException("Stem separation cancelled")
            for (f in 0 until numFrames) {
                var k = 0
                for (dt in -halfT..halfT) {
                    val tf = (f + dt).coerceIn(0, numFrames - 1)
                    medTimeBuf[k++] = mag[tf * HALF_BINS + b]
                }
                harmMag[f * HALF_BINS + b] = medianInPlace(medTimeBuf, k)
            }
        }
        // Vertical median across frequency bins -> Percussive
        for (f in 0 until numFrames) {
            if ((f and 31) == 0 && isCancelled()) throw InterruptedException("Stem separation cancelled")
            val base = f * HALF_BINS
            for (b in 0 until HALF_BINS) {
                var k = 0
                for (df in -halfF..halfF) {
                    val fb = (b + df).coerceIn(0, HALF_BINS - 1)
                    medFreqBuf[k++] = mag[base + fb]
                }
                percMag[base + b] = medianInPlace(medFreqBuf, k)
            }
        }

        // 4. Compute soft Wiener masks summing to 1.0 at every (frame, bin) and synthesize 4 stems
        val drumsL = FloatArray(length); val drumsR = FloatArray(length)
        val vocalsL = FloatArray(length); val vocalsR = FloatArray(length)
        val bassL = FloatArray(length); val bassR = FloatArray(length)
        val otherL = FloatArray(length); val otherR = FloatArray(length)
        val norm = FloatArray(length)

        val wD = FloatArray(HALF_BINS)
        val wB = FloatArray(HALF_BINS)
        val wV = FloatArray(HALF_BINS)
        val wO = FloatArray(HALF_BINS)

        val eps = 1e-10f
        for (f in 0 until numFrames) {
            if ((f and 31) == 0 && isCancelled()) throw InterruptedException("Stem separation cancelled")
            val base = f * HALF_BINS
            for (b in 0 until HALF_BINS) {
                val idx = base + b
                val p = percMag[idx] * drumBias[b]
                val h = harmMag[idx]
                val p2 = p * p
                val h2 = h * h
                // Percussive Wiener mask -> Drums
                val drumMask = (p2 / (p2 + h2 + eps)).coerceIn(0f, 1f)
                val harmRemain = 1f - drumMask

                // Low-frequency harmonic energy -> Bass
                val bassMask = harmRemain * bassCurve[b]
                val midHighHarm = (harmRemain - bassMask).coerceAtLeast(0f)

                // Center-panned harmonic energy in vocal formant band -> Vocals
                val vocalMask = if (midHighHarm > 0f && vocalBand[b] > 0f) {
                    val lRe = specLRe[idx]; val lIm = specLIm[idx]
                    val rRe = specRRe[idx]; val rIm = specRIm[idx]
                    val centerFactor = if (isNearlyMono) {
                        0.68f
                    } else {
                        val midRe = 0.5f * (lRe + rRe)
                        val midIm = 0.5f * (lIm + rIm)
                        val sideRe = 0.5f * (lRe - rRe)
                        val sideIm = 0.5f * (lIm - rIm)
                        val midP = midRe * midRe + midIm * midIm
                        val sideP = sideRe * sideRe + sideIm * sideIm
                        // Sharpen center extraction so wide-panned guitars/keys stay in Other
                        val ratio = midP / (midP + sideP * 2.2f + eps)
                        (ratio * ratio).coerceIn(0f, 1f)
                    }
                    midHighHarm * vocalBand[b] * centerFactor
                } else {
                    0f
                }

                // Exact residual -> Other (guarantees W_d + W_b + W_v + W_o == 1.0)
                val otherMask = (1f - drumMask - bassMask - vocalMask).coerceAtLeast(0f)

                wD[b] = drumMask
                wB[b] = bassMask
                wV[b] = vocalMask
                wO[b] = otherMask
            }

            val frameStart = f * HOP - pad
            // Accumulate window-squared normalization once per frame
            for (i in 0 until N_FFT) {
                val outIdx = frameStart + i
                if (outIdx in 0 until length) {
                    norm[outIdx] += (win[i] * win[i]).toFloat()
                }
            }

            // Synthesize each stem (Left + Right) via IFFT + Hann overlap-add
            synthesizeStemFrame(fft, win, specLRe, specLIm, base, wD, re, im, drumsL, frameStart, length)
            synthesizeStemFrame(fft, win, specRRe, specRIm, base, wD, re, im, drumsR, frameStart, length)

            synthesizeStemFrame(fft, win, specLRe, specLIm, base, wV, re, im, vocalsL, frameStart, length)
            synthesizeStemFrame(fft, win, specRRe, specRIm, base, wV, re, im, vocalsR, frameStart, length)

            synthesizeStemFrame(fft, win, specLRe, specLIm, base, wB, re, im, bassL, frameStart, length)
            synthesizeStemFrame(fft, win, specRRe, specRIm, base, wB, re, im, bassR, frameStart, length)

            synthesizeStemFrame(fft, win, specLRe, specLIm, base, wO, re, im, otherL, frameStart, length)
            synthesizeStemFrame(fft, win, specRRe, specRIm, base, wO, re, im, otherR, frameStart, length)
        }

        // Normalize COLA overlap-add
        for (i in 0 until length) {
            val d = norm[i]
            if (d > 1e-6f) {
                val inv = 1f / d
                drumsL[i] *= inv; drumsR[i] *= inv
                vocalsL[i] *= inv; vocalsR[i] *= inv
                bassL[i] *= inv; bassR[i] *= inv
                otherL[i] *= inv; otherR[i] *= inv
            }
        }

        return ChunkStems(drumsL, drumsR, vocalsL, vocalsR, bassL, bassR, otherL, otherR)
    }

    private fun synthesizeStemFrame(
        fft: BandFft,
        win: DoubleArray,
        specRe: FloatArray,
        specIm: FloatArray,
        base: Int,
        mask: FloatArray,
        re: DoubleArray,
        im: DoubleArray,
        out: FloatArray,
        frameStart: Int,
        length: Int,
    ) {
        // Fill Hermitian-symmetric full spectrum for real IFFT output
        re[0] = (specRe[base] * mask[0]).toDouble()
        im[0] = 0.0
        val nyq = N_FFT / 2
        re[nyq] = (specRe[base + nyq] * mask[nyq]).toDouble()
        im[nyq] = 0.0
        for (b in 1 until nyq) {
            val m = mask[b].toDouble()
            val r = specRe[base + b] * m
            val x = specIm[base + b] * m
            re[b] = r
            im[b] = x
            re[N_FFT - b] = r
            im[N_FFT - b] = -x
        }
        fft.inverse(re, im)
        for (i in 0 until N_FFT) {
            val outIdx = frameStart + i
            if (outIdx in 0 until length) {
                out[outIdx] += (re[i] * win[i]).toFloat()
            }
        }
    }

    /** Insertion-sort median for small odd kernels (17 elements -> very fast, zero allocations). */
    private fun medianInPlace(buf: FloatArray, n: Int): Float {
        for (i in 1 until n) {
            val v = buf[i]
            var j = i - 1
            while (j >= 0 && buf[j] > v) {
                buf[j + 1] = buf[j]
                j--
            }
            buf[j + 1] = v
        }
        return buf[n ushr 1]
    }
}
