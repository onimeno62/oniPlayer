package com.example.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import com.example.playback.RepeatMode
import com.example.ui.theme.OniSkin
import kotlin.math.PI
import kotlin.math.sin
import coil.compose.AsyncImage

enum class LyricLineMode { UNDERNEATH, OVER_BOTTOM, HIDDEN }
enum class SeekBarStyle { SIMPLE, WAVY, DOT_LINE, AUDIO_SPECTRUM, GLOW_RAIL }

/**
 * Canvas Player Screen - Apple Music inspired design
 * Features: Edge-to-edge artwork, serif typography, glass panel controls,
 * live lyric line with multiple display modes, and configurable seek bar styles.
 */
@Composable
fun CanvasPlayerScreen(
    title: String = "Again",
    artist: String = "Sheldon Riley",
    artwork: String = "",
    quality: String = "Hi-Res 320",
    isPlaying: Boolean = false,
    isFavorite: Boolean = false,
    shuffleEnabled: Boolean = false,
    repeatMode: RepeatMode = RepeatMode.ALL,
    currentPosition: Long = 102000,
    duration: Long = 210000,
    currentLyric: String = "I keep falling again...",
    lyricLineMode: LyricLineMode = LyricLineMode.OVER_BOTTOM,
    lyricLineCount: Int = 2,
    seekBarStyle: SeekBarStyle = SeekBarStyle.SIMPLE,
    audioAnalyzerEnabled: Boolean = false,
    artworkEffectsEnabled: Boolean = true,
    beatEnergy: Float = 0.5f,
    onPlayPauseClick: () -> Unit = {},
    onNextClick: () -> Unit = {},
    onPreviousClick: () -> Unit = {},
    onShuffleClick: () -> Unit = {},
    onRepeatClick: () -> Unit = {},
    onSeekTo: (Long) -> Unit = {},
    onMenuClick: () -> Unit = {},
    onFavoriteClick: () -> Unit = {},
    onDismiss: () -> Unit = {}
) {
    val colors = OniSkin.colors
    var dragOffset by remember { mutableStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Full-screen artwork with swipe-to-skip gesture
        AsyncImage(
            model = artwork,
            contentDescription = title,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(onNextClick, onPreviousClick) {
                    detectHorizontalDragGestures { _, dragAmount ->
                        dragOffset += dragAmount
                        if (dragOffset > 100) { onNextClick(); dragOffset = 0f }
                        if (dragOffset < -100) { onPreviousClick(); dragOffset = 0f }
                    }
                },
            contentScale = ContentScale.Crop
        )

        // Gradient overlay for readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, colors.background.copy(alpha = 0.55f))
                    )
                )
        )

        // Top collapse button
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(OniSkin.spacing.sm)
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clip(RoundedCornerShape(50))
                .background(colors.surface.copy(alpha = 0.55f))
                .testTag("canvas_collapse_button")
        ) {
            Icon(Icons.Default.KeyboardArrowDown, "Collapse", tint = colors.textPrimary, modifier = Modifier.size(24.dp))
        }

        // Menu button
        IconButton(
            onClick = onMenuClick,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(OniSkin.spacing.sm)
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clip(RoundedCornerShape(50))
                .background(colors.surface.copy(alpha = 0.55f))
                .testTag("canvas_top_menu_button")
        ) {
            Icon(Icons.Default.Tune, "Menu", tint = colors.textPrimary, modifier = Modifier.size(24.dp))
        }

        // Glass panel with controls - positioned at bottom
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    color = colors.surface.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                )
                .padding(OniSkin.spacing.md)
        ) {
            // Track info with serif title font
            Text(
                text = title,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Serif,
                color = colors.textPrimary,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = artist,
                fontSize = 16.sp,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )

            // Quality/format badge
            Box(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .background(colors.primaryContainer.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(quality, fontSize = 12.sp, color = colors.onPrimaryContainer)
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Live lyric line - OVER_BOTTOM mode (over bottom edge of artwork)
            if (lyricLineMode == LyricLineMode.OVER_BOTTOM && currentLyric.isNotEmpty()) {
                Text(
                    text = currentLyric,
                    fontSize = 14.sp,
                    color = colors.textPrimary.copy(alpha = 0.9f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                )
            }

            // Interactive progress bar supporting all configured SeekBarStyle variants
            val safeDuration = duration.coerceAtLeast(1L)
            val progress = (currentPosition.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
            CanvasSeekBar(
                progress = progress,
                style = seekBarStyle,
                isPlaying = isPlaying,
                beatEnergy = beatEnergy,
                activeColor = colors.primary,
                inactiveColor = colors.textSecondary.copy(alpha = 0.35f),
                thumbColor = colors.textPrimary,
                onSeekFraction = { fraction ->
                    onSeekTo((fraction.coerceIn(0f, 1f) * safeDuration).toLong())
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("canvas_seekbar")
            )

            // Time labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatCanvasTime(currentPosition), fontSize = 12.sp, color = colors.textSecondary)
                Text(formatCanvasTime(duration), fontSize = 12.sp, color = colors.textSecondary)
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Playback controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onShuffleClick,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("canvas_shuffle_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = if (shuffleEnabled) "Shuffle on" else "Shuffle off",
                        tint = if (shuffleEnabled) colors.primary else colors.textSecondary
                    )
                }

                IconButton(
                    onClick = onPreviousClick,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("canvas_previous_button")
                ) {
                    Icon(Icons.Default.SkipPrevious, "Previous", tint = colors.textPrimary, modifier = Modifier.size(32.dp))
                }

                // Play/Pause - large center button
                Button(
                    onClick = onPlayPauseClick,
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("canvas_play_pause_button"),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary
                    )
                ) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        if (isPlaying) "Pause" else "Play",
                        tint = colors.onPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }

                IconButton(
                    onClick = onNextClick,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("canvas_next_button")
                ) {
                    Icon(Icons.Default.SkipNext, "Next", tint = colors.textPrimary, modifier = Modifier.size(32.dp))
                }

                val repeatIcon = when (repeatMode) {
                    RepeatMode.ONE -> Icons.Default.RepeatOne
                    RepeatMode.ALL, RepeatMode.OFF, RepeatMode.SINGLE -> Icons.Default.Repeat
                }
                val repeatTint = when (repeatMode) {
                    RepeatMode.ALL, RepeatMode.ONE -> colors.primary
                    RepeatMode.OFF, RepeatMode.SINGLE -> colors.textSecondary
                }
                val repeatDesc = when (repeatMode) {
                    RepeatMode.ALL -> "Repeat all"
                    RepeatMode.ONE -> "Repeat one"
                    RepeatMode.SINGLE -> "Play single"
                    RepeatMode.OFF -> "Repeat off"
                }
                IconButton(
                    onClick = onRepeatClick,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("canvas_repeat_button")
                ) {
                    Icon(repeatIcon, repeatDesc, tint = repeatTint)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Favorite and menu buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onFavoriteClick,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("canvas_favorite_button")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                        tint = if (isFavorite) colors.primary else colors.textPrimary
                    )
                }
                IconButton(
                    onClick = onMenuClick,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("canvas_more_button")
                ) {
                    Icon(Icons.Default.MoreVert, "More", tint = colors.textPrimary)
                }
            }
        }
    }
}

private fun formatCanvasTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(java.util.Locale.US, mins, secs)
}

@Composable
private fun CanvasSeekBar(
    progress: Float,
    style: SeekBarStyle,
    isPlaying: Boolean,
    beatEnergy: Float,
    activeColor: Color,
    inactiveColor: Color,
    thumbColor: Color,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0f, 1f)
    val seekPointerModifier = modifier
        .pointerInput(onSeekFraction) {
            detectTapGestures { offset ->
                if (size.width > 0) onSeekFraction((offset.x / size.width).coerceIn(0f, 1f))
            }
        }
        .pointerInput(onSeekFraction) {
            detectHorizontalDragGestures { change, _ ->
                if (size.width > 0) {
                    change.consume()
                    onSeekFraction((change.position.x / size.width).coerceIn(0f, 1f))
                }
            }
        }

    when (style) {
        SeekBarStyle.SIMPLE -> {
            Slider(
                value = clamped,
                onValueChange = onSeekFraction,
                modifier = modifier,
                colors = SliderDefaults.colors(
                    thumbColor = thumbColor,
                    activeTrackColor = activeColor,
                    inactiveTrackColor = inactiveColor
                )
            )
        }
        SeekBarStyle.WAVY -> {
            val phase by rememberInfiniteTransition(label = "canvas_wave").animateFloat(
                initialValue = 0f,
                targetValue = (2f * PI).toFloat(),
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1600, easing = LinearEasing),
                    repeatMode = androidx.compose.animation.core.RepeatMode.Restart
                ),
                label = "canvas_wave_phase"
            )
            val activePhase = if (isPlaying) phase else 0f
            val ampFactor = if (isPlaying) (0.6f + beatEnergy.coerceIn(0f, 1f) * 0.4f) else 0.3f
            Canvas(modifier = seekPointerModifier.height(28.dp)) {
                val centerY = size.height / 2f
                val activeEndX = size.width * clamped
                val strokeWidth = 3.dp.toPx()
                val amp = 5.dp.toPx() * ampFactor
                val wavelength = 24.dp.toPx()

                drawLine(
                    color = inactiveColor,
                    start = Offset(activeEndX, centerY),
                    end = Offset(size.width, centerY),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )

                if (activeEndX > 0f) {
                    val path = Path()
                    val step = 2.dp.toPx()
                    var x = 0f
                    path.moveTo(0f, centerY + sin(activePhase) * amp)
                    while (x <= activeEndX) {
                        val y = centerY + sin((x / wavelength) * 2f * PI.toFloat() + activePhase) * amp
                        path.lineTo(x, y)
                        x += step
                    }
                    drawPath(
                        path = path,
                        color = activeColor,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }

                drawCircle(
                    color = thumbColor,
                    radius = 5.dp.toPx(),
                    center = Offset(activeEndX, centerY)
                )
            }
        }
        SeekBarStyle.DOT_LINE -> {
            Canvas(modifier = seekPointerModifier.height(28.dp)) {
                val centerY = size.height / 2f
                val dotCount = 32
                val activeEndX = size.width * clamped
                val radius = 2.2.dp.toPx()
                for (i in 0 until dotCount) {
                    val fraction = i.toFloat() / (dotCount - 1).coerceAtLeast(1)
                    val x = size.width * fraction
                    val isActive = x <= activeEndX
                    drawCircle(
                        color = if (isActive) activeColor else inactiveColor,
                        radius = if (isActive) radius * 1.15f else radius,
                        center = Offset(x, centerY)
                    )
                }
                drawCircle(
                    color = thumbColor,
                    radius = 5.5.dp.toPx(),
                    center = Offset(activeEndX, centerY)
                )
            }
        }
        SeekBarStyle.AUDIO_SPECTRUM -> {
            Canvas(modifier = seekPointerModifier.height(32.dp)) {
                val barCount = 36
                val gap = 2.dp.toPx()
                val totalGap = gap * (barCount - 1)
                val barWidth = ((size.width - totalGap) / barCount).coerceAtLeast(1f)
                val maxBarHeight = size.height * 0.9f
                val energy = if (isPlaying) beatEnergy.coerceIn(0.25f, 1f) else 0.25f
                val activeEndX = size.width * clamped
                for (i in 0 until barCount) {
                    val x = i * (barWidth + gap)
                    val envelope = 0.35f + 0.65f * kotlin.math.abs(sin(i * 0.65f + clamped * 6f))
                    val h = (maxBarHeight * envelope * energy).coerceAtLeast(4.dp.toPx())
                    val top = (size.height - h) / 2f
                    drawRoundRect(
                        color = if (x + barWidth / 2f <= activeEndX) activeColor else inactiveColor,
                        topLeft = Offset(x, top),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }
        }
        SeekBarStyle.GLOW_RAIL -> {
            Canvas(modifier = seekPointerModifier.height(28.dp)) {
                val centerY = size.height / 2f
                val activeEndX = size.width * clamped
                val railHeight = 4.dp.toPx()
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(0f, centerY - railHeight / 2f),
                    size = Size(size.width, railHeight),
                    cornerRadius = CornerRadius(railHeight / 2f, railHeight / 2f)
                )
                if (activeEndX > 0f) {
                    drawRoundRect(
                        color = activeColor.copy(alpha = 0.32f),
                        topLeft = Offset(0f, centerY - railHeight * 1.5f),
                        size = Size(activeEndX, railHeight * 3f),
                        cornerRadius = CornerRadius(railHeight * 1.5f, railHeight * 1.5f)
                    )
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(0f, centerY - railHeight / 2f),
                        size = Size(activeEndX, railHeight),
                        cornerRadius = CornerRadius(railHeight / 2f, railHeight / 2f)
                    )
                }
                drawCircle(
                    color = activeColor.copy(alpha = 0.35f),
                    radius = 9.dp.toPx(),
                    center = Offset(activeEndX, centerY)
                )
                drawCircle(
                    color = thumbColor,
                    radius = 5.dp.toPx(),
                    center = Offset(activeEndX, centerY)
                )
            }
        }
    }
}
