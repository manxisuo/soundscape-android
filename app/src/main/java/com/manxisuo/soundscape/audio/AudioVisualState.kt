package com.manxisuo.soundscape.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AudioFrame(
    val active: Boolean = false,
    val level: Float = 0f,
    val bass: Float = 0f,
    val body: Float = 0f,
    val air: Float = 0f,
    val beat: Float = 0f,
)

object AudioVisualState {
    private val mutable = MutableStateFlow(AudioFrame())
    val frames: StateFlow<AudioFrame> = mutable.asStateFlow()

    fun publish(frame: AudioFrame) { mutable.value = frame }
    fun stop() { mutable.value = AudioFrame() }
}
