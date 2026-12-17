package app.lobo.band

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * In-place Radix-2 Cooley-Tukey FFT & IFFT for real-time / offline STFT stem separation.
 * Supports forward and inverse transforms with precomputed twiddle factors and bit-reversal table.
 */
class BandFft(val n: Int) {
    init {
        require(n >= 2 && (n and (n - 1)) == 0) { "FFT size must be power of 2, got $n" }
    }

    private val cosTable = DoubleArray(n / 2) { cos(2.0 * PI * it / n) }
    private val sinTable = DoubleArray(n / 2) { -sin(2.0 * PI * it / n) }
    private val bitRev = IntArray(n).also { rev ->
        val bits = Integer.numberOfTrailingZeros(n)
        for (i in 0 until n) rev[i] = Integer.reverse(i) ushr (32 - bits)
    }

    fun forward(re: DoubleArray, im: DoubleArray) {
        fftInternal(re, im, inverse = false)
    }

    fun inverse(re: DoubleArray, im: DoubleArray) {
        fftInternal(re, im, inverse = true)
        val invN = 1.0 / n
        for (i in 0 until n) {
            re[i] *= invN
            im[i] *= invN
        }
    }

    private fun fftInternal(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        for (i in 0 until n) {
            val j = bitRev[i]
            if (j > i) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        val sign = if (inverse) -1.0 else 1.0
        var size = 2
        while (size <= n) {
            val half = size ushr 1
            val step = n / size
            var start = 0
            while (start < n) {
                var k = 0
                for (j in start until start + half) {
                    val wr = cosTable[k]
                    val wi = sinTable[k] * sign
                    val l = j + half
                    val tr = re[l] * wr - im[l] * wi
                    val ti = re[l] * wi + im[l] * wr
                    re[l] = re[j] - tr
                    im[l] = im[j] - ti
                    re[j] += tr
                    im[j] += ti
                    k += step
                }
                start += size
            }
            size = size shl 1
        }
    }

    companion object {
        /** Periodic Hann window suitable for COLA overlap-add with 50% or 75% overlap. */
        fun hannWindow(n: Int): DoubleArray = DoubleArray(n) { 0.5 - 0.5 * cos(2.0 * PI * it / n) }
    }
}
