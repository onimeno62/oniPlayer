package com.example.ui.player

/**
 * Pure, testable math for long-press Previous/Next accelerated seeking.
 */
object AcceleratedSeekMath {
    const val HOLD_THRESHOLD_MS = 350L
    const val TICK_INTERVAL_MS = 100L
    const val MAX_SPEED_MULTIPLIER = 32f

    /**
     * Progressive playback-speed multiplier while a transport button is held.
     * Starts gently and accelerates in predictable tiers up to [MAX_SPEED_MULTIPLIER].
     */
    fun speedMultiplierForHold(holdElapsedMs: Long): Float {
        val elapsed = holdElapsedMs.coerceAtLeast(0L)
        return when {
            elapsed < 1_000L -> 4f
            elapsed < 2_500L -> 8f
            elapsed < 4_500L -> 16f
            else -> MAX_SPEED_MULTIPLIER
        }
    }

    /**
     * Computes the signed seek delta (in milliseconds) for a single hold-seek tick.
     *
     * @param direction negative for rewind (Previous), positive for fast-forward (Next).
     */
    fun calculateSeekDeltaMs(
        holdElapsedMs: Long,
        tickIntervalMs: Long = TICK_INTERVAL_MS,
        direction: Int
    ): Long {
        if (direction == 0 || tickIntervalMs <= 0L) return 0L
        val sign = if (direction > 0) 1L else -1L
        val speed = speedMultiplierForHold(holdElapsedMs)
        return sign * (tickIntervalMs * speed).toLong()
    }

    /**
     * Clamps a target seek position safely inside `[0, durationMs]`.
     * When duration is unknown (`<= 0`), clamps to `>= 0`.
     */
    fun clampSeekPosition(currentMs: Long, deltaMs: Long, durationMs: Long): Long {
        val candidate = (currentMs.coerceAtLeast(0L) + deltaMs).coerceAtLeast(0L)
        return if (durationMs > 0L) candidate.coerceAtMost(durationMs) else candidate
    }
}
