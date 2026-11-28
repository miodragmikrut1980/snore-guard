package rs.snoreguard.mvp

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveSnoreProfileTest {
    private val snore = floatArrayOf(0.5f, 0.1f, 0.0f)
    private val noise = floatArrayOf(0.2f, 0.8f, 0.0f)
    private fun example(v: FloatArray, yes: Boolean) = AdaptiveSnoreProfile.Example(v.copyOf(), yes)

    @Test fun emptyOrSingleLabelDoesNotChangeThreshold() {
        assertEquals(0.2f, AdaptiveSnoreProfile(emptyList()).threshold(noise, 0.2f), 0.001f)
        assertEquals(0.2f, AdaptiveSnoreProfile(listOf(example(noise,false))).threshold(noise, 0.2f), 0.001f)
    }
    @Test fun matchingFalseAlarmsRaiseThresholdOnlyLocally() {
        val profile = AdaptiveSnoreProfile(listOf(example(noise,false),example(noise,false)))
        assertEquals(0.32f, profile.threshold(noise, 0.2f), 0.001f)
        assertEquals(0.2f, profile.threshold(snore, 0.2f), 0.001f)
    }
    @Test fun matchingPositiveExamplesLowerThresholdConservatively() {
        val profile = AdaptiveSnoreProfile(listOf(example(snore,true),example(snore,true)))
        assertEquals(0.16f, profile.threshold(snore, 0.2f), 0.001f)
    }
    @Test fun conflictingAndSilentEvidenceDoesNotChangeThreshold() {
        val profile = AdaptiveSnoreProfile(listOf(example(snore,true),example(snore,true),example(snore,false),example(snore,false)))
        assertEquals(0.2f, profile.threshold(snore, 0.2f), 0.001f)
        assertEquals(0.2f, profile.threshold(FloatArray(3), 0.2f), 0.001f)
    }
}
