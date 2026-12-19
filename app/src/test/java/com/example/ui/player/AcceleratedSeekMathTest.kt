package com.example.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AcceleratedSeekMathTest {

    @Test
    fun speedMultiplier_acceleratesAcrossHoldDurationAndCapsAtMax() {
        assertEquals(4f, AcceleratedSeekMath.speedMultiplierForHold(0L), 0.001f)
        assertEquals(4f, AcceleratedSeekMath.speedMultiplierForHold(999L), 0.001f)
        assertEquals(8f, AcceleratedSeekMath.speedMultiplierForHold(1_000L), 0.001f)
        assertEquals(16f, AcceleratedSeekMath.speedMultiplierForHold(2_500L), 0.001f)
        assertEquals(32f, AcceleratedSeekMath.speedMultiplierForHold(4_500L), 0.001f)
        assertEquals(
            AcceleratedSeekMath.MAX_SPEED_MULTIPLIER,
            AcceleratedSeekMath.speedMultiplierForHold(60_000L),
            0.001f
        )
    }

    @Test
    fun calculateSeekDelta_respectsDirectionAndSpeed() {
        val rewind = AcceleratedSeekMath.calculateSeekDeltaMs(
            holdElapsedMs = 0L,
            tickIntervalMs = 100L,
            direction = -1
        )
        val forward = AcceleratedSeekMath.calculateSeekDeltaMs(
            holdElapsedMs = 1_500L,
            tickIntervalMs = 100L,
            direction = 1
        )
        val neutral = AcceleratedSeekMath.calculateSeekDeltaMs(
            holdElapsedMs = 1_500L,
            tickIntervalMs = 100L,
            direction = 0
        )

        assertEquals(-400L, rewind)
        assertEquals(800L, forward)
        assertEquals(0L, neutral)
        assertTrue(forward > kotlin.math.abs(rewind))
    }

    @Test
    fun clampSeekPosition_clampsSafelyWithinTrackBounds() {
        assertEquals(0L, AcceleratedSeekMath.clampSeekPosition(500L, -2_000L, 180_000L))
        assertEquals(180_000L, AcceleratedSeekMath.clampSeekPosition(179_000L, 5_000L, 180_000L))
        assertEquals(95_000L, AcceleratedSeekMath.clampSeekPosition(90_000L, 5_000L, 180_000L))
        assertEquals(0L, AcceleratedSeekMath.clampSeekPosition(500L, -5_000L, 0L))
        assertEquals(5_500L, AcceleratedSeekMath.clampSeekPosition(500L, 5_000L, 0L))
    }
}
