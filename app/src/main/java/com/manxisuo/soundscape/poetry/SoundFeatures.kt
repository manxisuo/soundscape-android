package com.manxisuo.soundscape.poetry

import com.manxisuo.soundscape.audio.AudioFrame
import kotlin.math.ln

/**
 * Maps linear RMS into the same kind of 0–1 window used by the band meters.
 * Ordinary playback sits well below a raw RMS of 0.18, so poem energy uses this
 * scale instead of treating that raw number as "loud".
 */
internal fun perceptualEnergy(linearRms: Float): Float {
    if (linearRms <= 1e-6f) return 0f
    val db = 20.0 * ln(linearRms.toDouble()) / ln(10.0)
    return ((db + 50.0) / 40.0).toFloat().coerceIn(0f, 1f)
}

internal fun summarizeSound(samples: List<AudioFrame>): SoundSummary {
    fun mean(part: List<AudioFrame>, pick: (AudioFrame) -> Float): Float =
        if (part.isEmpty()) 0f else part.sumOf { pick(it).toDouble() }.toFloat() / part.size
    val fifth = (samples.size / 5).coerceAtLeast(1)
    val first = mean(samples.take(fifth), AudioFrame::level)
    val last = mean(samples.takeLast(fifth), AudioFrame::level)
    val level = mean(samples, AudioFrame::level)
    val bass = mean(samples, AudioFrame::bass)
    val body = mean(samples, AudioFrame::body)
    val air = mean(samples, AudioFrame::air)
    val pulse = mean(samples, AudioFrame::beat)
    val delta = perceptualEnergy(last) - perceptualEnergy(first)
    val motion = when {
        delta > .10f -> "情绪逐渐升起"
        delta < -.10f -> "情绪渐渐收束"
        else -> "情绪平稳，含有细微变化"
    }
    val perceived = perceptualEnergy(level)
    return SoundSummary(
        tempo = when {
            pulse > .22f -> "步调利落，适合短句与顿挫"
            pulse > .09f -> "步调流动，句式可有轻微起伏"
            else -> "步调舒缓，适合长句与留白"
        },
        energy = when {
            perceived > .62f -> "情绪张力充沛"
            perceived > .30f -> "情绪张力温和"
            else -> "情绪克制、安静"
        },
        bass = when {
            bass > body * 1.15f -> "意象可厚重、沉稳"
            bass < body * .72f -> "意象可轻盈、克制"
            else -> "意象温润、平衡"
        },
        brightness = when {
            air > body * .9f -> "画面清朗、明亮"
            air < body * .35f -> "画面柔暗、圆润"
            else -> "画面明暗平衡"
        },
        pulse = when {
            pulse > .22f -> "句式顿挫鲜明"
            pulse > .09f -> "句式松紧适中"
            else -> "句式舒展，留白较多"
        },
        motion = motion,
    )
}
