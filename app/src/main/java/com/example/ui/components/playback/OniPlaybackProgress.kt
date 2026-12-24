package com.example.ui.components.playback

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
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
    beatEnergy: Float = 0.5f,
    loopStartMs: Long? = null,
    loopEndMs: Long? = null,
    loopEnabled: Boolean = false,
    bookmarkPositionsMs: List<Long> = emptyList()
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

        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Box(modifier = barModifier) {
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
                        modifier = Modifier.fillMaxSize()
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
                        modifier = Modifier.fillMaxSize()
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
                        modifier = Modifier.fillMaxSize()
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
                        modifier = Modifier.fillMaxSize()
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
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            if (durationMs > 0L && (loopStartMs != null || loopEndMs != null)) {
                val loopAccent = secondaryTrackColor
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val inset = 10.dp.toPx()
                    val usableWidth = (size.width - inset * 2f).coerceAtLeast(1f)
                    val centerY = size.height / 2f
                    fun toX(ms: Long): Float {
                        val frac = (ms.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        return if (isRtl) size.width - inset - frac * usableWidth else inset + frac * usableWidth
                    }
                    val aX = loopStartMs?.let(::toX)
                    val bX = loopEndMs?.let(::toX)
                    if (aX != null && bX != null) {
                        val left = minOf(aX, bX)
                        val span = kotlin.math.abs(bX - aX).coerceAtLeast(2f)
                        drawRoundRect(
                            color = loopAccent.copy(alpha = if (loopEnabled) 0.28f else 0.14f),
                            topLeft = Offset(left, centerY - 9.dp.toPx()),
                            size = Size(span, 18.dp.toPx()),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                    if (aX != null) {
                        drawRoundRect(
                            color = loopAccent,
                            topLeft = Offset(aX - 1.5.dp.toPx(), centerY - 12.dp.toPx()),
                            size = Size(3.dp.toPx(), 24.dp.toPx()),
                            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                        )
                    }
                    if (bX != null) {
                        drawRoundRect(
                            color = loopAccent,
                            topLeft = Offset(bX - 1.5.dp.toPx(), centerY - 12.dp.toPx()),
                            size = Size(3.dp.toPx(), 24.dp.toPx()),
                            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                        )
                    }
                }
            }

            if (durationMs > 0L && bookmarkPositionsMs.isNotEmpty()) {
                val bookmarkColor = OniSkin.colors.primary
                val strokeColor = OniSkin.colors.surface
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val inset = 10.dp.toPx()
                    val usableWidth = (size.width - inset * 2f).coerceAtLeast(1f)
                    val centerY = size.height / 2f
                    val radius = 3.5.dp.toPx()
                    bookmarkPositionsMs.forEach { ms ->
                        val frac = (ms.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        val x = if (isRtl) size.width - inset - frac * usableWidth else inset + frac * usableWidth
                        drawCircle(color = strokeColor, radius = radius + 1.2.dp.toPx(), center = Offset(x, centerY - 11.dp.toPx()))
                        drawCircle(color = bookmarkColor, radius = radius, center = Offset(x, centerY - 11.dp.toPx()))
                        drawRect(
                            color = bookmarkColor.copy(alpha = 0.7f),
                            topLeft = Offset(x - 0.75.dp.toPx(), centerY - 7.5.dp.toPx()),
                            size = Size(1.5.dp.toPx(), 15.dp.toPx())
                        )
                    }
                }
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
