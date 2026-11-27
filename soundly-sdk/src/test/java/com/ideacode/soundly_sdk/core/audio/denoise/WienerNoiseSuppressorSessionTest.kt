package com.ideacode.soundly_sdk.core.audio.denoise

import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WienerNoiseSuppressorSessionTest {
    @Test
    fun overlapAddReconstructsUnityGainAtWindowBoundaries() {
        for (frames in listOf(0, 1, 511, 512, 513, 1024, 1541)) {
            val random = Random(frames)
            val input = FloatArray(frames * 2) { random.nextFloat() - 0.5f }
            WienerNoiseSuppressorSession(SAMPLE_RATE, channels = 2, minimumGain = 1.0).use {
                val output = it.process(input) + it.flush()
                assertArrayEquals("Input length: $frames frames", input, output, 1e-7f)
                assertEquals(0, it.flush().size)
            }
        }
    }

    @Test
    fun irregularChunksMatchSingleChunkAndPreserveStereoBalance() {
        val random = Random(17)
        val input = FloatArray(10_127 * 2)
        for (frame in 0 until input.size / 2) {
            input[frame * 2] = random.nextFloat() - 0.5f
            input[frame * 2 + 1] = input[frame * 2] * -0.5f
        }
        val factory = WienerNoiseSuppressorSession.factory(minimumGain = 0.40)
        val reference = factory.create(SAMPLE_RATE, 2).use {
            it.process(input) + it.flush()
        }
        val actual = FloatArray(input.size)
        factory.create(SAMPLE_RATE, 2).use { session ->
            var read = 0
            var written = 0
            while (read < input.size) {
                val end = minOf(input.size, read + random.nextInt(1, 1500) * 2)
                val output = session.process(input.copyOfRange(read, end))
                output.copyInto(actual, written)
                read = end
                written += output.size
            }
            val tail = session.flush()
            tail.copyInto(actual, written)
            assertEquals(input.size, written + tail.size)
        }
        assertArrayEquals(reference, actual, 0f)
        for (frame in 0 until actual.size / 2) {
            assertEquals(actual[frame * 2] * -0.5f, actual[frame * 2 + 1], 1e-7f)
        }
    }

    @Test
    fun suppressesStableBroadbandNoiseWhilePreservingStrongNarrowbandSignal() {
        val random = Random(29)
        val tone = FloatArray(2 * SAMPLE_RATE) {
            sin(2 * PI * 1500 * it / SAMPLE_RATE).toFloat()
        }
        val input = FloatArray(tone.size) {
            0.15f * tone[it] + 0.09f * (random.nextFloat() - 0.5f)
        }
        val output = WienerNoiseSuppressorSession(SAMPLE_RATE, channels = 1, minimumGain = 0.40).use {
            it.process(input) + it.flush()
        }
        assertEquals(input.size, output.size)
        assertTrue(output.all(Float::isFinite))

        val steadyState = SAMPLE_RATE until tone.size - 1024
        val toneEnergy = steadyState.sumOf { tone[it].toDouble() * tone[it] }
        val inputTone = steadyState.sumOf { input[it].toDouble() * tone[it] } / toneEnergy
        val outputTone = steadyState.sumOf { output[it].toDouble() * tone[it] } / toneEnergy
        val inputNoise = residualRms(input, tone, inputTone, steadyState)
        val outputNoise = residualRms(output, tone, outputTone, steadyState)
        val noiseRatio = outputNoise / inputNoise
        val toneRatio = outputTone / inputTone
        assertTrue("Residual noise RMS ratio: $noiseRatio", noiseRatio in 0.39..0.75)
        assertTrue("Tone amplitude ratio: $toneRatio", toneRatio in 0.85..1.05)

        val gentleOutput = WienerNoiseSuppressorSession(SAMPLE_RATE, channels = 1, minimumGain = 0.60).use {
            it.process(input) + it.flush()
        }
        val gentleTone = steadyState.sumOf { gentleOutput[it].toDouble() * tone[it] } / toneEnergy
        val gentleNoise = residualRms(gentleOutput, tone, gentleTone, steadyState)
        val gentleNoiseRatio = gentleNoise / inputNoise
        assertTrue(
            "Natural balance residual noise ratio: $gentleNoiseRatio",
            gentleNoiseRatio in (noiseRatio + 0.10)..0.85
        )
    }

    private fun residualRms(
        samples: FloatArray,
        tone: FloatArray,
        amplitude: Double,
        frames: IntRange
    ): Double = sqrt(frames.sumOf {
        val residual = samples[it] - amplitude * tone[it]
        residual * residual
    } / (frames.last - frames.first + 1))

    private companion object {
        const val SAMPLE_RATE = 48_000
    }
}
