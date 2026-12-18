package com.example.ui.widgets.defaultpack.compactqueue

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.Text
import com.example.ui.theme.OniSkinTokens
import com.example.ui.widgets.actions.PlayQueueSongActionCallback
import com.example.ui.widgets.actions.WidgetActionParams
import com.example.ui.widgets.core.OniWidgetPlaybackState
import com.example.ui.widgets.core.OniWidgetQueueItem
import com.example.ui.widgets.core.OniWidgetRenderer
import com.example.ui.widgets.core.WidgetSize
import com.example.ui.widgets.defaultpack.shared.OniFavoriteControl
import com.example.ui.widgets.defaultpack.shared.OniPlaybackDot
import com.example.ui.widgets.defaultpack.shared.OniPrimaryControl
import com.example.ui.widgets.defaultpack.shared.OniPrimaryStyle
import com.example.ui.widgets.defaultpack.shared.OniWidgetArtwork
import com.example.ui.widgets.defaultpack.shared.OniWidgetBackdrop
import com.example.ui.widgets.defaultpack.shared.OniWidgetCanvas
import com.example.ui.widgets.defaultpack.shared.OniWidgetCopy
import com.example.ui.widgets.defaultpack.shared.OniWidgetPanel
import com.example.ui.widgets.defaultpack.shared.OniWidgetTextRole
import com.example.ui.widgets.defaultpack.shared.OniWidgetTone
import com.example.ui.widgets.defaultpack.shared.OniWidgetType
import com.example.ui.widgets.skin.OniWidgetVisualSystem
import com.example.ui.widgets.skin.WidgetArtworkAtmosphere

/**
 * Compact Queue (Up Next): QUEUE FIRST.
 *
 * Shows the current track header with Play/Pause and Favorite, followed by
 * upcoming queue items that jump directly to that song when tapped.
 */
class CompactQueueWidgetRenderer : OniWidgetRenderer {

    @Composable
    override fun Render(
        context: Context,
        size: WidgetSize,
        state: OniWidgetPlaybackState,
        skin: OniSkinTokens
    ) {
        val art = WidgetArtworkAtmosphere.artwork(context, state.albumArtworkUri)
        val backdrop = OniWidgetBackdrop.ambient(context, state, skin, intensity = 0.55f)
        val h = LocalSize.current.height.value
        val maxUpcoming = when {
            size == WidgetSize.SIZE_4X1 -> 1
            size == WidgetSize.SIZE_4X4 || h >= 260f -> 4
            else -> 2
        }

        OniWidgetCanvas(skin, backdrop) {
            QueueContent(state, skin, art, maxUpcoming, compact = size == WidgetSize.SIZE_4X1)
        }
    }

    @Composable
    private fun QueueContent(
        state: OniWidgetPlaybackState,
        skin: OniSkinTokens,
        art: Bitmap?,
        maxUpcoming: Int,
        compact: Boolean
    ) {
        val upcoming = state.queuePreview.filter { !it.isCurrent }.take(maxUpcoming)
        val pad = if (compact) 10.dp else 14.dp

        Column(modifier = GlanceModifier.fillMaxSize().padding(pad)) {
            // Current track header
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OniWidgetArtwork(
                    skin = skin,
                    bitmap = art,
                    modifier = GlanceModifier.size(if (compact) 36.dp else 44.dp),
                    radius = OniWidgetVisualSystem.artworkRadius(skin, if (compact) 36f else 44f),
                    description = OniWidgetCopy.artworkDescription(state),
                    fallbackIconSize = 18.dp
                )
                Spacer(GlanceModifier.width(10.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OniPlaybackDot(skin, state.isPlaying)
                        Spacer(GlanceModifier.width(5.dp))
                        Text(
                            text = if (state.isDelayActive) "NEXT IN ${state.delayCountdownSeconds}S" else "UP NEXT",
                            style = OniWidgetType.style(skin, OniWidgetTextRole.Label, OniWidgetVisualSystem.primary(skin)),
                            maxLines = 1
                        )
                    }
                    Text(
                        text = OniWidgetCopy.title(state),
                        style = OniWidgetType.style(skin, OniWidgetTextRole.CompactTitle, OniWidgetVisualSystem.text(skin)),
                        maxLines = 1
                    )
                    if (!compact) {
                        Text(
                            text = OniWidgetCopy.artist(state),
                            style = OniWidgetType.style(skin, OniWidgetTextRole.Meta, OniWidgetVisualSystem.muted(skin)),
                            maxLines = 1
                        )
                    }
                }
                if (!state.isBlank) {
                    OniFavoriteControl(skin, state.isFavorite, target = 36.dp, icon = 18.dp)
                }
                Spacer(GlanceModifier.width(4.dp))
                OniPrimaryControl(
                    skin = skin,
                    isPlaying = state.isPlaying,
                    diameter = if (compact) 38.dp else 42.dp,
                    style = OniPrimaryStyle.Filled
                )
            }

            Spacer(GlanceModifier.height(if (compact) 6.dp else 10.dp))

            if (upcoming.isEmpty()) {
                OniWidgetPanel(
                    skin = skin,
                    tone = OniWidgetTone.Frosted,
                    radius = 12.dp,
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight()
                ) {
                    Column(
                        modifier = GlanceModifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.isBlank) "Queue is empty" else "No more tracks in queue",
                            style = OniWidgetType.style(skin, OniWidgetTextRole.Meta, OniWidgetVisualSystem.muted(skin)),
                            maxLines = 1
                        )
                    }
                }
            } else {
                Column(
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    upcoming.forEachIndexed { index, item ->
                        QueueRow(skin = skin, index = index + 1, item = item)
                        if (index < upcoming.lastIndex) Spacer(GlanceModifier.height(4.dp))
                    }
                }
            }
        }
    }

    @Composable
    private fun QueueRow(skin: OniSkinTokens, index: Int, item: OniWidgetQueueItem) {
        OniWidgetPanel(
            skin = skin,
            tone = OniWidgetTone.Frosted,
            radius = 10.dp,
            modifier = GlanceModifier
                .fillMaxWidth()
                .cornerRadius(10.dp)
                .clickable(
                    actionRunCallback<PlayQueueSongActionCallback>(
                        actionParametersOf(WidgetActionParams.SongId to item.songId)
                    )
                )
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$index",
                    style = OniWidgetType.style(skin, OniWidgetTextRole.Label, OniWidgetVisualSystem.primary(skin)),
                    maxLines = 1
                )
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    text = item.title,
                    modifier = GlanceModifier.defaultWeight(),
                    style = OniWidgetType.style(skin, OniWidgetTextRole.Meta, OniWidgetVisualSystem.text(skin)),
                    maxLines = 1
                )
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    text = item.artist,
                    style = OniWidgetType.style(skin, OniWidgetTextRole.Label, OniWidgetVisualSystem.faint(skin)),
                    maxLines = 1
                )
            }
        }
    }
}
