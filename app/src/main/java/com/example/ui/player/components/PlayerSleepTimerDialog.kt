package com.example.ui.player.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.playback.SleepTimerMode
import com.example.ui.components.surface.OniSurface
import com.example.ui.components.surface.OniSurfaceVariant
import com.example.ui.theme.OniSkin

@Composable
fun PlayerSleepTimerDialog(
    isTimerRunning: Boolean,
    minutesLeft: Int,
    timerMode: SleepTimerMode = SleepTimerMode.DURATION,
    fadeOutSeconds: Int = 30,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit = {},
    onSelectFinishQueue: () -> Unit = {},
    onExtend5Min: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val options = listOf(5, 15, 30, 45, 60)
    val statusText = when {
        !isTimerRunning -> "Stops playback after duration, track, or queue"
        timerMode == SleepTimerMode.END_OF_TRACK -> "Stopping after current track"
        timerMode == SleepTimerMode.FINISH_QUEUE -> "Stopping when queue finishes"
        else -> "Playback stops in $minutesLeft min" + if (fadeOutSeconds > 0) " · ${fadeOutSeconds}s fade" else ""
    }

    Dialog(onDismissRequest = onDismiss) {
        OniSurface(
            variant = OniSurfaceVariant.Elevated,
            shape = OniSkin.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 390.dp)
                .padding(OniSkin.spacing.sm)
                .testTag("player_sleep_timer_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = OniSkin.spacing.lg, vertical = OniSkin.spacing.md),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.Timer, contentDescription = null, tint = OniSkin.colors.primary, modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.height(OniSkin.spacing.xs))
                Text("Smart Sleep Timer", style = OniSkin.typography.titleMedium, fontWeight = FontWeight.Bold, color = OniSkin.colors.textPrimary)
                Spacer(modifier = Modifier.height(OniSkin.spacing.xxs))
                Text(
                    statusText,
                    style = OniSkin.typography.bodySmall,
                    color = if (isTimerRunning) OniSkin.colors.primary else OniSkin.colors.textSecondary
                )
                Spacer(modifier = Modifier.height(OniSkin.spacing.sm))

                options.chunked(3).forEach { rowOptions ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)) {
                        rowOptions.forEach { mins ->
                            val isSelected = isTimerRunning && timerMode == SleepTimerMode.DURATION && minutesLeft == mins
                            OniSurface(
                                variant = if (isSelected) OniSurfaceVariant.Elevated else OniSurfaceVariant.Soft,
                                shape = OniSkin.shapes.medium,
                                onClick = { onSelectMinutes(mins); onDismiss() },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .semantics { selected = isSelected }
                            ) {
                                Box(modifier = Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                                    Text("${mins}m", style = OniSkin.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (isSelected) OniSkin.colors.primary else OniSkin.colors.textPrimary)
                                }
                            }
                        }
                        repeat(3 - rowOptions.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                    Spacer(modifier = Modifier.height(OniSkin.spacing.xs))
                }

                // Smart track/queue stop modes
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)) {
                    val endSelected = isTimerRunning && timerMode == SleepTimerMode.END_OF_TRACK
                    OniSurface(
                        variant = if (endSelected) OniSurfaceVariant.Elevated else OniSurfaceVariant.Soft,
                        shape = OniSkin.shapes.medium,
                        onClick = { onSelectEndOfTrack(); onDismiss() },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("sleep_end_of_track")
                            .semantics { selected = endSelected }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (endSelected) OniSkin.colors.primary else OniSkin.colors.textSecondary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("End of track", style = OniSkin.typography.caption, fontWeight = FontWeight.Bold, color = if (endSelected) OniSkin.colors.primary else OniSkin.colors.textPrimary)
                        }
                    }

                    val queueSelected = isTimerRunning && timerMode == SleepTimerMode.FINISH_QUEUE
                    OniSurface(
                        variant = if (queueSelected) OniSurfaceVariant.Elevated else OniSurfaceVariant.Soft,
                        shape = OniSkin.shapes.medium,
                        onClick = { onSelectFinishQueue(); onDismiss() },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("sleep_finish_queue")
                            .semantics { selected = queueSelected }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.QueueMusic, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (queueSelected) OniSkin.colors.primary else OniSkin.colors.textSecondary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Finish queue", style = OniSkin.typography.caption, fontWeight = FontWeight.Bold, color = if (queueSelected) OniSkin.colors.primary else OniSkin.colors.textPrimary)
                        }
                    }
                }

                if (isTimerRunning) {
                    Spacer(modifier = Modifier.height(OniSkin.spacing.sm))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)) {
                        FilledTonalButton(
                            onClick = { onExtend5Min(); onDismiss() },
                            shape = OniSkin.shapes.medium,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("sleep_extend_5m")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("+5 min", style = OniSkin.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onSelectMinutes(0); onDismiss() },
                            shape = OniSkin.shapes.medium,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = OniSkin.colors.error),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("sleep_turn_off")
                        ) {
                            Icon(Icons.Default.TimerOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Turn Off", style = OniSkin.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(OniSkin.spacing.xxs))
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)) {
                    Text("Close", style = OniSkin.typography.labelLarge, color = OniSkin.colors.textSecondary)
                }
            }
        }
    }
}
