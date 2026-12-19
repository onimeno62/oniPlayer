package com.example.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkEffectConfigTest {

    @Test
    fun fromLevel_mapsKnownValuesAndDefaultsUnknownToSubtle() {
        assertEquals(ArtworkEffectIntensity.OFF, ArtworkEffectIntensity.fromLevel(0))
        assertEquals(ArtworkEffectIntensity.SUBTLE, ArtworkEffectIntensity.fromLevel(1))
        assertEquals(ArtworkEffectIntensity.ENHANCED, ArtworkEffectIntensity.fromLevel(2))
        assertEquals(ArtworkEffectIntensity.SUBTLE, ArtworkEffectIntensity.fromLevel(99))
    }

    @Test
    fun offIntensity_disablesAllEffects() {
        val params = ArtworkEffectConfig.resolve(intensityLevel = 0, isPlaying = true, reduceMotion = false)
        assertFalse(params.breathingEnabled)
        assertEquals(1.0f, params.breathTargetScale, 0.0001f)
        assertEquals(0f, params.ambientGlowTopAlpha, 0.0001f)
        assertEquals(0f, params.ambientGlowMidAlpha, 0.0001f)
        assertEquals(0f, params.parallaxMaxPx, 0.0001f)
        assertEquals(0, params.crossfadeDurationMs)
    }

    @Test
    fun subtleAndEnhanced_enableMotionAndStrongerGlowWhenPlaying() {
        val subtle = ArtworkEffectConfig.resolve(intensityLevel = 1, isPlaying = true, reduceMotion = false)
        val enhanced = ArtworkEffectConfig.resolve(intensityLevel = 2, isPlaying = true, reduceMotion = false)

        assertTrue(subtle.breathingEnabled)
        assertTrue(enhanced.breathingEnabled)
        assertTrue(enhanced.breathTargetScale > subtle.breathTargetScale)
        assertTrue(enhanced.ambientGlowMidAlpha > subtle.ambientGlowMidAlpha)
        assertTrue(enhanced.parallaxMaxPx > subtle.parallaxMaxPx)
        assertTrue(subtle.crossfadeDurationMs > 0)
        assertTrue(enhanced.crossfadeDurationMs >= subtle.crossfadeDurationMs)
    }

    @Test
    fun reduceMotion_disablesBreathingParallaxAndCrossfade() {
        val params = ArtworkEffectConfig.resolve(intensityLevel = 2, isPlaying = true, reduceMotion = true)
        assertFalse(params.breathingEnabled)
        assertEquals(1.0f, params.breathTargetScale, 0.0001f)
        assertEquals(0f, params.parallaxMaxPx, 0.0001f)
        assertEquals(0, params.crossfadeDurationMs)
        assertTrue(params.ambientGlowMidAlpha > 0f)
    }

    @Test
    fun pausedState_settlesMotionWhileKeepingStaticAmbientGlow() {
        val params = ArtworkEffectConfig.resolve(intensityLevel = 1, isPlaying = false, reduceMotion = false)
        assertFalse(params.breathingEnabled)
        assertEquals(1.0f, params.breathTargetScale, 0.0001f)
        assertEquals(0f, params.parallaxMaxPx, 0.0001f)
        assertTrue(params.ambientGlowMidAlpha > 0f)
    }
}
