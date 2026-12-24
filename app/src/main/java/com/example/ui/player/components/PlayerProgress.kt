package com.example.ui.player.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.example.ui.components.playback.OniPlaybackProgress
import com.example.ui.player.SeekBarStyle
import com.example.ui.theme.OniSkin

/**
 * Playback progress slider and time indicator for the Player screen.
 *
 * Uses the shared [OniPlaybackProgress] component to ensure consistent slider
 * behavior, scrubber interaction, and time formatting throughout oniPlayer.
 * Supports configurable styles: SIMPLE, WAVY, DOT_LINE, AUDIO_SPECTRUM.
 */
@Composable
fun PlayerProgress(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    horizontalPadding: Dp = OniSkin.spacing.screenHorizontal,
    seekBarStyle: SeekBarStyle = SeekBarStyle.SIMPLE,
    beatEnergy: Float = 0.5f,
    isPlaying: Boolean = true,
    loopStartMs: Long? = null,
    loopEndMs: Long? = null,
    loopEnabled: Boolean = false,
    bookmarkPositionsMs: List<Long> = emptyList()
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .testTag("player_progress_bar")
    ) {
        OniPlaybackProgress(
            positionMs = positionMs,
            durationMs = durationMs,
            onSeek = onSeek,
            enabled = enabled,
            showTimeLabels = true,
            isPlaying = isPlaying,
            activeTrackColor = OniSkin.colors.primary,
            secondaryTrackColor = OniSkin.colors.accentSecondary,
            style = seekBarStyle,
            beatEnergy = beatEnergy,
            loopStartMs = loopStartMs,
            loopEndMs = loopEndMs,
            loopEnabled = loopEnabled,
            bookmarkPositionsMs = bookmarkPositionsMs
        )
    }
}
