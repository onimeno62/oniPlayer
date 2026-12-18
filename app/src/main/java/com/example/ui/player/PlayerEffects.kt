package com.example.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalReduceMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private fun xToProgress(x: Float, width: Float, isRtl: Boolean): Float {
    val safeWidth = width.coerceAtLeast(1f)
    val raw = (x / safeWidth).coerceIn(0f, 1f)
    return if (isRtl) 1f - raw else raw
}

private fun progressToX(progress: Float, width: Float, isRtl: Boolean, inset: Float = 0f): Float {
    val usable = (width - inset * 2f).coerceAtLeast(1f)
    val clamped = progress.coerceIn(0f, 1f)
    return if (isRtl) width - inset - usable * clamped else inset + usable * clamped
}

private fun Modifier.scrubGesture(
    enabled: Boolean,
    isRtl: Boolean,
    onDragStart: () -> Unit,
    onDragProgress: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onDragCancel: () -> Unit,
    onTapProgress: (Float) -> Unit
): Modifier {
    if (!enabled) return this
    return this
        .pointerInput(isRtl, enabled) {
            detectTapGestures { offset ->
                onTapProgress(xToProgress(offset.x, size.width.toFloat(), isRtl))
            }
        }
        .pointerInput(isRtl, enabled) {
            var latestFraction = 0f
            detectHorizontalDragGestures(
                onDragStart = { offset ->
                    latestFraction = xToProgress(offset.x, size.width.toFloat(), isRtl)
                    onDragStart()
                    onDragProgress(latestFraction)
                },
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    latestFraction = xToProgress(change.position.x, size.width.toFloat(), isRtl)
                    onDragProgress(latestFraction)
                },
                onDragEnd = { onDragEnd(latestFraction) },
                onDragCancel = { onDragCancel() }
            )
        }
}

@Composable
private fun rememberScrubState(
    externalProgress: Float,
    onProgressChange: (Float) -> Unit,
    onDraggingChange: ((Boolean, Float) -> Unit)?
): Triple<Float, Boolean, ScrubCallbacks> {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(externalProgress) }

    val callbacks = remember(onProgressChange, onDraggingChange) {
        ScrubCallbacks(
            onStart = {
                isDragging = true
            },
            onProgress = { f ->
                dragFraction = f
                onDraggingChange?.invoke(true, f)
            },
            onEnd = { f ->
                isDragging = false
                dragFraction = f
                onDraggingChange?.invoke(false, f)
                onProgressChange(f)
            },
            onCancel = {
                isDragging = false
                onDraggingChange?.invoke(false, dragFraction)
            },
            onTap = { f ->
                dragFraction = f
                onProgressChange(f)
            }
        )
    }

    val displayed = (if (isDragging) dragFraction else externalProgress).coerceIn(0f, 1f)
    return Triple(displayed, isDragging, callbacks)
}

private class ScrubCallbacks(
    val onStart: () -> Unit,
    val onProgress: (Float) -> Unit,
    val onEnd: (Float) -> Unit,
    val onCancel: () -> Unit,
    val onTap: (Float) -> Unit
)

/**
 * Modern sleek capsule slider with gradient active fill and glowing expanding thumb.
 */
@Composable
fun ModernSleekSeekBar(
    progress: Float,
    onProgressChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPlaying: Boolean = true,
    activeColor: Color = Color.White,
    secondaryColor: Color = activeColor,
    inactiveColor: Color = Color.White.copy(alpha = 0.24f),
    thumbColor: Color = Color.White,
    onDraggingChange: ((Boolean, Float) -> Unit)? = null
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val (displayProgress, isDragging, scrub) = rememberScrubState(progress, onProgressChange, onDraggingChange)

    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 7.dp else 4.5.dp,
        animationSpec = spring(stiffness = 500f),
        label = "sleek_track_height"
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (isDragging) 9.dp else if (isPlaying) 6.5.dp else 5.5.dp,
        animationSpec = spring(stiffness = 500f),
        label = "sleek_thumb_radius"
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (isDragging) 0.42f else if (isPlaying) 0.22f else 0.08f,
        animationSpec = tween(220),
        label = "sleek_halo_alpha"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .scrubGesture(enabled, isRtl, scrub.onStart, scrub.onProgress, scrub.onEnd, scrub.onCancel, scrub.onTap)
    ) {
        val centerY = size.height / 2f
        val inset = 10.dp.toPx()
        val trackH = trackHeight.toPx()
        val top = centerY - trackH / 2f
        val corner = CornerRadius(trackH / 2f, trackH / 2f)
        val thumbX = progressToX(displayProgress, size.width, isRtl, inset)
        val startX = if (isRtl) size.width - inset else inset
        val endX = if (isRtl) inset else size.width - inset

        // Inactive capsule track
        drawRoundRect(
            color = inactiveColor,
            topLeft = Offset(inset, top),
            size = Size((size.width - inset * 2f).coerceAtLeast(1f), trackH),
            cornerRadius = corner
        )

        // Active gradient fill + soft glow
        val activeLeft = minOf(startX, thumbX)
        val activeWidth = abs(thumbX - startX)
        if (activeWidth > 0.5f) {
            val activeBrush = Brush.horizontalGradient(
                colors = if (isRtl) listOf(secondaryColor, activeColor) else listOf(activeColor, secondaryColor),
                startX = activeLeft,
                endX = activeLeft + activeWidth
            )
            // Ambient glow behind active track
            drawRoundRect(
                color = activeColor.copy(alpha = if (isDragging) 0.28f else 0.14f),
                topLeft = Offset(activeLeft, top - 3.dp.toPx()),
                size = Size(activeWidth, trackH + 6.dp.toPx()),
                cornerRadius = CornerRadius(trackH, trackH)
            )
            drawRoundRect(
                brush = activeBrush,
                topLeft = Offset(activeLeft, top),
                size = Size(activeWidth, trackH),
                cornerRadius = corner
            )
        }

        // Thumb halo
        val tRadius = thumbRadius.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(activeColor.copy(alpha = haloAlpha), Color.Transparent),
                center = Offset(thumbX, centerY),
                radius = tRadius * 2.5f
            ),
            radius = tRadius * 2.5f,
            center = Offset(thumbX, centerY)
        )
        // Tactile thumb with crisp accent ring
        drawCircle(
            color = activeColor,
            radius = tRadius + 1.5.dp.toPx(),
            center = Offset(thumbX, centerY)
        )
        drawCircle(
            color = thumbColor,
            radius = (tRadius - 1.dp.toPx()).coerceAtLeast(2.dp.toPx()),
            center = Offset(thumbX, centerY)
        )
        // Keep unused endX reference tidy for clarity
        if (endX < -1f) Unit
    }
}

/**
 * Material 3 Expressive-inspired dual-layer fluid wave seek bar.
 * Flows smoothly while playing and settles into a calm line when paused.
 */
@Composable
fun WavySeekBar(
    progress: Float,
    onProgressChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPlaying: Boolean = true,
    activeColor: Color = Color.White,
    secondaryColor: Color = activeColor,
    inactiveColor: Color = Color.White.copy(alpha = 0.24f),
    onDraggingChange: ((Boolean, Float) -> Unit)? = null
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reduceMotion = LocalReduceMotion.current
    val (displayProgress, isDragging, scrub) = rememberScrubState(progress, onProgressChange, onDraggingChange)

    val phase = if (isPlaying && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "wavy_seek")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
            label = "wave_offset"
        )
        animated
    } else 0f

    val amplitudeFactor by animateFloatAsState(
        targetValue = when {
            isDragging -> 1.25f
            isPlaying && !reduceMotion -> 1f
            else -> 0.15f
        },
        animationSpec = tween(380),
        label = "wave_amp_factor"
    )
    val knobHeight by animateDpAsState(
        targetValue = if (isDragging) 24.dp else 18.dp,
        animationSpec = spring(stiffness = 500f),
        label = "wavy_knob_h"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .scrubGesture(enabled, isRtl, scrub.onStart, scrub.onProgress, scrub.onEnd, scrub.onCancel, scrub.onTap)
    ) {
        val centerY = size.height / 2f
        val inset = 10.dp.toPx()
        val thumbX = progressToX(displayProgress, size.width, isRtl, inset)
        val startX = if (isRtl) size.width - inset else inset
        val endX = if (isRtl) inset else size.width - inset
        val gap = 6.dp.toPx()

        // Inactive sleek hairline with playhead gap
        val inactiveStart = if (isRtl) endX else minOf(endX, thumbX + gap)
        val inactiveEnd = if (isRtl) maxOf(endX, thumbX - gap) else endX
        if (inactiveEnd - inactiveStart > 2f) {
            drawLine(
                color = inactiveColor,
                start = Offset(inactiveStart, centerY),
                end = Offset(inactiveEnd, centerY),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Subtle end cap dot
            drawCircle(
                color = inactiveColor.copy(alpha = (inactiveColor.alpha + 0.35f).coerceAtMost(0.9f)),
                radius = 2.5.dp.toPx(),
                center = Offset(endX, centerY)
            )
        }

        // Active dual-layer wave
        val activeLeft = minOf(startX, thumbX)
        val activeRight = maxOf(startX, thumbX)
        if (activeRight - activeLeft > 2f) {
            val amplitude = 4.6.dp.toPx() * amplitudeFactor
            val freq = 0.065f
            val waveBrush = Brush.horizontalGradient(
                colors = if (isRtl) listOf(secondaryColor, activeColor) else listOf(activeColor, secondaryColor),
                startX = activeLeft,
                endX = activeRight
            )

            // Subtle echo harmonic wave for depth
            val echoPath = Path()
            val primaryPath = Path()
            val step = 3f
            var x = activeLeft
            var first = true
            while (x <= activeRight) {
                val distNorm = ((x - activeLeft) / (activeRight - activeLeft).coerceAtLeast(1f))
                val edgeTaper = sin(distNorm.coerceIn(0f, 1f) * PI).toFloat().coerceAtLeast(0.2f)
                val yPrimary = centerY + sin(x * freq + phase) * amplitude * edgeTaper
                val yEcho = centerY + sin(x * freq * 0.85f - phase * 0.7f + 1.2f) * amplitude * 0.55f * edgeTaper
                if (first) {
                    primaryPath.moveTo(x, yPrimary)
                    echoPath.moveTo(x, yEcho)
                    first = false
                } else {
                    primaryPath.lineTo(x, yPrimary)
                    echoPath.lineTo(x, yEcho)
                }
                x += step
            }
            if (x - step < activeRight) {
                primaryPath.lineTo(activeRight, centerY)
                echoPath.lineTo(activeRight, centerY)
            }

            drawPath(
                path = echoPath,
                color = secondaryColor.copy(alpha = 0.28f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Soft outer glow
            drawPath(
                path = primaryPath,
                brush = waveBrush,
                alpha = if (isDragging) 0.34f else 0.20f,
                style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Crisp primary wave
            drawPath(
                path = primaryPath,
                brush = waveBrush,
                style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Playhead pill handle
        val pillW = if (isDragging) 5.5.dp.toPx() else 4.dp.toPx()
        val pillH = knobHeight.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(activeColor.copy(alpha = if (isDragging) 0.4f else 0.2f), Color.Transparent),
                center = Offset(thumbX, centerY),
                radius = 16.dp.toPx()
            ),
            radius = 16.dp.toPx(),
            center = Offset(thumbX, centerY)
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(thumbX - pillW / 2f, centerY - pillH / 2f),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(pillW / 2f, pillW / 2f)
        )
        drawRoundRect(
            color = activeColor,
            topLeft = Offset(thumbX - pillW / 2f, centerY - pillH / 2f),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(pillW / 2f, pillW / 2f),
            style = Stroke(width = 1.dp.toPx())
        )
    }
}

/**
 * Refined rhythmic dot-to-solid seek bar where inactive dots gently swell near the playhead.
 */
@Composable
fun DotLineSeekBar(
    progress: Float,
    onProgressChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPlaying: Boolean = true,
    activeColor: Color = Color.White,
    secondaryColor: Color = activeColor,
    inactiveColor: Color = Color.White.copy(alpha = 0.28f),
    onDraggingChange: ((Boolean, Float) -> Unit)? = null
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val (displayProgress, isDragging, scrub) = rememberScrubState(progress, onProgressChange, onDraggingChange)

    val knobRadius by animateDpAsState(
        targetValue = if (isDragging) 8.5.dp else 6.dp,
        animationSpec = spring(stiffness = 500f),
        label = "dot_knob_r"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .scrubGesture(enabled, isRtl, scrub.onStart, scrub.onProgress, scrub.onEnd, scrub.onCancel, scrub.onTap)
    ) {
        val centerY = size.height / 2f
        val inset = 10.dp.toPx()
        val thumbX = progressToX(displayProgress, size.width, isRtl, inset)
        val startX = if (isRtl) size.width - inset else inset
        val spacing = 11.dp.toPx()

        // Draw rhythmic dots across the inactive segment, swelling softly near the playhead
        var dotX = inset
        while (dotX <= size.width - inset) {
            val isInactive = if (isRtl) dotX < thumbX - 4.dp.toPx() else dotX > thumbX + 4.dp.toPx()
            if (isInactive) {
                val dist = abs(dotX - thumbX)
                val proximity = (1f - (dist / (spacing * 3.5f))).coerceIn(0f, 1f)
                val radius = (2.1.dp.toPx() + proximity * 1.4.dp.toPx())
                drawCircle(
                    color = inactiveColor.copy(alpha = (inactiveColor.alpha + proximity * 0.35f).coerceAtMost(0.95f)),
                    radius = radius,
                    center = Offset(dotX, centerY)
                )
            }
            dotX += spacing
        }

        // Active solid gradient bar with subtle highlight sheen
        val activeLeft = minOf(startX, thumbX)
        val activeWidth = abs(thumbX - startX)
        if (activeWidth > 1f) {
            val barH = if (isDragging) 6.dp.toPx() else 4.5.dp.toPx()
            val brush = Brush.horizontalGradient(
                colors = if (isRtl) listOf(secondaryColor, activeColor) else listOf(activeColor, secondaryColor),
                startX = activeLeft,
                endX = activeLeft + activeWidth
            )
            drawRoundRect(
                color = activeColor.copy(alpha = if (isDragging) 0.28f else 0.16f),
                topLeft = Offset(activeLeft, centerY - barH),
                size = Size(activeWidth, barH * 2f),
                cornerRadius = CornerRadius(barH, barH)
            )
            drawRoundRect(
                brush = brush,
                topLeft = Offset(activeLeft, centerY - barH / 2f),
                size = Size(activeWidth, barH),
                cornerRadius = CornerRadius(barH / 2f, barH / 2f)
            )
        }

        // Scrubber diamond/circle halo
        val r = knobRadius.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(activeColor.copy(alpha = if (isDragging) 0.45f else if (isPlaying) 0.24f else 0.10f), Color.Transparent),
                center = Offset(thumbX, centerY),
                radius = r * 2.6f
            ),
            radius = r * 2.6f,
            center = Offset(thumbX, centerY)
        )
        drawCircle(color = activeColor, radius = r + 1.5.dp.toPx(), center = Offset(thumbX, centerY))
        drawCircle(color = Color.White, radius = (r - 1.2.dp.toPx()).coerceAtLeast(2.dp.toPx()), center = Offset(thumbX, centerY))
    }
}

/**
 * Symmetrical 32-bar studio audio waveform seek bar reacting smoothly to live beatEnergy.
 */
@Composable
fun AudioSpectrumSeekBar(
    progress: Float,
    onProgressChange: (Float) -> Unit,
    beatEnergy: Float = 0.5f,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPlaying: Boolean = true,
    activeColor: Color = Color.White,
    secondaryColor: Color = activeColor,
    inactiveColor: Color = Color.White.copy(alpha = 0.24f),
    onDraggingChange: ((Boolean, Float) -> Unit)? = null
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reduceMotion = LocalReduceMotion.current
    val (displayProgress, isDragging, scrub) = rememberScrubState(progress, onProgressChange, onDraggingChange)

    val phase = if (isPlaying && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "spectrum_seek")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
            label = "spectrum_phase"
        )
        animated
    } else 0f

    val energy by animateFloatAsState(
        targetValue = if (isPlaying) (0.45f + beatEnergy.coerceIn(0f, 1f) * 0.55f) else 0.55f,
        animationSpec = tween(180),
        label = "spectrum_energy"
    )

    // Precomputed organic musical waveform envelope (32 bars)
    val envelope = remember {
        FloatArray(32) { i ->
            val t = i / 31f
            val arch = 0.35f + 0.65f * sin(t * PI).toFloat()
            val detail = 0.55f + 0.45f * abs(sin(i * 1.15f + 0.4f) * sin(i * 0.47f + 1.1f))
            (arch * detail).coerceIn(0.22f, 1f)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .scrubGesture(enabled, isRtl, scrub.onStart, scrub.onProgress, scrub.onEnd, scrub.onCancel, scrub.onTap)
    ) {
        val barCount = envelope.size
        val inset = 8.dp.toPx()
        val usableWidth = (size.width - inset * 2f).coerceAtLeast(1f)
        val slotW = usableWidth / barCount
        val barW = (slotW * 0.58f).coerceAtLeast(2.dp.toPx())
        val centerY = size.height / 2f
        val maxBarH = size.height * 0.78f
        val thumbX = progressToX(displayProgress, size.width, isRtl, inset)

        val activeBrush = Brush.verticalGradient(
            colors = listOf(secondaryColor, activeColor, secondaryColor.copy(alpha = 0.85f)),
            startY = centerY - maxBarH / 2f,
            endY = centerY + maxBarH / 2f
        )

        for (i in 0 until barCount) {
            val barCenterX = inset + i * slotW + slotW / 2f
            val isPlayed = if (isRtl) barCenterX >= thumbX else barCenterX <= thumbX
            val distFromHead = abs(barCenterX - thumbX)
            val headBoost = if (isDragging) (1f - (distFromHead / 26.dp.toPx())).coerceIn(0f, 1f) * 0.32f else 0f

            val motionWave = if (isPlaying && !reduceMotion && isPlayed) {
                0.78f + 0.22f * sin(phase * 2f + i * 0.65f)
            } else 1f

            val heightFraction = (envelope[i] * (if (isPlayed) energy else 0.72f) * motionWave + headBoost).coerceIn(0.14f, 1f)
            val barH = maxBarH * heightFraction

            if (isPlayed) {
                drawRoundRect(
                    brush = activeBrush,
                    topLeft = Offset(barCenterX - barW / 2f, centerY - barH / 2f),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            } else {
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(barCenterX - barW / 2f, centerY - barH / 2f),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }
        }

        // Crisp glowing playhead needle
        val needleH = if (isDragging) size.height * 0.94f else size.height * 0.74f
        drawRoundRect(
            color = activeColor.copy(alpha = if (isDragging) 0.38f else 0.20f),
            topLeft = Offset(thumbX - 4.dp.toPx(), centerY - needleH / 2f),
            size = Size(8.dp.toPx(), needleH),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(thumbX - 1.5.dp.toPx(), centerY - needleH / 2f),
            size = Size(3.dp.toPx(), needleH),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
        )
    }
}

/**
 * Architectural liquid-glass capsule seek bar with animated specular shimmer while playing.
 */
@Composable
fun GlowRailSeekBar(
    progress: Float,
    onProgressChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPlaying: Boolean = true,
    activeColor: Color = Color.White,
    secondaryColor: Color = activeColor,
    inactiveColor: Color = Color.White.copy(alpha = 0.2f),
    onDraggingChange: ((Boolean, Float) -> Unit)? = null
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reduceMotion = LocalReduceMotion.current
    val (displayProgress, isDragging, scrub) = rememberScrubState(progress, onProgressChange, onDraggingChange)

    val shimmerProgress = if (isPlaying && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "glow_rail_shimmer")
        val animated by transition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
            label = "shimmer_x"
        )
        animated
    } else -1f

    val railHeight by animateDpAsState(
        targetValue = if (isDragging) 14.dp else 10.dp,
        animationSpec = spring(stiffness = 480f),
        label = "glow_rail_h"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .scrubGesture(enabled, isRtl, scrub.onStart, scrub.onProgress, scrub.onEnd, scrub.onCancel, scrub.onTap)
    ) {
        val inset = 8.dp.toPx()
        val centerY = size.height / 2f
        val barH = railHeight.toPx()
        val top = centerY - barH / 2f
        val trackW = (size.width - inset * 2f).coerceAtLeast(1f)
        val corner = CornerRadius(barH / 2f, barH / 2f)
        val thumbX = progressToX(displayProgress, size.width, isRtl, inset)
        val startX = if (isRtl) size.width - inset else inset

        // Outer glass track
        drawRoundRect(
            color = inactiveColor.copy(alpha = 0.45f),
            topLeft = Offset(inset, top),
            size = Size(trackW, barH),
            cornerRadius = corner
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.14f),
            topLeft = Offset(inset, top),
            size = Size(trackW, barH),
            cornerRadius = corner,
            style = Stroke(width = 1.dp.toPx())
        )

        val activeLeft = minOf(startX, thumbX)
        val activeRight = maxOf(startX, thumbX)
        val activeW = activeRight - activeLeft
        if (activeW > 1f) {
            // Glow bloom beneath fill
            drawRoundRect(
                color = activeColor.copy(alpha = if (isDragging) 0.36f else 0.22f),
                topLeft = Offset(activeLeft, top - 3.dp.toPx()),
                size = Size(activeW, barH + 6.dp.toPx()),
                cornerRadius = CornerRadius(barH, barH)
            )
            val fillBrush = Brush.horizontalGradient(
                colors = if (isRtl) listOf(secondaryColor, activeColor) else listOf(activeColor, secondaryColor),
                startX = activeLeft,
                endX = activeRight
            )
            drawRoundRect(
                brush = fillBrush,
                topLeft = Offset(activeLeft, top),
                size = Size(activeW, barH),
                cornerRadius = corner
            )
            // Subtle glass top highlight
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.35f), Color.Transparent),
                    startY = top,
                    endY = centerY
                ),
                topLeft = Offset(activeLeft, top),
                size = Size(activeW, barH / 2f),
                cornerRadius = corner
            )
            // Animated specular shimmer sweeping across played region
            if (shimmerProgress >= -0.35f) {
                val sheenX = activeLeft + activeW * shimmerProgress
                val sheenW = (activeW * 0.38f).coerceIn(28.dp.toPx(), 110.dp.toPx())
                clipRect(left = activeLeft, top = top, right = activeRight, bottom = top + barH) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.38f), Color.Transparent),
                            startX = sheenX - sheenW / 2f,
                            endX = sheenX + sheenW / 2f
                        ),
                        topLeft = Offset(sheenX - sheenW / 2f, top),
                        size = Size(sheenW, barH)
                    )
                }
            }
        }

        // Integrated playhead pill
        val handleR = if (isDragging) 9.dp.toPx() else 6.dp.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = if (isDragging) 0.55f else 0.25f), Color.Transparent),
                center = Offset(thumbX, centerY),
                radius = handleR * 2.1f
            ),
            radius = handleR * 2.1f,
            center = Offset(thumbX, centerY)
        )
        drawCircle(
            color = Color.White,
            radius = handleR,
            center = Offset(thumbX, centerY)
        )
        drawCircle(
            color = activeColor,
            radius = handleR * 0.42f,
            center = Offset(thumbX, centerY)
        )
    }
}

@Composable
fun LyricLineDisplay(lyric: String, lineCount: Int = 2, modifier: Modifier = Modifier, alpha: Float = 1f) {
    Column(modifier = modifier) {
        lyric.lines().take(lineCount.coerceAtLeast(1)).forEach { line ->
            Text(
                text = line,
                color = Color.White.copy(alpha = alpha),
                fontSize = 14.sp
            )
        }
    }
}
