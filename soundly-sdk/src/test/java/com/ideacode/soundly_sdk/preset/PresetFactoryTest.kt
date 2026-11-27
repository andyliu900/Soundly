package com.ideacode.soundly_sdk.preset

import com.ideacode.soundly_sdk.api.model.audio.dsp.PresetOption
import com.ideacode.soundly_sdk.core.audio.analyze.AudioFeatures
import com.ideacode.soundly_sdk.core.audio.denoise.NoiseSuppressorSessionFactory
import com.ideacode.soundly_sdk.core.audio.dsp.model.DspPreset
import com.ideacode.soundly_sdk.core.audio.dsp.model.LimiterPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PresetFactoryTest {
    private val rnnoiseFactory = NoiseSuppressorSessionFactory { _, _ ->
        error("Selecting a preset must not open a session")
    }

    @Test
    fun autoRetainsLegacyFeatureDrivenDsp() {
        val features = AudioFeatures(
            rms = 0.12f,
            spectralFlatness = 0.55f,
            zeroCrossingRate = 0.08f,
            speechConfidence = 0.5f,
            isValid = true
        )
        for ((input, expected) in listOf(
            null to DspPreset.default(),
            features to DspPreset.naturalSmooth(),
            features.copy(speechConfidence = 0.9f) to DspPreset.voiceStable()
        )) {
            val profile = PresetFactory.build(PresetOption.AI, input, rnnoiseFactory)
            assertSame(rnnoiseFactory, profile.noiseSuppressorFactory)
            assertEquals(expected.copy(noiseReductionPreset = null), profile.dsp)
        }
    }

    @Test
    fun noiseReductionUsesRnnoiseAndOnlyPeakProtection() {
        val profile = PresetFactory.build(PresetOption.DEFAULT, features = null, rnnoiseFactory)
        assertSame(rnnoiseFactory, profile.noiseSuppressorFactory)
        assertEquals(DspPreset(limiterPreset = LimiterPreset(limit = 0.99f)), profile.dsp)

        val podcast = PresetFactory.build(PresetOption.PODCAST, features = null, rnnoiseFactory)
        assertNull(podcast.noiseSuppressorFactory)
        assertEquals(DspPreset.podcastInterview(), podcast.dsp)
    }
}
