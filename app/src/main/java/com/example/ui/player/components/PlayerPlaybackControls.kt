package com.example.ui.player.components

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.example.playback.RepeatMode
import com.example.playback.ShuffleType
import com.example.ui.components.playback.OniNextButton
import com.example.ui.components.playback.OniPlayPauseButton
import com.example.ui.components.playback.OniPreviousButton
import com.example.ui.theme.OniSkin

@Composable
fun PlayerPlaybackControls(
    isPlaying: Boolean,
    isPreparing: Boolean,
    isShuffle: Boolean,
    isRepeat: Boolean,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    modifier: Modifier = Modifier,
    playbackDelayCountdown: Int? = null,
    playbackDelayTotalSeconds: Int = 0,
    enabled: Boolean = true,
    horizontalPadding: Dp = OniSkin.spacing.screenHorizontal,
    shuffleType: ShuffleType = ShuffleType.SONGS,
    repeatMode: RepeatMode = if (isRepeat) RepeatMode.ONE else RepeatMode.ALL,
    onSelectShuffleType: (ShuffleType?) -> Unit = {},
    onSelectRepeatMode: (RepeatMode) -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShuffleModeButton(
            isShuffle = isShuffle,
            shuffleType = shuffleType,
            onToggle = onToggleShuffle,
            onSelect = onSelectShuffleType,
            enabled = enabled,
            modifier = Modifier.testTag("player_shuffle_button")
        )
        OniPreviousButton(
            onClick = onSkipPrevious,
            enabled = enabled,
            modifier = Modifier.testTag("player_previous_button")
        )
        OniPlayPauseButton(
            isPlaying = isPlaying,
            loading = isPreparing,
            delayCountdownSeconds = playbackDelayCountdown,
            delayTotalSeconds = playbackDelayTotalSeconds,
            onClick = onTogglePlayPause,
            enabled = enabled,
            modifier = Modifier.testTag("player_play_pause_button")
        )
        OniNextButton(
            onClick = onSkipNext,
            enabled = enabled,
            modifier = Modifier.testTag("player_next_button")
        )
        RepeatModeButton(
            repeatMode = repeatMode,
            onToggle = onToggleRepeat,
            onSelect = onSelectRepeatMode,
            enabled = enabled,
            modifier = Modifier.testTag("player_repeat_button")
        )
    }
}
