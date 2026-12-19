package com.example.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure audio transition and playback control math shared by PlaybackController and unit tests.
 */
enum class CrossfadeCurve(val id: Int, val label: String) {
    LINEAR(0, "Linear"),
    EQUAL_POWER(1, "Equal power"),
    SLOW_FADE(2, "Slow fade"),
    FAST_CUT(3, "Fast cut");

    /**
     * Gain for the outgoing track as remaining time fraction goes from 1f (start of fade) to 0f (end).
     */
    fun fadeOutGain(remainingFraction: Float): Float {
        val x = remainingFraction.coerceIn(0f, 1f)
        return when (this) {
            LINEAR -> x
            EQUAL_POWER -> sin(x * (PI / 2.0)).toFloat()
            SLOW_FADE -> x * x
            FAST_CUT -> (1f - (1f - x).pow(3))
        }.coerceIn(0f, 1f)
    }

    /**
     * Gain for the incoming track as elapsed time fraction goes from 0f (start of fade) to 1f (end).
     */
    fun fadeInGain(elapsedFraction: Float): Float {
        val x = elapsedFraction.coerceIn(0f, 1f)
        return when (this) {
            LINEAR -> x
            EQUAL_POWER -> sin(x * (PI / 2.0)).toFloat()
            SLOW_FADE -> x * x
            FAST_CUT -> (1f - (1f - x).pow(3))
        }.coerceIn(0f, 1f)
    }

    companion object {
        fun fromId(id: Int): CrossfadeCurve = entries.firstOrNull { it.id == id } ?: EQUAL_POWER
    }
}

enum class SleepTimerMode {
    DURATION,
    END_OF_TRACK,
    FINISH_QUEUE
}

enum class AudioOutputRoute(val label: String) {
    SPEAKER("Speaker"),
    WIRED("Wired"),
    BLUETOOTH("Bluetooth")
}

data class AbLoopState(
    val startMs: Long? = null,
    val endMs: Long? = null,
    val enabled: Boolean = false
) {
    val isArmedWithStartOnly: Boolean get() = startMs != null && endMs == null

    /**
     * Advances A-B loop state on a single tap:
     * - Idle -> sets A = positionMs
     * - A set -> sets B = positionMs (swaps if B < A) and enables looping (min 500ms span)
     * - Enabled -> clears loop back to idle
     */
    fun nextOnTap(positionMs: Long, durationMs: Long): AbLoopState {
        val safePos = if (durationMs > 0L) positionMs.coerceIn(0L, durationMs) else positionMs.coerceAtLeast(0L)
        return when {
            enabled && startMs != null && endMs != null -> AbLoopState()
            startMs == null -> AbLoopState(startMs = safePos, endMs = null, enabled = false)
            else -> {
                val a = minOf(startMs, safePos)
                val b = maxOf(startMs, safePos)
                val adjustedB = if (b - a < MIN_LOOP_SPAN_MS) {
                    val target = a + MIN_LOOP_SPAN_MS
                    if (durationMs > 0L) target.coerceAtMost(durationMs) else target
                } else {
                    b
                }
                if (adjustedB <= a) {
                    AbLoopState()
                } else {
                    AbLoopState(startMs = a, endMs = adjustedB, enabled = true)
                }
            }
        }
    }

    fun shouldWrap(positionMs: Long): Boolean {
        val a = startMs ?: return false
        val b = endMs ?: return false
        return enabled && b > a && positionMs >= b
    }

    companion object {
        const val MIN_LOOP_SPAN_MS = 500L
    }
}

object AudioTransitionMath {
    /**
     * Maps stereo balance in [-1f (full left), 0f (center), +1f (full right)] to (leftGain, rightGain).
     * Uses constant-attenuation balance so the opposite channel is never amplified beyond 1f.
     */
    fun stereoBalanceGains(balance: Float): Pair<Float, Float> {
        val b = balance.coerceIn(-1f, 1f)
        if (abs(b) < 0.005f) return 1f to 1f
        val left = if (b > 0f) (1f - b).coerceIn(0f, 1f) else 1f
        val right = if (b < 0f) (1f + b).coerceIn(0f, 1f) else 1f
        return left to right
    }

    /**
     * Computes a gentle target loudness multiplier for ReplayGain modes when embedded RG tags
     * are unavailable: keeps Track/Album playback softly leveled based on file format headroom
     * without ever pushing gain above 1.0f (preventing digital clipping).
     */
    fun replayGainMultiplier(mode: Int, format: String?, bitrate: Int): Float {
        if (mode == 0) return 1f
        val normalized = format.orEmpty().trim().uppercase()
        val isLossless = normalized in setOf("FLAC", "WAV", "ALAC", "APE", "DSD", "DSF", "DFF", "AIFF")
        return when (mode) {
            1 -> when {
                isLossless -> 0.92f
                bitrate >= 256 -> 0.88f
                else -> 0.94f
            }
            2 -> if (isLossless) 0.95f else 0.91f
            else -> 1f
        }
    }

    /**
     * Converts an embedded ReplayGain tag value (in dB) plus optional preamp (in dB) into a
     * safe linear gain multiplier clamped against [peak] to prevent digital clipping.
     */
    fun replayGainDbToMultiplier(gainDb: Float, preampDb: Float = 0f, peak: Float = 1f): Float {
        if (!gainDb.isFinite() || !preampDb.isFinite()) return 1f
        val linear = 10.0.pow(((gainDb + preampDb).coerceIn(-24f, 12f)) / 20.0).toFloat()
        val safePeak = if (peak.isFinite() && peak > 0f) peak else 1f
        val peakCap = (1f / safePeak).coerceIn(0.1f, 2f)
        return minOf(linear, peakCap).coerceIn(0.05f, 1f)
    }
}
