package com.example.playback

import android.os.Bundle

/**
 * Pure serializer converting the authoritative [PlaybackSnapshot] into the
 * `STATE_CHANGED` custom-command [Bundle] consumed by [PlaybackControllerClient].
 */
internal object PlaybackStateBundleBuilder {

    fun build(
        snapshot: PlaybackController.PlaybackSnapshot,
        abLoopState: AbLoopState,
        restoreComplete: Boolean,
        explicitlyEmpty: Boolean
    ): Bundle = Bundle().apply {
        putLong("state_revision", snapshot.revision)
        putString("current_song_id", snapshot.currentSongId)
        putBoolean("is_playing", snapshot.isPlaying)
        putLong("position_ms", snapshot.positionMs)
        putLong("duration_ms", snapshot.durationMs)
        putLong("buffered_position_ms", snapshot.bufferedPositionMs)
        putFloat("beat_energy", snapshot.beatEnergy)
        putBoolean("is_preparing", snapshot.isPreparing)
        putInt("auto_next_countdown", snapshot.autoNextCountdownSeconds ?: -1)
        putBoolean(PlaybackController.SHUFFLE_ENABLED, snapshot.shuffleEnabled)
        putInt(PlaybackController.SHUFFLE_MODE, snapshot.shuffleMode.ordinal)
        putInt(PlaybackController.SHUFFLE_TYPE, snapshot.shuffleType.ordinal)
        putInt(PlaybackController.REPEAT_MODE, snapshot.repeatMode.ordinal)
        putStringArrayList("queue_ids", ArrayList(snapshot.queue.map { it.id }))
        putInt("audio_session_id", snapshot.audioSessionId)
        putLong(PlaybackController.LOOP_START_MS, abLoopState.startMs ?: -1L)
        putLong(PlaybackController.LOOP_END_MS, abLoopState.endMs ?: -1L)
        putBoolean(PlaybackController.LOOP_ENABLED, abLoopState.enabled)
        putBoolean(PlaybackController.RESTORE_COMPLETE, restoreComplete)
        putBoolean(PlaybackController.EXPLICITLY_EMPTY, explicitlyEmpty)
    }
}
