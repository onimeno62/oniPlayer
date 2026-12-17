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
        playbackController = PlaybackController(this)

        // Feed the widget adapter directly from the service-owned playback source of truth.
        // The manager deduplicates structural changes and throttles progress/lyrics updates,
        // so this observer stays responsive without causing high-frequency AppWidget renders.
        widgetUpdateScope.launch {
            var lastFingerprint: String? = null
            while (isActive) {
                val controller = playbackController
                var isPlayingNow = false
                if (controller != null) {
                    val player = controller.player
                    val current = controller.state.value
                    isPlayingNow = player.isPlaying
                    val position = player.currentPosition.coerceAtLeast(0L)
                    val duration = player.duration
                        .takeIf { it != C.TIME_UNSET && it >= 0L }
                        ?: current.durationMs
                    val fingerprint = buildString {
                        append(current.currentSong?.id)
                        append('|').append(isPlayingNow)
                        append('|').append(position)
                        append('|').append(duration)
                        append('|').append(current.shuffleEnabled)
                        append('|').append(current.repeatMode.ordinal)
                        append('|').append(current.queue.size)
                        append('|').append(current.isPreparing)
                    }
                    if (isPlayingNow || fingerprint != lastFingerprint) {
                        lastFingerprint = fingerprint
                        val snapshot = current.copy(
                            isPlaying = isPlayingNow,
                            positionMs = position,
                            durationMs = duration,
                            bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L)
                        )
                        WidgetUpdateManager.onPlaybackStateChanged(this@MusicPlaybackService, snapshot)
                    }
                }
                delay(if (isPlayingNow) 250L else 500L)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return playbackController?.mediaSession
    }

    override fun onDestroy() {
        isServiceRunning = false
        widgetUpdateScope.cancel()
        playbackController?.release()
        playbackController = null
        super.onDestroy()
        Log.d(TAG, "MusicPlaybackService Destroyed")
    }
}
