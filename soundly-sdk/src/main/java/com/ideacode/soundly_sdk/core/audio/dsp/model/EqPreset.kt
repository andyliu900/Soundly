package com.ideacode.soundly_sdk.core.audio.dsp.model

/** Legacy gain multipliers or a cascade of parametric peaking bands. */
internal data class EqPreset(
    val lowGain: Float? = null,
    val midGain: Float? = null,
    val highGain: Float? = null,
    val peakingBands: List<PeakingEqBand> = emptyList()
) {
    init {
        require(peakingBands.isEmpty() || (lowGain == null && midGain == null && highGain == null))
    }
}

internal data class PeakingEqBand(
    val frequencyHz: Double,
    val gainDb: Double,
    val q: Double
) {
    init {
        require(frequencyHz.isFinite() && frequencyHz > 0.0)
        require(gainDb.isFinite())
        require(q.isFinite() && q > 0.0)
    }
}
