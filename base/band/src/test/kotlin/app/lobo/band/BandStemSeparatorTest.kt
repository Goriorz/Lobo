package app.lobo.band

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class BandStemSeparatorTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun fourStemsReconstructOriginalSignalAccurately() {
        val sr = BAND_SAMPLE_RATE
        val n = sr * 2 // 2 seconds
        val left = FloatArray(n)
        val right = FloatArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / sr
            val bass = 0.25 * sin(2.0 * PI * 80.0 * t)
            val vocalCenter = 0.25 * sin(2.0 * PI * 880.0 * t)
            val guitarL = 0.20 * sin(2.0 * PI * 1320.0 * t)
            val guitarR = 0.20 * sin(2.0 * PI * 1980.0 * t)
            val drumHit = if (i % (sr / 2) in 0 until 20) 0.45 else 0.0
            left[i] = (bass + vocalCenter + guitarL + drumHit).toFloat()
            right[i] = (bass + vocalCenter + guitarR + drumHit).toFloat()
        }

        val stems = BandStemSeparator.separateChunk(left, right, n, sr)

        // Check interior samples away from edge padding for bit-faithful COLA sum reconstruction.
        var errSq = 0.0
        var sigSq = 0.0
        for (i in 2048 until (n - 2048)) {
            val sumL = stems.drumsL[i] + stems.vocalsL[i] + stems.bassL[i] + stems.otherL[i]
            val sumR = stems.drumsR[i] + stems.vocalsR[i] + stems.bassR[i] + stems.otherR[i]
            val dL = left[i] - sumL
            val dR = right[i] - sumR
            errSq += dL * dL + dR * dR
            sigSq += left[i] * left[i] + right[i] * right[i]
        }
        val relRmsErr = sqrt(errSq / sigSq)
        assertTrue("Expected near-perfect reconstruction, got relRmsErr=$relRmsErr", relRmsErr < 0.02)
    }

    @Test
    fun subBassToneRoutesPredominantlyToBassStem() {
        val sr = BAND_SAMPLE_RATE
        val n = sr * 2
        val left = FloatArray(n) { i -> (0.5 * sin(2.0 * PI * 75.0 * i / sr)).toFloat() }
        val right = left.copyOf()

        val stems = BandStemSeparator.separateChunk(left, right, n, sr)
        val bassE = energy(stems.bassL, 4096, n - 4096)
        val vocalE = energy(stems.vocalsL, 4096, n - 4096)
        val otherE = energy(stems.otherL, 4096, n - 4096)
        assertTrue("Bass energy ($bassE) should dominate vocal ($vocalE) and other ($otherE)", bassE > vocalE * 10.0 && bassE > otherE * 10.0)
    }

    @Test
    fun centerVocalSeparatesFromWidePannedInstrument() {
        val sr = BAND_SAMPLE_RATE
        val n = sr * 2
        // Center 1000 Hz vocal vs hard-left 1000 Hz-adjacent stereo instrument
        val centerL = FloatArray(n) { i -> (0.4 * sin(2.0 * PI * 1000.0 * i / sr)).toFloat() }
        val centerR = centerL.copyOf()
        val centerStems = BandStemSeparator.separateChunk(centerL, centerR, n, sr)

        val wideL = FloatArray(n) { i -> (0.4 * sin(2.0 * PI * 1000.0 * i / sr)).toFloat() }
        val wideR = FloatArray(n) { i -> (-0.4 * sin(2.0 * PI * 1000.0 * i / sr)).toFloat() }
        val wideStems = BandStemSeparator.separateChunk(wideL, wideR, n, sr)

        val centerVocalRatio = energy(centerStems.vocalsL, 4096, n - 4096) / energy(centerL, 4096, n - 4096)
        val wideVocalRatio = energy(wideStems.vocalsL, 4096, n - 4096) / energy(wideL, 4096, n - 4096)
        assertTrue("Center vocal ratio ($centerVocalRatio) should greatly exceed wide-panned ratio ($wideVocalRatio)", centerVocalRatio > wideVocalRatio * 5.0)
    }

    @Test
    fun wavStreamingSeparationAndMixExportRoundTrip() {
        val sr = BAND_SAMPLE_RATE
        val n = sr // 1 second
        val wavIn = File(tmp.root, "input.wav")
        val left = FloatArray(n) { i -> (0.3 * sin(2.0 * PI * 440.0 * i / sr)).toFloat() }
        val right = FloatArray(n) { i -> (0.3 * sin(2.0 * PI * 660.0 * i / sr)).toFloat() }
        StreamingWavWriter(wavIn, sr, 2).use { it.writeStereoFloats(left, right) }

        val info = RandomAccessWavReader.parseHeader(wavIn)
        assertEquals(sr, info.sampleRate)
        assertEquals(2, info.channels)
        assertEquals(n.toLong(), info.totalFrames)

        val stemsDir = File(tmp.root, "stems")
        val stems = BandStemSeparator.separateWavToStems(wavIn, stemsDir)
        assertTrue(stems.allExist())

        val exportFile = File(tmp.root, "mix_with_click.wav")
        val metro = BandMetronomeEngine(sr).apply { bpm = 120.0 }
        BandMixExporter.exportMix(
            stemFiles = stems.asMap(),
            mixState = BandMixState().applyPreset(BandMixPreset.NO_DRUMS),
            outFile = exportFile,
            metronome = metro,
            includeClick = true,
        )
        assertTrue(exportFile.isFile && exportFile.length() > 44L)
        val expInfo = RandomAccessWavReader.parseHeader(exportFile)
        assertEquals(n.toLong(), expInfo.totalFrames)
    }

    private fun energy(arr: FloatArray, from: Int, to: Int): Double {
        var e = 0.0
        for (i in from until to) e += abs(arr[i].toDouble()) * abs(arr[i].toDouble())
        return e
    }
}
