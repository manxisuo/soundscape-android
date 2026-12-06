package com.manxisuo.soundscape.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.exp

data class AudioFrame(
    val active: Boolean = false,
    val level: Float = 0f,
    val bass: Float = 0f,
    val body: Float = 0f,
    val air: Float = 0f,
    val beat: Float = 0f,
)

object AudioVisualState {
    private val mutableRaw = MutableStateFlow(AudioFrame())
    private val mutableVisual = MutableStateFlow(AudioFrame())
    /** Unfiltered measurements. Keep poem triggering and diagnostics tied to this stream. */
    val frames: StateFlow<AudioFrame> = mutableRaw.asStateFlow()
    /** Smoothed measurements for driving scene animation. */
    val visualFrames: StateFlow<AudioFrame> = mutableVisual.asStateFlow()

    @Volatile private var smoothing = .45f
    private var previousAtNanos = 0L

    @Synchronized
    fun setResponseSmoothing(value: Float) {
        smoothing = value.coerceIn(0f, 1f)
    }

    @Synchronized
    fun publish(frame: AudioFrame) {
        mutableRaw.value = frame
        if (!frame.active) {
            mutableVisual.value = frame
            previousAtNanos = 0L
            return
        }

        val now = System.nanoTime()
        val dt = if (previousAtNanos == 0L) .02f else ((now - previousAtNanos) / 1_000_000_000f).coerceIn(.001f, .25f)
        previousAtNanos = now
        val previous = mutableVisual.value
        val amount = smoothing
        fun smooth(old: Float, target: Float, attackMs: Float, releaseMs: Float): Float {
            val timeMs = if (target > old) attackMs else releaseMs
            val alpha = (1f - exp(-dt * 1000f / timeMs.coerceAtLeast(1f))).coerceIn(0f, 1f)
            return old + (target - old) * alpha
        }
        // Sustained bands ease in and decay more slowly. Beat attacks remain immediate,
        // while their release is softened to avoid a flickering scene.
        mutableVisual.value = AudioFrame(
            active = true,
            level = smooth(previous.level, frame.level, 45f + 185f * amount, 150f + 500f * amount),
            bass = smooth(previous.bass, frame.bass, 55f + 210f * amount, 180f + 520f * amount),
            body = smooth(previous.body, frame.body, 55f + 210f * amount, 180f + 520f * amount),
            air = smooth(previous.air, frame.air, 55f + 210f * amount, 180f + 520f * amount),
            beat = smooth(previous.beat, frame.beat, 28f, 90f + 160f * amount),
        )
    }

    @Synchronized
    fun stop() {
        mutableRaw.value = AudioFrame()
        mutableVisual.value = AudioFrame()
        previousAtNanos = 0L
    }
}

