package com.example.ui.components.playback

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OniSkin

/**
 * Primary Play/Pause playback control.
 * Consumes [OniSkin.playbackControls], [OniSkin.colors], and [OniSkin.motion] tokens.
 * Pure presentation: accepts [isPlaying], [enabled], [loading], optional pause-between-songs
 * countdown ([delayCountdownSeconds], [delayTotalSeconds]), and emits [onClick].
 */
@Composable
fun OniPlayPauseButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    delayCountdownSeconds: Int? = null,
    delayTotalSeconds: Int = 0,
    size: Dp = OniSkin.playbackControls.primaryControlSize,
    iconSize: Dp = (size.value * 0.5f).dp,
    containerColor: Color = OniSkin.playbackControls.primaryActiveTint,
    contentColor: Color = OniSkin.colors.onPrimary,
    elevation: Dp = OniSkin.playbackControls.primaryElevation
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isCountingDown = delayCountdownSeconds != null && delayCountdownSeconds > 0 && !loading

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !loading) 0.93f else 1.0f,
        animationSpec = tween(durationMillis = OniSkin.motion.buttonPressDurationMs),
        label = "play_pause_press_scale"
    )

    val rawSweepFraction = if (isCountingDown) {
        val denominator = delayTotalSeconds.coerceAtLeast(delayCountdownSeconds ?: 1).toFloat()
        ((delayCountdownSeconds ?: 0).toFloat() / denominator).coerceIn(0f, 1f)
    } else 0f

    val animatedSweepFraction by animateFloatAsState(
        targetValue = rawSweepFraction,
        animationSpec = tween(durationMillis = 850),
        label = "delay_countdown_ring_sweep"
    )

    val effectiveContainerColor = if (enabled) containerColor else OniSkin.colors.disabled.copy(alpha = 0.5f)
    val effectiveContentColor = if (enabled) contentColor else OniSkin.colors.textSecondary.copy(alpha = 0.6f)
    val description = when {
        loading -> "Loading playback"
        isCountingDown -> "Next track starting in $delayCountdownSeconds seconds. Tap to pause."
        isPlaying -> "Pause"
        else -> "Play"
    }

    val controlShape = OniSkin.playbackControls.primaryShape

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (elevation > 0.dp && enabled) Modifier.shadow(elevation, controlShape)
                else Modifier
            )
            .clip(controlShape)
            .background(effectiveContainerColor)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, radius = size / 2),
                enabled = enabled && !loading,
                role = Role.Button,
                onClick = onClick
            )
            .semantics {
                role = Role.Button
                contentDescription = description
            },
        contentAlignment = Alignment.Center
    ) {
        if (isCountingDown) {
            // Subtle track + crisp countdown ring sweeping around the button center
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 3.dp.toPx()
                val inset = strokeWidth / 2f + 2.5.dp.toPx()
                val arcDiameter = (this.size.minDimension - inset * 2f).coerceAtLeast(1f)
                val topLeft = Offset(
                    (this.size.width - arcDiameter) / 2f,
                    (this.size.height - arcDiameter) / 2f
                )
                val arcSize = Size(arcDiameter, arcDiameter)

                drawArc(
                    color = effectiveContentColor.copy(alpha = 0.24f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                drawArc(
                    color = effectiveContentColor,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedSweepFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
        }

        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(iconSize),
                strokeWidth = 2.5.dp,
                color = effectiveContentColor
            )
        } else if (isCountingDown) {
            AnimatedContent(
                targetState = delayCountdownSeconds ?: 0,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.78f, animationSpec = tween(180))) togetherWith
                        (fadeOut(tween(120)) + scaleOut(targetScale = 1.1f, animationSpec = tween(120)))
                },
                label = "delay_countdown_digit"
            ) { seconds ->
                val fontSize = when {
                    seconds >= 100 -> 15.sp
                    seconds >= 10 -> 19.sp
                    else -> 22.sp
                }
                Text(
                    text = "$seconds",
                    style = OniSkin.typography.titleMedium.copy(
                        fontSize = fontSize,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = effectiveContentColor,
                    maxLines = 1
                )
            }
        } else {
            Crossfade(
                targetState = isPlaying,
                animationSpec = tween(durationMillis = OniSkin.motion.quickDurationMs),
                label = "play_pause_crossfade"
            ) { playing ->
                Icon(
                    imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = effectiveContentColor,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}
