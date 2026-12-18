package com.example.ui.widgets.core

import com.example.playback.RepeatMode

/** Lightweight upcoming-track entry persisted in Glance state for the Compact Queue widget. */
data class OniWidgetQueueItem(
    val songId: String,
    val title: String,
    val artist: String,
    val isCurrent: Boolean = false
)

/**
 * Read-only, immutable widget playback state tailored for widget rendering.
 * Does not depend on ViewModels or ExoPlayer directly.
 */
data class OniWidgetPlaybackState(
    val songId: String? = null,
    val title: String = "No track playing",
    val artist: String = "oniPlayer",
    val album: String = "",
    val albumArtworkUri: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isShuffle: Boolean = false,
    val isRepeat: Boolean = false,
    val repeatMode: RepeatMode = if (isRepeat) RepeatMode.ONE else RepeatMode.ALL,
    val isFavorite: Boolean = false,
    val delayCountdownSeconds: Int? = null,
    val activeLyric: String? = null,
    val previousLyric: String? = null,
    val nextLyric: String? = null,
    val hasLyrics: Boolean = false,
    val queuePreview: List<OniWidgetQueueItem> = emptyList()
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val isBlank: Boolean
        get() = songId == null

    val isRepeatActive: Boolean
        get() = repeatMode == RepeatMode.ONE || repeatMode == RepeatMode.ALL

    val isDelayActive: Boolean
        get() = (delayCountdownSeconds ?: 0) > 0
}
