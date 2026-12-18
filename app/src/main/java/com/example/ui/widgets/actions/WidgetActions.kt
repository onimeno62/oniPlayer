package com.example.ui.widgets.actions

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.example.ui.widgets.playback.WidgetPlaybackStateAdapter
import com.example.ui.widgets.updater.WidgetUpdateManager

object WidgetActionParams {
    val SongId = ActionParameters.Key<String>("song_id")
}

class TogglePlayPauseActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlaybackStateAdapter.togglePlayPause(context)
        WidgetUpdateManager.forceRefreshAll(context)
        WidgetUpdateManager.requestWithFollowUp(context)
    }
}

class SkipNextActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlaybackStateAdapter.skipNext(context)
        WidgetUpdateManager.forceRefreshAll(context)
        WidgetUpdateManager.requestWithFollowUp(context)
    }
}

class SkipPreviousActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlaybackStateAdapter.skipPrevious(context)
        WidgetUpdateManager.forceRefreshAll(context)
        WidgetUpdateManager.requestWithFollowUp(context)
    }
}

class ToggleShuffleActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlaybackStateAdapter.toggleShuffle(context)
        WidgetUpdateManager.forceRefreshAll(context)
        WidgetUpdateManager.requestWithFollowUp(context)
    }
}

class ToggleRepeatActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlaybackStateAdapter.toggleRepeat(context)
        WidgetUpdateManager.forceRefreshAll(context)
        WidgetUpdateManager.requestWithFollowUp(context)
    }
}

class ToggleFavoriteActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPlaybackStateAdapter.toggleFavorite(context)
        WidgetUpdateManager.forceRefreshAll(context)
        WidgetUpdateManager.requestWithFollowUp(context)
    }
}

class PlayQueueSongActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val songId = parameters[WidgetActionParams.SongId] ?: return
        WidgetPlaybackStateAdapter.playQueueSong(context, songId)
        WidgetUpdateManager.forceRefreshAll(context)
        WidgetUpdateManager.requestWithFollowUp(context)
    }
}
