package com.manxisuo.soundscape.poetry

import com.manxisuo.soundscape.audio.AudioFrame
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundFeaturesTest {
    @Test
    fun quietSnapshotsStayRestrained() {
        val summary = summarizeSound(List(15) {
            AudioFrame(active = true, level = 0.004f, bass = 0.3f, body = 0.3f, air = 0.2f, beat = 0.02f)
        })
        assertTrue(summary.energy, summary.energy.contains("克制"))
        assertTrue(summary.tempo, summary.tempo.contains("舒缓"))
    }

    @Test
    fun ordinaryPlaybackAndBeatPeaksAreNotForcedCalm() {
        val summary = summarizeSound(List(15) {
            AudioFrame(active = true, level = 0.08f, bass = 0.4f, body = 0.35f, air = 0.25f, beat = 0.45f)
        })
        assertTrue(summary.energy, summary.energy.contains("充沛"))
        assertTrue(summary.tempo, summary.tempo.contains("利落"))
    }

    @Test
    fun risingLevelIsDescribedAsOpening() {
        val summary = summarizeSound((0 until 15).map { index ->
            AudioFrame(active = true, level = 0.01f + index * 0.008f, bass = 0.3f, body = 0.3f, air = 0.2f, beat = 0.12f)
        })
        assertTrue(summary.motion, summary.motion.contains("升起"))
    }
}
