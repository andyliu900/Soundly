package com.ideacode.soundly_sdk.core.audio.dsp

import com.ideacode.soundly_sdk.api.model.audio.dsp.PresetOption
import com.ideacode.soundly_sdk.core.audio.denoise.NoiseSuppressorSessionFactory
import com.ideacode.soundly_sdk.core.audio.dsp.node.EqNode
import com.ideacode.soundly_sdk.preset.PresetFactory
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class PeakingEqTest {
    private val speechEq = requireNotNull(
        PresetFactory.build(
            option = PresetOption.SPEECH_FOCUS,
            features = null,
            rnnoiseFactory = NoiseSuppressorSessionFactory { _, _ -> error("Unexpected RNNoise") }
        ).dsp.eqPreset
    )

    @Test
    fun speechEqAppliesDifferentGainsAtEachBand() {
        for ((frequency, expectedGain) in listOf(250 to -1.5, 2_500 to 1.5, 12_000 to 0.0)) {
            val input = FloatArray(SAMPLE_RATE) {
                (0.2 * sin(2 * PI * frequency * it / SAMPLE_RATE)).toFloat()
            }
            val output = EqNode().apply { configure(speechEq) }.process(input, SAMPLE_RATE, 1)
            val steadyState = (SAMPLE_RATE / 2) until SAMPLE_RATE
            val inputEnergy = steadyState.sumOf { input[it].toDouble() * input[it] }
            val outputEnergy = steadyState.sumOf { output[it].toDouble() * output[it] }
            assertEquals("Gain at $frequency Hz", expectedGain, 10 * log10(outputEnergy / inputEnergy), 0.1)
        }
    }

    @Test
    fun speechEqPreservesStateAcrossChunksAndSeparatesChannels() {
        val input = FloatArray(10_000)
        input[0] = 1f
        val eq = EqNode().apply { configure(speechEq) }
        val firstChunk = eq.process(input.copyOfRange(0, 254), SAMPLE_RATE, 2)
        val secondChunk = eq.process(input.copyOfRange(254, input.size), SAMPLE_RATE, 2)
        eq.configure(speechEq)
        val continuous = eq.process(input, SAMPLE_RATE, 2)

        assertArrayEquals(continuous, firstChunk + secondChunk, 0f)
        for (index in 1 until continuous.size step 2) assertEquals(0f, continuous[index], 0f)
    }

    private companion object {
        const val SAMPLE_RATE = 48_000
    }
}
