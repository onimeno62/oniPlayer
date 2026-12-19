package com.example.ui.player.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.playback.RepeatMode
import com.example.playback.ShuffleType
import com.example.ui.components.playback.OniNextButton
import com.example.ui.components.playback.OniPlayPauseButton
import com.example.ui.components.playback.OniPreviousButton
import com.example.ui.components.surface.OniSurface
import com.example.ui.components.surface.OniSurfaceVariant
import com.example.ui.player.AcceleratedSeekMath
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
    onSelectRepeatMode: (RepeatMode) -> Unit = {},
    trackKey: Any? = null,
    currentPositionMs: Long = 0L,
    durationMs: Long = 0L,
    onSeek: ((Long) -> Unit)? = null
) {
    val latestPositionMs by rememberUpdatedState(currentPositionMs)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestOnSeek by rememberUpdatedState(onSeek)

    var holdDirection by remember { mutableIntStateOf(0) } // -1 rewind, +1 fast-forward, 0 inactive
    var holdSpeed by remember { mutableFloatStateOf(1f) }
    var activeSeekPositionMs by remember { mutableLongStateOf(0L) }
    var hasActiveSeekSeed by remember { mutableStateOf(false) }

    LaunchedEffect(trackKey) {
        holdDirection = 0
        holdSpeed = 1f
        hasActiveSeekSeed = false
    }

    val performHoldSeekStep: (direction: Int, holdElapsedMs: Long) -> Unit = { direction, elapsedMs ->
        val seekCallback = latestOnSeek
        if (seekCallback != null) {
            val basePos = if (hasActiveSeekSeed) activeSeekPositionMs else latestPositionMs
            val delta = AcceleratedSeekMath.calculateSeekDeltaMs(
                holdElapsedMs = elapsedMs,
                tickIntervalMs = AcceleratedSeekMath.TICK_INTERVAL_MS,
                direction = direction
            )
            val target = AcceleratedSeekMath.clampSeekPosition(
                currentMs = basePos,
                deltaMs = delta,
                durationMs = latestDurationMs
            )
            activeSeekPositionMs = target
            hasActiveSeekSeed = true
            seekCallback(target)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = holdDirection != 0,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val speedInt = holdSpeed.toInt().coerceAtLeast(1)
            val badgeText = if (holdDirection < 0) "« ${speedInt}×" else "${speedInt}× »"
            OniSurface(
                variant = OniSurfaceVariant.Outlined,
                shape = OniSkin.shapes.small,
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .testTag("player_hold_seek_badge")
            ) {
                Text(
                    text = badgeText,
                    style = OniSkin.typography.caption,
                    fontWeight = FontWeight.Bold,
                    color = OniSkin.colors.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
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
                trackKey = trackKey,
                onHoldRewindStep = if (onSeek != null) { elapsed -> performHoldSeekStep(-1, elapsed) } else null,
                onHoldSeekActiveChanged = if (onSeek != null) { active, speed ->
                    if (active) {
                        if (holdDirection == 0) {
                            activeSeekPositionMs = latestPositionMs
                            hasActiveSeekSeed = true
                        }
                        holdDirection = -1
                        holdSpeed = speed
                    } else if (holdDirection < 0) {
                        holdDirection = 0
                        holdSpeed = 1f
                        hasActiveSeekSeed = false
                    }
                } else null,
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
                trackKey = trackKey,
                onHoldForwardStep = if (onSeek != null) { elapsed -> performHoldSeekStep(1, elapsed) } else null,
                onHoldSeekActiveChanged = if (onSeek != null) { active, speed ->
                    if (active) {
                        if (holdDirection == 0) {
                            activeSeekPositionMs = latestPositionMs
                            hasActiveSeekSeed = true
                        }
                        holdDirection = 1
                        holdSpeed = speed
                    } else if (holdDirection > 0) {
                        holdDirection = 0
                        holdSpeed = 1f
                        hasActiveSeekSeed = false
                    }
                } else null,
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
}
