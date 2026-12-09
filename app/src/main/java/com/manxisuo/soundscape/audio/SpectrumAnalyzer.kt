package com.manxisuo.soundscape.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/** Small radix-2 FFT and smoothed perceptual band meter for live rendering. */
internal class SpectrumAnalyzer(private val sampleRate: Int, private val channelCount: Int = 2) {
    private val n = 1024
    private val real = DoubleArray(n)
    private val imag = DoubleArray(n)
    private var smoothBass = 0f
    private var smoothBody = 0f
    private var smoothAir = 0f
    private var smoothLevel = 0f
    private var lastRawBass = 0f
    private var lastRawBody = 0f
    private var lastRawAir = 0f
    private var lastAnalyzeNanos = 0L
    private var beat = 0f

    fun analyze(buffer: ShortArray, count: Int, nowNanos: Long = System.nanoTime()): AudioFrame {
        var rmsSum = 0.0
        val usable = minOf(count, n * channelCount)
        for (i in 0 until n) {
            val firstChannelIndex = i * channelCount
            val sample = if (firstChannelIndex + channelCount <= usable) {
                var sum = 0.0
                for (channel in 0 until channelCount) sum += buffer[firstChannelIndex + channel].toInt()
                sum / channelCount
            } else 0.0
            val normalized = sample / 32768.0
            rmsSum += normalized * normalized
            val window = 0.5 - 0.5 * cos(2.0 * PI * i / (n - 1))
            real[i] = normalized * window
            imag[i] = 0.0
        }
        fft()
        val level = sqrt(rmsSum / n).toFloat().coerceIn(0f, 1f)
        // FFT output grows with the window size. Normalize it before converting
        // to dB; otherwise even ordinary playback clips every band at 1.0.
        val bass = band(35.0, 220.0, floorDb = -54.0)
        val body = band(220.0, 2_000.0, floorDb = -57.0)
        val air = band(2_000.0, 10_000.0, floorDb = -63.0)
        // Flux is taken before smoothing so a hat or snare is not averaged away.
        val bassFlux = (bass - lastRawBass).coerceAtLeast(0f)
        val bodyFlux = (body - lastRawBody).coerceAtLeast(0f)
        val airFlux = (air - lastRawAir).coerceAtLeast(0f)
        lastRawBass = bass
        lastRawBody = body
        lastRawAir = air
        smoothLevel = smooth(smoothLevel, level, 0.30f)
        smoothBass = smooth(smoothBass, bass, 0.34f)
        smoothBody = smooth(smoothBody, body, 0.26f)
        smoothAir = smooth(smoothAir, air, 0.22f)
        val onset = (bassFlux * 2.4f + bodyFlux * 1.6f + airFlux * 1.3f).coerceIn(0f, 1f)
        val dt = if (lastAnalyzeNanos == 0L) {
            0.02f
        } else {
            ((nowNanos - lastAnalyzeNanos) / 1_000_000_000f).coerceAtLeast(0.001f)
        }
        lastAnalyzeNanos = nowNanos
        // Release follows elapsed time. A device that returns many short reads must not
        // extinguish a hit that would still be visible a tenth of a second later.
        beat = maxOf(onset, beat * exp(-dt / BEAT_RELEASE_SECONDS)).coerceIn(0f, 1f)
        return AudioFrame(true, smoothLevel, smoothBass, smoothBody, smoothAir, beat)
    }

    private fun band(fromHz: Double, toHz: Double, floorDb: Double): Float {
        val first = (fromHz * n / sampleRate).toInt().coerceAtLeast(1)
        val last = (toHz * n / sampleRate).toInt().coerceAtMost(n / 2 - 1)
        var total = 0.0
        var count = 0
        for (bin in first..last) {
            total += real[bin] * real[bin] + imag[bin] * imag[bin]
            count++
        }
        if (count == 0 || total <= 1e-16) return 0f

        // Convert the unscaled FFT-bin RMS back to an approximate signal
        // amplitude. A logarithmic dB window preserves useful movement across
        // quiet and loud material without pinning every band at the ceiling.
        val amplitude = sqrt(total / count) / (n / 2.0)
        val db = 20.0 * ln(amplitude) / ln(10.0)
        return ((db - floorDb) / 34.0).toFloat().coerceIn(0f, 1f)
    }

    private fun smooth(old: Float, value: Float, attack: Float) = old + (value - old) * attack

    private companion object {
        const val BEAT_RELEASE_SECONDS = 0.12f
    }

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
