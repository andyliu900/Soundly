package com.ideacode.soundly_sdk.preset

import com.ideacode.soundly_sdk.api.model.audio.dsp.PresetOption
import com.ideacode.soundly_sdk.core.ai.decision.DefaultPresetDecisionEngine
import com.ideacode.soundly_sdk.core.audio.analyze.AudioFeatures
import com.ideacode.soundly_sdk.core.audio.denoise.NoiseSuppressorSessionFactory
import com.ideacode.soundly_sdk.core.audio.denoise.WienerNoiseSuppressorSession
import com.ideacode.soundly_sdk.core.audio.dsp.model.CompressorPreset
import com.ideacode.soundly_sdk.core.audio.dsp.model.DspPreset
import com.ideacode.soundly_sdk.core.audio.dsp.model.EqPreset
import com.ideacode.soundly_sdk.core.audio.dsp.model.LimiterPreset
import com.ideacode.soundly_sdk.core.audio.dsp.model.PeakingEqBand
import timber.log.Timber

internal class EnhancementProfile(
    val dsp: DspPreset,
    val noiseSuppressorFactory: NoiseSuppressorSessionFactory? = null
) {
    init {
        require(noiseSuppressorFactory == null || dsp.noiseReductionPreset == null) {
            "A dedicated suppressor must replace the legacy DSP noise gate"
        }
    }
}

internal object PresetFactory {
    private val decisionEngine by lazy { DefaultPresetDecisionEngine() }
    private val peakProtection = LimiterPreset(limit = 0.99f)

    private val clearSpeech = EnhancementProfile(
        dsp = DspPreset(
            eqPreset = EqPreset(
                peakingBands = listOf(
                    PeakingEqBand(frequencyHz = 250.0, gainDb = -1.5, q = 0.8),
                    PeakingEqBand(frequencyHz = 2_500.0, gainDb = 1.5, q = 0.9)
                )
            ),
            compressorPreset = CompressorPreset(threshold = 0.65f, ratio = 1.3f),
            limiterPreset = peakProtection
        ),
        noiseSuppressorFactory = WienerNoiseSuppressorSession.factory(minimumGain = 0.40)
    )

    private val naturalBalance = EnhancementProfile(
        dsp = DspPreset(
            compressorPreset = CompressorPreset(threshold = 0.65f, ratio = 1.2f),
            limiterPreset = peakProtection
        ),
        noiseSuppressorFactory = WienerNoiseSuppressorSession.factory(minimumGain = 0.60)
    )

    fun build(
        option: PresetOption,
        features: AudioFeatures?,
        rnnoiseFactory: NoiseSuppressorSessionFactory
    ): EnhancementProfile {
        Timber.i("buildPreset option_title: %s", option.title)

        return when (option) {
            PresetOption.RAW -> EnhancementProfile(DspPreset.raw())
            PresetOption.DEFAULT -> EnhancementProfile(
                dsp = DspPreset(limiterPreset = peakProtection),
                noiseSuppressorFactory = rnnoiseFactory
            )
            PresetOption.SPEECH_FOCUS -> clearSpeech
            PresetOption.NATURAL_SMOOTH -> naturalBalance
            PresetOption.VOICE_STABLE -> EnhancementProfile(DspPreset.voiceStable())
            PresetOption.PODCAST -> EnhancementProfile(DspPreset.podcastInterview())
            PresetOption.MEETING -> EnhancementProfile(DspPreset.meetingCall())
            PresetOption.MUSIC -> EnhancementProfile(DspPreset.musicNoise())
            PresetOption.AI -> {
                val selected = features?.let { decisionEngine.decide(it) } ?: DspPreset.ai()
                EnhancementProfile(selected.copy(noiseReductionPreset = null), rnnoiseFactory)
            }
        }
    }
}
