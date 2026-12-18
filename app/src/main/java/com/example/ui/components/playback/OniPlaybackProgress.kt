package com.example.ui.components.playback

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.player.AudioSpectrumSeekBar
import com.example.ui.player.DotLineSeekBar
import com.example.ui.player.GlowRailSeekBar
import com.example.ui.player.ModernSleekSeekBar
import com.example.ui.player.SeekBarStyle
import com.example.ui.player.WavySeekBar
import com.example.ui.theme.OniSkin
import java.util.Locale

/**
 * Reusable playback progress component.
 * Features modern stylized scrubbers with generous 48.dp touch targets and zero rubber-banding.
 * Consumes [OniSkin.colors], [OniSkin.typography], and [OniSkin.spacing] tokens.
 * Supports: SIMPLE (Modern Sleek), WAVY, DOT_LINE, AUDIO_SPECTRUM, and GLOW_RAIL.
 */
@Composable
fun OniPlaybackProgress(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    showTimeLabels: Boolean = true,
    isPlaying: Boolean = true,
    activeTrackColor: Color = OniSkin.colors.primary,
    secondaryTrackColor: Color = OniSkin.colors.accentSecondary,
    inactiveTrackColor: Color = OniSkin.colors.outline.copy(alpha = 0.35f),
    thumbColor: Color = Color.White,
    style: SeekBarStyle = SeekBarStyle.SIMPLE,
    beatEnergy: Float = 0.5f
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    val safeDuration = if (durationMs > 0) durationMs else 1L
    val streamFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val displayFraction = if (isDragging) dragProgress else streamFraction

    val displayedPositionMs = if (isDragging) {
        (dragProgress * safeDuration).toLong()
    } else {
        positionMs
    }

    val seekEnabled = enabled && durationMs > 0
    val onFractionSeek: (Float) -> Unit = { fraction ->
        val targetMs = (fraction * safeDuration).toLong().coerceIn(0L, durationMs)
        onSeek(targetMs)
    }
    val onDraggingChange: (Boolean, Float) -> Unit = { dragging, fraction ->
        isDragging = dragging
        dragProgress = fraction
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "Playback progress: ${formatTime(displayedPositionMs)} of ${formatTime(durationMs)}"
            }
    ) {
        val barModifier = Modifier
            .fillMaxWidth()
            .height(48.dp)

        when (style) {
            SeekBarStyle.WAVY -> {
                WavySeekBar(
                    progress = displayFraction,
                    onProgressChange = onFractionSeek,
                    enabled = seekEnabled,
                    isPlaying = isPlaying,
                    activeColor = activeTrackColor,
                    secondaryColor = secondaryTrackColor,
                    inactiveColor = inactiveTrackColor,
                    onDraggingChange = onDraggingChange,
                    modifier = barModifier
                )
            }
            SeekBarStyle.DOT_LINE -> {
                DotLineSeekBar(
                    progress = displayFraction,
                    onProgressChange = onFractionSeek,
                    enabled = seekEnabled,
                    isPlaying = isPlaying,
                    activeColor = activeTrackColor,
                    secondaryColor = secondaryTrackColor,
                    inactiveColor = inactiveTrackColor,
                    onDraggingChange = onDraggingChange,
                    modifier = barModifier
                )
            }
            SeekBarStyle.AUDIO_SPECTRUM -> {
                AudioSpectrumSeekBar(
                    progress = displayFraction,
                    onProgressChange = onFractionSeek,
                    beatEnergy = beatEnergy,
                    enabled = seekEnabled,
                    isPlaying = isPlaying,
                    activeColor = activeTrackColor,
                    secondaryColor = secondaryTrackColor,
                    inactiveColor = inactiveTrackColor,
                    onDraggingChange = onDraggingChange,
                    modifier = barModifier
                )
            }
            SeekBarStyle.GLOW_RAIL -> {
                GlowRailSeekBar(
                    progress = displayFraction,
                    onProgressChange = onFractionSeek,
                    enabled = seekEnabled,
                    isPlaying = isPlaying,
                    activeColor = activeTrackColor,
                    secondaryColor = secondaryTrackColor,
                    inactiveColor = inactiveTrackColor,
                    onDraggingChange = onDraggingChange,
                    modifier = barModifier
                )
            }
            SeekBarStyle.SIMPLE -> {
                ModernSleekSeekBar(
                    progress = displayFraction,
                    onProgressChange = onFractionSeek,
                    enabled = seekEnabled,
                    isPlaying = isPlaying,
                    activeColor = activeTrackColor,
                    secondaryColor = secondaryTrackColor,
                    inactiveColor = inactiveTrackColor,
                    thumbColor = thumbColor,
                    onDraggingChange = onDraggingChange,
                    modifier = barModifier
                )
            }
        }

        if (showTimeLabels) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTime(displayedPositionMs),
                    style = OniSkin.typography.caption,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    color = if (isDragging) OniSkin.colors.primary else OniSkin.colors.textSecondary
                )
                Text(
                    text = formatTime(durationMs),
                    style = OniSkin.typography.caption,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    color = OniSkin.colors.textSecondary
                )
            }
        }
    }
}

/**
 * Format milliseconds into standard mm:ss or hh:mm:ss display.
 */
private fun formatTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000)
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
