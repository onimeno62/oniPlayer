package com.example.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioTransitionMathTest {
    @Test
    fun crossfadeCurvesRespectEndpoints() {
        CrossfadeCurve.entries.forEach { curve ->
            assertEquals(0f, curve.fadeInGain(0f), 0.001f)
            assertEquals(1f, curve.fadeInGain(1f), 0.001f)
            assertEquals(0f, curve.fadeOutGain(0f), 0.001f)
            assertEquals(1f, curve.fadeOutGain(1f), 0.001f)
        }
    }

    @Test
    fun equalPowerMidpointExceedsLinear() {
        val midEq = CrossfadeCurve.EQUAL_POWER.fadeOutGain(0.5f)
        val midLin = CrossfadeCurve.LINEAR.fadeOutGain(0.5f)
        assertTrue(midEq > midLin)
    }

    @Test
    fun stereoBalanceAttenuatesOppositeChannelWithoutBoosting() {
        val (lc, rc) = AudioTransitionMath.stereoBalanceGains(0f)
        assertEquals(1f, lc, 0.001f)
        assertEquals(1f, rc, 0.001f)

        val (ll, rl) = AudioTransitionMath.stereoBalanceGains(-0.5f)
        assertEquals(1f, ll, 0.001f)
        assertEquals(0.5f, rl, 0.001f)

        val (lr, rr) = AudioTransitionMath.stereoBalanceGains(1f)
        assertEquals(0f, lr, 0.001f)
        assertEquals(1f, rr, 0.001f)
    }

    @Test
    fun replayGainNeverExceedsUnity() {
        assertEquals(1f, AudioTransitionMath.replayGainMultiplier(0, "FLAC", 1411), 0.001f)
        assertTrue(AudioTransitionMath.replayGainMultiplier(1, "FLAC", 1411) <= 1f)
        assertTrue(AudioTransitionMath.replayGainMultiplier(1, "MP3", 320) <= 1f)
        assertTrue(AudioTransitionMath.replayGainMultiplier(2, "AAC", 256) <= 1f)
    }

    @Test
    fun abLoopCycleSetsSwapsAndClears() {
        val s0 = AbLoopState()
        val s1 = s0.nextOnTap(positionMs = 30_000L, durationMs = 120_000L)
        assertEquals(30_000L, s1.startMs)
        assertNull(s1.endMs)
        assertFalse(s1.enabled)

        // Setting B before A swaps cleanly
        val s2 = s1.nextOnTap(positionMs = 10_000L, durationMs = 120_000L)
        assertEquals(10_000L, s2.startMs)
        assertEquals(30_000L, s2.endMs)
        assertTrue(s2.enabled)
        assertFalse(s2.shouldWrap(29_999L))
        assertTrue(s2.shouldWrap(30_000L))

        val s3 = s2.nextOnTap(positionMs = 15_000L, durationMs = 120_000L)
        assertNull(s3.startMs)
        assertNull(s3.endMs)
        assertFalse(s3.enabled)
    }
}
