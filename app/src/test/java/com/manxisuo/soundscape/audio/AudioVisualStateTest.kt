package com.manxisuo.soundscape.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AudioVisualStateTest {
    @Before
    fun reset() {
        AudioVisualState.stop()
    }

    @Test
    fun takeIntervalUsesMeansAndBeatPeak() {
        AudioVisualState.begin()
        AudioVisualState.publish(AudioFrame(true, 0.02f, 0.1f, 0.2f, 0.3f, 0.05f))
        AudioVisualState.publish(AudioFrame(true, 0.04f, 0.3f, 0.2f, 0.1f, 0.80f))
        AudioVisualState.publish(AudioFrame(true, 0.03f, 0.2f, 0.2f, 0.2f, 0.10f))

        val interval = AudioVisualState.takeInterval()

        assertEquals(0.03f, interval.level, 0.0001f)
        assertEquals(0.04f, interval.peakLevel, 0.0001f)
        assertEquals(0.2f, interval.bass, 0.0001f)
        assertEquals(0.2f, interval.body, 0.0001f)
        assertEquals(0.2f, interval.air, 0.0001f)
        assertEquals(0.80f, interval.beat, 0.0001f)
        assertEquals(3, interval.frames)
        assertEquals(0, AudioVisualState.takeInterval().frames)
    }

    @Test
    fun publishAfterStopDoesNotReviveCapture() {
        AudioVisualState.begin()
        AudioVisualState.publish(AudioFrame(true, 0.2f, 0.2f, 0.2f, 0.2f, 0.4f))
        AudioVisualState.stop()
        AudioVisualState.publish(AudioFrame(true, 0.9f, 0.9f, 0.9f, 0.9f, 0.9f))

        assertFalse(AudioVisualState.frames.value.active)
        assertEquals(0f, AudioVisualState.frames.value.level, 0.0001f)
        assertEquals(0, AudioVisualState.takeInterval().frames)
    }
}
