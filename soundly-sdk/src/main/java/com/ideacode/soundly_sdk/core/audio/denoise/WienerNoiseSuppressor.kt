package com.ideacode.soundly_sdk.core.audio.denoise

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Streaming Wiener filter. Channels share a gain curve to preserve their relative levels. */
internal class WienerNoiseSuppressorSession(
    sampleRate: Int,
    private val channels: Int,
    private val minimumGain: Double
) : NoiseSuppressorSession {
    init {
        require(sampleRate > 0 && channels > 0)
        require(minimumGain in 0.0..1.0)
    }

    // A 1,024-sample window at 44.1/48 kHz, with 50% overlap.
    private val windowSize = Integer.highestOneBit((sampleRate / 40).coerceIn(256, 4096))
    private val hop = windowSize / 2
    private val fft = Radix2Fft(windowSize)
    // The squared sine windows from the two overlapping frames sum to one.
    private val window = DoubleArray(windowSize) { sin(PI * (it + 0.5) / windowSize) }
    private val inputWindow = FloatArray(windowSize * channels)
    private val overlap = FloatArray(hop * channels)
    private val real = Array(channels) { DoubleArray(windowSize) }
    private val imaginary = Array(channels) { DoubleArray(windowSize) }
    private val power = DoubleArray(hop + 1)
    private val smoothedPower = DoubleArray(hop + 1)
    private val noisePower = DoubleArray(hop + 1)
    private val gains = DoubleArray(hop + 1) { 1.0 }

    private var bufferedFrames = hop // Leading zero padding centres the first real hop.
    private var priming = true
    private var noiseInitialized = false
    private var ended = false

    override fun process(input: FloatArray): FloatArray {
        check(!ended) { "Wiener session has ended" }
        require(input.size % channels == 0) { "PCM chunk does not contain complete frames" }

        val windows = (bufferedFrames - hop + input.size / channels) / hop
        val outputFrames = (windows - if (priming) 1 else 0).coerceAtLeast(0) * hop
        val output = FloatArray(outputFrames * channels)
        var read = 0
        var writtenFrames = 0
        while (read < input.size) {
            val samplesToCopy = minOf(input.size - read, (windowSize - bufferedFrames) * channels)
            input.copyInto(inputWindow, bufferedFrames * channels, read, read + samplesToCopy)
            bufferedFrames += samplesToCopy / channels
            read += samplesToCopy
            if (bufferedFrames == windowSize) {
                val emitFrames = if (priming) 0 else hop
                processWindow(output, writtenFrames, emitFrames, updateNoise = !priming)
                writtenFrames += emitFrames
                priming = false
            }
        }
        return output
    }

    override fun flush(): FloatArray {
        if (ended) return FloatArray(0)
        ended = true
        val pending = if (priming) bufferedFrames - hop else bufferedFrames
        val output = FloatArray(pending * channels)
        var writtenFrames = 0
        while (writtenFrames < pending) {
            inputWindow.fill(0f, bufferedFrames * channels)
            val emitFrames = if (priming) 0 else minOf(hop, pending - writtenFrames)
            processWindow(output, writtenFrames, emitFrames, updateNoise = false)
            writtenFrames += emitFrames
            priming = false
        }
        return output
    }

    override fun close() {
        ended = true
    }

    private fun processWindow(output: FloatArray, offsetFrames: Int, emitFrames: Int, updateNoise: Boolean) {
        power.fill(0.0)
        for (channel in 0 until channels) {
            val re = real[channel]
            val im = imaginary[channel]
            for (frame in 0 until windowSize) {
                re[frame] = inputWindow[frame * channels + channel] * window[frame]
            }
            im.fill(0.0)
            fft.transform(re, im, inverse = false)
            for (bin in power.indices) {
                power[bin] += (re[bin] * re[bin] + im[bin] * im[bin]) / channels
            }
        }

        if (updateNoise) updateGains()

        for (channel in 0 until channels) {
            val re = real[channel]
            val im = imaginary[channel]
            for (bin in 0 until windowSize) {
                val gain = gains[minOf(bin, windowSize - bin)]
                re[bin] *= gain
                im[bin] *= gain
            }
            fft.transform(re, im, inverse = true)
            for (frame in 0 until hop) {
                val index = frame * channels + channel
                if (frame < emitFrames) {
                    output[offsetFrames * channels + index] =
                        (overlap[index] + re[frame] * window[frame]).toFloat()
                }
                overlap[index] = (re[frame + hop] * window[frame + hop]).toFloat()
            }
        }

        inputWindow.copyInto(inputWindow, 0, hop * channels)
        bufferedFrames = hop
    }

    private fun updateGains() {
        for (bin in power.indices) {
            smoothedPower[bin] = if (noiseInitialized) {
                0.75 * smoothedPower[bin] + 0.25 * power[bin]
            } else {
                power[bin]
            }
        }
        for (bin in power.indices) {
            // Adjacent energy bounds the estimate so narrow peaks, including speech harmonics,
            // are less likely to be learnt as noise. No noise-only prefix is required.
            val nearbyPower = (smoothedPower[(bin - 2).coerceAtLeast(0)] +
                smoothedPower[(bin + 2).coerceAtMost(hop)]) * 0.5
            val candidate = minOf(smoothedPower[bin], 1.5 * nearbyPower)
            val previousNoise = noisePower[bin]
            noisePower[bin] = if (noiseInitialized) {
                val step = when {
                    candidate < previousNoise -> 0.14
                    candidate > 3.0 * previousNoise -> 0.02
                    else -> 0.06
                }
                previousNoise + step * (candidate - previousNoise)
            } else {
                0.30 * candidate
            }
            val gain = (1.0 - noisePower[bin] / smoothedPower[bin].coerceAtLeast(1e-12))
                .coerceIn(minimumGain, 1.0)
            gains[bin] += 0.25 * (gain - gains[bin])
        }
        noiseInitialized = true
    }

    companion object {
        fun factory(minimumGain: Double) = NoiseSuppressorSessionFactory { rate, channels ->
            WienerNoiseSuppressorSession(rate, channels, minimumGain)
        }
    }
}

/** In-place radix-2 FFT with twiddle factors and bit reversal computed once per session. */
private class Radix2Fft(private val size: Int) {
    private val inverseScale = 1.0 / size
    private val bits = Integer.numberOfTrailingZeros(size)
    private val reversed = IntArray(size) { Integer.reverse(it).ushr(Int.SIZE_BITS - bits) }
    private val cosine = DoubleArray(size / 2) { cos(2 * PI * it / size) }
    private val sine = DoubleArray(size / 2) { sin(2 * PI * it / size) }

    fun transform(real: DoubleArray, imaginary: DoubleArray, inverse: Boolean) {
        for (index in 0 until size) {
            val target = reversed[index]
            if (target > index) {
                val re = real[index]
                val im = imaginary[index]
                real[index] = real[target]
                imaginary[index] = imaginary[target]
                real[target] = re
                imaginary[target] = im
            }
        }

        var length = 2
        while (length <= size) {
            val half = length / 2
            val stride = size / length
            for (start in 0 until size step length) {
                for (offset in 0 until half) {
                    val even = start + offset
                    val odd = even + half
                    val angle = offset * stride
                    val cos = cosine[angle]
                    val sin = if (inverse) sine[angle] else -sine[angle]
                    val re = real[odd] * cos - imaginary[odd] * sin
                    val im = real[odd] * sin + imaginary[odd] * cos
                    real[odd] = real[even] - re
                    imaginary[odd] = imaginary[even] - im
                    real[even] += re
                    imaginary[even] += im
                }
            }
            length *= 2
        }
        if (inverse) {
            for (index in 0 until size) {
                real[index] *= inverseScale
                imaginary[index] *= inverseScale
            }
        }
    }
}
