package com.example.ui.components.playback

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.player.AcceleratedSeekMath
import com.example.ui.theme.OniSkin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Reusable previous/next secondary playback button primitive.
 *
 * When [onHoldSeekStep] is provided, pressing and holding past
 * [AcceleratedSeekMath.HOLD_THRESHOLD_MS] begins accelerated seeking instead of
 * triggering [onClick] on release. Normal taps continue to invoke [onClick].
 */
@Composable
private fun OniSkipButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = OniSkin.playbackControls.secondaryControlSize,
    iconSize: Dp = 32.dp,
    tint: Color = OniSkin.playbackControls.secondaryTint,
    trackKey: Any? = null,
    onHoldSeekStep: ((holdElapsedMs: Long) -> Unit)? = null,
    onHoldSeekActiveChanged: ((active: Boolean, speedMultiplier: Float) -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnHoldSeekStep by rememberUpdatedState(onHoldSeekStep)
    val currentOnHoldSeekActiveChanged by rememberUpdatedState(onHoldSeekActiveChanged)
    val currentEnabled by rememberUpdatedState(enabled)
    val scope = rememberCoroutineScope()
    var activeHoldJob by remember { mutableStateOf<Job?>(null) }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.90f else 1.0f,
        animationSpec = tween(durationMillis = OniSkin.motion.buttonPressDurationMs),
        label = "skip_button_press_scale"
    )

    val cancelActiveHold: () -> Unit = {
        val hadJob = activeHoldJob != null
        activeHoldJob?.cancel()
        activeHoldJob = null
        if (hadJob) {
            currentOnHoldSeekActiveChanged?.invoke(false, 1f)
        }
    }

    LaunchedEffect(trackKey, enabled) {
        if (activeHoldJob != null) {
            cancelActiveHold()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cancelActiveHold()
        }
    }

    val effectiveTint = if (enabled) tint else OniSkin.colors.disabled
    val hasHoldSeek = onHoldSeekStep != null

    val interactionModifier = if (hasHoldSeek) {
        Modifier
            .indication(interactionSource, ripple(bounded = true, radius = size / 2))
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val press = PressInteraction.Press(down.position)
                    interactionSource.tryEmit(press)

                    var didHoldSeek = false
                    val holdJob = scope.launch {
                        delay(AcceleratedSeekMath.HOLD_THRESHOLD_MS)
                        if (!isActive || !currentEnabled) return@launch
                        didHoldSeek = true
                        val holdStartMs = System.currentTimeMillis()
                        while (isActive && currentEnabled) {
                            val elapsed = (System.currentTimeMillis() - holdStartMs).coerceAtLeast(0L)
                            val speed = AcceleratedSeekMath.speedMultiplierForHold(elapsed)
                            currentOnHoldSeekActiveChanged?.invoke(true, speed)
                            currentOnHoldSeekStep?.invoke(elapsed)
                            delay(AcceleratedSeekMath.TICK_INTERVAL_MS)
                        }
                    }
                    activeHoldJob = holdJob

                    val up = waitForUpOrCancellation()
                    val stillActive = activeHoldJob === holdJob
                    holdJob.cancel()
                    if (stillActive) {
                        activeHoldJob = null
                    }

                    if (didHoldSeek) {
                        if (stillActive) {
                            currentOnHoldSeekActiveChanged?.invoke(false, 1f)
                        }
                        up?.consume()
                    } else if (up != null && currentEnabled && stillActive) {
                        currentOnClick()
                    }

                    if (up != null) {
                        interactionSource.tryEmit(PressInteraction.Release(press))
                    } else {
                        interactionSource.tryEmit(PressInteraction.Cancel(press))
                    }
                }
            }
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
                if (enabled) {
                    onClick(label = contentDescription) {
                        currentOnClick()
                        true
                    }
                }
            }
    } else {
        Modifier
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, radius = size / 2),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(OniSkin.playbackControls.secondaryShape)
            .then(interactionModifier),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = effectiveTint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Previous track playback control.
 * Consumes [OniSkin.playbackControls] tokens.
 */
@Composable
fun OniPreviousButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = OniSkin.playbackControls.secondaryControlSize,
    tint: Color = OniSkin.playbackControls.secondaryTint,
    trackKey: Any? = null,
    onHoldRewindStep: ((holdElapsedMs: Long) -> Unit)? = null,
    onHoldSeekActiveChanged: ((active: Boolean, speedMultiplier: Float) -> Unit)? = null
) {
    OniSkipButton(
        icon = Icons.Filled.SkipPrevious,
        contentDescription = if (onHoldRewindStep != null) "Previous track. Hold to rewind" else "Previous track",
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        size = size,
        tint = tint,
        trackKey = trackKey,
        onHoldSeekStep = onHoldRewindStep,
        onHoldSeekActiveChanged = onHoldSeekActiveChanged
    )
}

/**
 * Next track playback control.
 * Consumes [OniSkin.playbackControls] tokens.
 */
@Composable
fun OniNextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = OniSkin.playbackControls.secondaryControlSize,
    tint: Color = OniSkin.playbackControls.secondaryTint,
    trackKey: Any? = null,
    onHoldForwardStep: ((holdElapsedMs: Long) -> Unit)? = null,
    onHoldSeekActiveChanged: ((active: Boolean, speedMultiplier: Float) -> Unit)? = null
) {
    OniSkipButton(
        icon = Icons.Filled.SkipNext,
        contentDescription = if (onHoldForwardStep != null) "Next track. Hold to fast-forward" else "Next track",
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        size = size,
        tint = tint,
        trackKey = trackKey,
        onHoldSeekStep = onHoldForwardStep,
        onHoldSeekActiveChanged = onHoldSeekActiveChanged
    )
}
