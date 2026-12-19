package com.example.playback

import android.util.Log
import androidx.media3.common.C
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.ui.widgets.updater.WidgetUpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MusicPlaybackService : MediaSessionService() {
    private val TAG = "MusicPlaybackService"
    private var playbackController: PlaybackController? = null
    private val widgetUpdateScope = CoroutineScope(Dispatchers.Main.immediate + Job())

    companion object {
        var isServiceRunning = false
    }

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        Log.d(TAG, "MusicPlaybackService Created")
        val controller = PlaybackController(this)
        playbackController = controller

        // Observe playback state reactively for immediate widget updates on play/pause/track/mode changes,
        // and tick once per second only while actively playing to refresh progress and live lyrics.
        var tickerJob: Job? = null
        widgetUpdateScope.launch {
            var lastPlaying = false
            controller.state.collect { state ->
                val player = controller.player
                val isPlayingNow = player.isPlaying || state.isPlaying
                val snapshot = state.copy(
                    isPlaying = isPlayingNow,
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = player.duration
                        .takeIf { it != C.TIME_UNSET && it >= 0L }
                        ?: state.durationMs,
                    bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L)
                )
                WidgetUpdateManager.onPlaybackStateChanged(this@MusicPlaybackService, snapshot)

                if (isPlayingNow && !lastPlaying) {
                    tickerJob?.cancel()
                    tickerJob = widgetUpdateScope.launch {
                        while (isActive) {
                            delay(1_000L)
                            val current = playbackController ?: break
                            if (!current.player.isPlaying) break
                            val curState = current.state.value
                            val tickSnapshot = curState.copy(
                                isPlaying = true,
                                positionMs = current.player.currentPosition.coerceAtLeast(0L),
                                durationMs = current.player.duration
                                    .takeIf { it != C.TIME_UNSET && it >= 0L }
                                    ?: curState.durationMs,
                                bufferedPositionMs = current.player.bufferedPosition.coerceAtLeast(0L)
                            )
                            WidgetUpdateManager.onPlaybackStateChanged(this@MusicPlaybackService, tickSnapshot)
                        }
                    }
                } else if (!isPlayingNow && lastPlaying) {
                    tickerJob?.cancel()
                    tickerJob = null
                }
                lastPlaying = isPlayingNow
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return playbackController?.mediaSession
    }

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        playbackController?.persistStateNow()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        isServiceRunning = false
        widgetUpdateScope.cancel()
        playbackController?.persistStateNow()
        playbackController?.release()
        playbackController = null
        super.onDestroy()
        Log.d(TAG, "MusicPlaybackService Destroyed")
    }
}
