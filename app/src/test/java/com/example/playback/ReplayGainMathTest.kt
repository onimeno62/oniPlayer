package com.example.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayGainMathTest {

    @Test
    fun negativeGainAttenuatesProperly() {
        val m = AudioTransitionMath.replayGainDbToMultiplier(gainDb = -6f, preampDb = 0f, peak = 1f)
        assertEquals(0.501f, m, 0.01f)
    }

    @Test
    fun positiveGainIsCappedToPreventClipping() {
        val m = AudioTransitionMath.replayGainDbToMultiplier(gainDb = 6f, preampDb = 3f, peak = 1.0f)
        assertTrue(m <= 1f)
        assertEquals(1f, m, 0.001f)
    }

    @Test
    fun highPeakLimitsGainBelowUnity() {
        val m = AudioTransitionMath.replayGainDbToMultiplier(gainDb = 0f, preampDb = 0f, peak = 1.25f)
        assertEquals(0.8f, m, 0.005f)
    }

    @Test
    fun nonFiniteInputsFallbackToUnity() {
        assertEquals(1f, AudioTransitionMath.replayGainDbToMultiplier(Float.NaN), 0.0001f)
        assertEquals(1f, AudioTransitionMath.replayGainDbToMultiplier(Float.POSITIVE_INFINITY), 0.0001f)
    }
}
