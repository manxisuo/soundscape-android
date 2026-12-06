package com.manxisuo.soundscape.audio

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/** Small radix-2 FFT and smoothed perceptual band meter for live rendering. */
internal class SpectrumAnalyzer(private val sampleRate: Int) {
    private val n = 1024
    private val real = DoubleArray(n)
    private val imag = DoubleArray(n)
    private var smoothBass = 0f
    private var smoothBody = 0f
    private var smoothAir = 0f
    private var smoothLevel = 0f
    private var lastBass = 0f
    private var beat = 0f

    fun analyze(buffer: ShortArray, count: Int): AudioFrame {
        var rmsSum = 0.0
        val usable = minOf(count, n * 2)
        for (i in 0 until n) {
            val sample = if (i * 2 + 1 < usable) {
                (buffer[i * 2].toInt() + buffer[i * 2 + 1].toInt()) / 2.0
            } else 0.0
            val normalized = sample / 32768.0
            rmsSum += normalized * normalized
            val window = 0.5 - 0.5 * cos(2.0 * PI * i / (n - 1))
            real[i] = normalized * window
            imag[i] = 0.0
        }
        fft()
        val level = sqrt(rmsSum / n).toFloat().coerceIn(0f, 1f)
        val bass = band(35.0, 220.0)
        val body = band(220.0, 2_000.0)
        val air = band(2_000.0, 10_000.0)
        smoothLevel = smooth(smoothLevel, level, 0.30f)
        smoothBass = smooth(smoothBass, bass, 0.34f)
        smoothBody = smooth(smoothBody, body, 0.26f)
        smoothAir = smooth(smoothAir, air, 0.22f)
        val transient = (smoothBass - lastBass).coerceAtLeast(0f) * 5f
        beat = maxOf(transient, beat * 0.82f).coerceIn(0f, 1f)
        lastBass = smoothBass
        return AudioFrame(true, smoothLevel, smoothBass, smoothBody, smoothAir, beat)
    }

    private fun band(fromHz: Double, toHz: Double): Float {
        val first = (fromHz * n / sampleRate).toInt().coerceAtLeast(1)
        val last = (toHz * n / sampleRate).toInt().coerceAtMost(n / 2 - 1)
        var total = 0.0
        var count = 0
        for (bin in first..last) {
            val magnitude = hypot(real[bin], imag[bin])
            total += magnitude * magnitude
            count++
        }
        val rms = if (count == 0) 0.0 else sqrt(total / count)
        return (ln(1.0 + rms * 42.0) / ln(43.0)).toFloat().coerceIn(0f, 1f)
    }

    private fun smooth(old: Float, value: Float, attack: Float) = old + (value - old) * attack

    private fun fft() {
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }
        var size = 2
        while (size <= n) {
            val angle = -2.0 * PI / size
            val stepReal = cos(angle)
            val stepImag = sin(angle)
            for (start in 0 until n step size) {
                var wr = 1.0; var wi = 0.0
                for (offset in 0 until size / 2) {
                    val even = start + offset
                    val odd = even + size / 2
                    val tr = wr * real[odd] - wi * imag[odd]
                    val ti = wr * imag[odd] + wi * real[odd]
                    real[odd] = real[even] - tr
                    imag[odd] = imag[even] - ti
                    real[even] += tr
                    imag[even] += ti
                    val nextWr = wr * stepReal - wi * stepImag
                    wi = wr * stepImag + wi * stepReal
                    wr = nextWr
                }
            }
            size = size shl 1
        }
    }
}
