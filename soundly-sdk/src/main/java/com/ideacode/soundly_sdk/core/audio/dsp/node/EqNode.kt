package com.ideacode.soundly_sdk.core.audio.dsp.node

import com.ideacode.soundly_sdk.core.audio.dsp.model.EqPreset
import com.ideacode.soundly_sdk.core.audio.dsp.model.PeakingEqBand
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

internal class EqNode : DspNodeInterface<EqPreset> {

    private var preset: EqPreset? = null
    private var filterSampleRate = 0
    private var filterChannels = 0
    private var filters = emptyList<PeakingBiquad>()

    override fun configure(preset: EqPreset?) {
        this.preset = preset
        filterSampleRate = 0
        filterChannels = 0
        filters = emptyList()
    }

    override fun process(input: FloatArray, sampleRate: Int, channels: Int): FloatArray {
        val p = preset ?: return input

        if (p.peakingBands.isNotEmpty()) {
            require(sampleRate > 0 && channels > 0 && input.size % channels == 0)
            if (filterSampleRate != sampleRate || filterChannels != channels) {
                filters = p.peakingBands
                    .filter { it.frequencyHz < sampleRate / 2.0 && it.gainDb != 0.0 }
                    .map { PeakingBiquad(it, sampleRate, channels) }
                filterSampleRate = sampleRate
                filterChannels = channels
            }
            if (filters.isEmpty()) return input

            return FloatArray(input.size) { index ->
                val channel = index % channels
                var sample = input[index].toDouble()
                for (bandIndex in filters.indices) {
                    sample = filters[bandIndex].process(sample, channel)
                }
                sample.toFloat()
            }
        }

        val low = p.lowGain ?: 1.0f
        val mid = p.midGain ?: 1.05f
        val high = p.highGain ?: 1.0f

        val gain = (low + mid + high) / 3f

        return FloatArray(input.size) {
            (input[it] * gain).coerceIn(-1f, 1f)
        }
    }
}

/** Peaking biquad in transposed direct form II, with independent channel state. */
private class PeakingBiquad(band: PeakingEqBand, sampleRate: Int, channels: Int) {
    private val amplitude = 10.0.pow(band.gainDb / 40.0)
    private val omega = 2.0 * PI * band.frequencyHz / sampleRate
    private val alpha = sin(omega) / (2.0 * band.q)
    private val a0 = 1.0 + alpha / amplitude
    private val b0 = (1.0 + alpha * amplitude) / a0
    private val b1 = -2.0 * cos(omega) / a0
    private val b2 = (1.0 - alpha * amplitude) / a0
    private val a1 = b1
    private val a2 = (1.0 - alpha / amplitude) / a0
    private val firstDelay = DoubleArray(channels)
    private val secondDelay = DoubleArray(channels)

    fun process(input: Double, channel: Int): Double {
        val output = b0 * input + firstDelay[channel]
        firstDelay[channel] = b1 * input - a1 * output + secondDelay[channel]
        secondDelay[channel] = b2 * input - a2 * output
        return output
    }
}
