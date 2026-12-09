package com.manxisuo.soundscape.audio

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SpectrumAnalyzerTest {
    @Test
    fun beatReleaseFollowsTimeInsteadOfCallbackCount() {
        val analyzer = SpectrumAnalyzer(44_100, 2)
        val burst = tone(80.0)
        val silence = ShortArray(burst.size)
        var time = 0L
        val hit = analyzer.analyze(burst, burst.size, time)
        assertTrue("bass onset should read as a beat, got ${hit.beat}", hit.beat > 0.2f)

        var packed = hit.beat
        time += 20_000_000L
        repeat(40) {
            packed = analyzer.analyze(silence, silence.size, time).beat
            time += 2_000_000L
        }
        assertTrue("short reads must not extinguish the hit, got $packed from ${hit.beat}", packed > hit.beat * 0.25f)

        time += 600_000_000L
        val later = analyzer.analyze(silence, silence.size, time).beat
        assertTrue("beat should release after half a second, got $later", later < hit.beat * 0.05f)
    }

    @Test
    fun highFrequencyHitMovesTheBeat() {
        val analyzer = SpectrumAnalyzer(44_100, 2)
        var time = 0L
        analyzer.analyze(ShortArray(2048), 2048, time)
        time += 20_000_000L
        val hat = analyzer.analyze(tone(4_000.0), 2048, time)
        assertTrue("high-frequency hit should move the beat, got ${hat.beat}", hat.beat > 0.09f)
    }

    @Test
    fun steadyToneDoesNotHoldTheBeat() {
        val analyzer = SpectrumAnalyzer(44_100, 2)
        val tone = tone(180.0)
        var time = 0L
        var beat = 0f
        repeat(30) {
            beat = analyzer.analyze(tone, tone.size, time).beat
            time += 50_000_000L
        }
        assertTrue("a steady tone should let the beat release, got $beat", beat < 0.15f)
    }

    private fun tone(
        frequencyHz: Double,
        frames: Int = 1024,
        channels: Int = 2,
        amplitude: Double = 0.85,
    ): ShortArray {
        val samples = ShortArray(frames * channels)
        for (frame in 0 until frames) {
            val value = (sin(2.0 * PI * frequencyHz * frame / 44_100.0) * amplitude * 32767.0)
                .toInt()
                .coerceIn(-32767, 32767)
                .toShort()
            for (channel in 0 until channels) samples[frame * channels + channel] = value
        }
        return samples
    }
}
