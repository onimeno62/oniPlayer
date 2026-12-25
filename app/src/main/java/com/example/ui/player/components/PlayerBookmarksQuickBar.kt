package com.example.ui.player.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.screens.formatDuration
import com.example.ui.theme.OniSkin
import com.example.ui.viewmodel.MusicPlayerViewModel

/**
 * Displays a compact sleep-timer resume pill only after a sleep timer pause occurs.
 * Renders nothing during normal playback to preserve clean vertical rhythm between
 * the progress scrubber and transport controls.
 */
@Composable
fun PlayerBookmarksQuickBar(
    sleepTimerResumePoint: MusicPlayerViewModel.SleepTimerResumePoint?,
    onResumeFromSleepTimer: () -> Unit,
    onDismissSleepTimerResume: () -> Unit,
    modifier: Modifier = Modifier
) {
    val resumePoint = sleepTimerResumePoint ?: return

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AssistChip(
            onClick = onResumeFromSleepTimer,
            leadingIcon = {
                Icon(
                    Icons.Default.History,
                    contentDescription = null,
                    tint = OniSkin.colors.primary,
                    modifier = Modifier.size(16.dp)
                )
            },
            trailingIcon = {
                IconButton(onClick = onDismissSleepTimerResume) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Dismiss sleep timer resume",
                        modifier = Modifier.size(16.dp)
                    )
                }
            },
            label = {
                Text(
                    "Resume ${formatDuration(resumePoint.positionMs)}",
                    style = OniSkin.typography.caption,
                    fontWeight = FontWeight.SemiBold
                )
            },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("player_sleep_resume_chip")
        )
    }
}

