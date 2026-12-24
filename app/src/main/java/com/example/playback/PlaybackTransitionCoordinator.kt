package com.example.playback

import androidx.media3.common.C
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coordinates time-based playback transitions (crossfade fade-out/fade-in and A-B loop wrap)
 * without owning playback state itself.
 */
internal class PlaybackTransitionCoordinator(
    private val scope: CoroutineScope,
    private val isReleased: () -> Boolean,
    private val isPlaying: () -> Boolean,
    private val currentPositionMs: () -> Long,
    private val durationMs: () -> Long,
    private val hasNextMediaItem: () -> Boolean,
    private val seekTo: (Long) -> Unit,
    private val isGaplessEnabled: () -> Boolean,
    private val hasDelay: () -> Boolean,
    private val crossfadeCurveId: () -> Int,
    private val onVolumeChanged: (crossfadeGain: Float) -> Unit
) {
    var crossfadeEnabled: Boolean = false
        private set
    var crossfadeDurationMs: Long = 0L
        private set
    var crossfadeAtBoundary: Boolean = false
    var crossfadeGain: Float = 1f
        private set
    var abLoopState: AbLoopState = AbLoopState()
        private set

    private var crossfadeJob: Job? = null
    private var crossfadeWatcherJob: Job? = null
    private var abLoopWatcherJob: Job? = null

    fun setCrossfadeEnabled(enabled: Boolean) {
        if (isReleased()) return
        crossfadeEnabled = enabled
        if (!enabled) resetCrossfade()
        syncCrossfadeWatcher()
    }

    fun setCrossfadeDurationSeconds(seconds: Int) {
        if (isReleased()) return
        crossfadeDurationMs = seconds.coerceIn(0, 30) * 1000L
        if (crossfadeDurationMs == 0L) resetCrossfade()
        syncCrossfadeWatcher()
    }

    fun resetCrossfade() {
        crossfadeJob?.cancel()
        crossfadeJob = null
        crossfadeAtBoundary = false
        crossfadeGain = 1f
        onVolumeChanged(crossfadeGain)
    }

    fun cancelFadeJob() {
        crossfadeJob?.cancel()
        crossfadeJob = null
    }

    fun syncCrossfadeWatcher() {
        val shouldWatch = !isReleased() && crossfadeEnabled && crossfadeDurationMs > 0L && isGaplessEnabled() && isPlaying()
        if (shouldWatch) {
            if (crossfadeWatcherJob?.isActive == true) return
            crossfadeWatcherJob = scope.launch {
                while (isActive && !isReleased() && crossfadeEnabled && crossfadeDurationMs > 0L && isGaplessEnabled() && isPlaying()) {
                    updateCrossfadeVolume()
                    delay(50L)
                }
            }
        } else {
            crossfadeWatcherJob?.cancel()
            crossfadeWatcherJob = null
        }
    }

    private fun updateCrossfadeVolume() {
        if (!crossfadeEnabled || crossfadeDurationMs <= 0L || !isGaplessEnabled() || !isPlaying() || (hasDelay() && crossfadeAtBoundary)) return
        val duration = durationMs()
        if (duration <= 0L || duration == C.TIME_UNSET || !hasNextMediaItem()) return
        val remaining = duration - currentPositionMs()
        if (remaining in 1L..crossfadeDurationMs) {
            val curve = CrossfadeCurve.fromId(crossfadeCurveId())
            crossfadeGain = curve.fadeOutGain(remaining.toFloat() / crossfadeDurationMs.toFloat())
            onVolumeChanged(crossfadeGain)
        }
    }

    fun startFadeIn() {
        crossfadeJob?.cancel()
        if (!crossfadeEnabled || crossfadeDurationMs <= 0L || !isGaplessEnabled()) {
            crossfadeAtBoundary = false
            crossfadeGain = 1f
            onVolumeChanged(crossfadeGain)
            return
        }
        val duration = crossfadeDurationMs
        val curve = CrossfadeCurve.fromId(crossfadeCurveId())
        crossfadeJob = scope.launch {
            val startedAt = System.currentTimeMillis()
            while (isActive && !isReleased() && isPlaying()) {
                val progress = ((System.currentTimeMillis() - startedAt).toFloat() / duration).coerceIn(0f, 1f)
                crossfadeGain = curve.fadeInGain(progress)
                onVolumeChanged(crossfadeGain)
                if (progress >= 1f) break
                delay(40L)
            }
            if (!isReleased()) {
                crossfadeGain = 1f
                onVolumeChanged(crossfadeGain)
                crossfadeAtBoundary = false
            }
        }
    }

    fun setAbLoop(startMs: Long?, endMs: Long?, enabled: Boolean) {
        if (isReleased()) return
        abLoopState = AbLoopState(startMs = startMs, endMs = endMs, enabled = enabled)
        syncAbLoopWatcher()
    }

    fun syncAbLoopWatcher() {
        val shouldWatch = !isReleased() && abLoopState.enabled && abLoopState.startMs != null && abLoopState.endMs != null && isPlaying()
        if (shouldWatch) {
            if (abLoopWatcherJob?.isActive == true) return
            abLoopWatcherJob = scope.launch {
                while (isActive && !isReleased() && abLoopState.enabled && isPlaying()) {
                    if (abLoopState.shouldWrap(currentPositionMs())) {
                        seekTo(abLoopState.startMs ?: 0L)
                    }
                    delay(80L)
                }
            }
        } else {
            abLoopWatcherJob?.cancel()
            abLoopWatcherJob = null
        }
    }

    fun cancelAll() {
        crossfadeJob?.cancel()
        crossfadeJob = null
        crossfadeWatcherJob?.cancel()
        crossfadeWatcherJob = null
        abLoopWatcherJob?.cancel()
        abLoopWatcherJob = null
    }
}
