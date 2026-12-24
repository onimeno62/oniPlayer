package com.example.ui.player.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Replay10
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
import com.example.data.preferences.PlaybackBookmark
import com.example.ui.screens.formatDuration
import com.example.ui.theme.OniSkin
import com.example.ui.viewmodel.MusicPlayerViewModel

/**
 * Compact quick-jump row for long mixes, live recordings, and audiobooks:
 * -15s / +15s skip chips, jump-to-bookmark chip, and sleep-timer resume pill.
 */
@Composable
fun PlayerBookmarksQuickBar(
    positionMs: Long,
    durationMs: Long,
    bookmarks: List<PlaybackBookmark>,
    sleepTimerResumePoint: MusicPlayerViewModel.SleepTimerResumePoint?,
    onSeek: (Long) -> Unit,
    onOpenBookmarks: (() -> Unit)?,
    onResumeFromSleepTimer: () -> Unit,
    onDismissSleepTimerResume: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (durationMs <= 0L && sleepTimerResumePoint == null) return
    val nextBookmark = bookmarks.sortedBy { it.positionMs }.firstOrNull { it.positionMs > positionMs + 1_000L }
        ?: bookmarks.sortedBy { it.positionMs }.lastOrNull()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (durationMs > 0L) {
            AssistChip(
                onClick = { onSeek((positionMs - 15_000L).coerceAtLeast(0L)) },
                leadingIcon = {
                    Icon(Icons.Default.Replay10, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = { Text("-15s", style = OniSkin.typography.caption, fontWeight = FontWeight.SemiBold) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("player_skip_back_15")
            )
            AssistChip(
                onClick = { onSeek((positionMs + 15_000L).coerceAtMost(durationMs)) },
                leadingIcon = {
                    Icon(Icons.Default.Forward10, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = { Text("+15s", style = OniSkin.typography.caption, fontWeight = FontWeight.SemiBold) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("player_skip_fwd_15")
            )
        }
        if (nextBookmark != null) {
            AssistChip(
                onClick = { onSeek(nextBookmark.positionMs) },
                leadingIcon = {
                    Icon(
                        Icons.Default.Bookmark,
                        contentDescription = null,
                        tint = OniSkin.colors.primary,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    val label = nextBookmark.note.takeIf { it.isNotBlank() }?.take(14)
                        ?: formatDuration(nextBookmark.positionMs)
                    Text(label, style = OniSkin.typography.caption, fontWeight = FontWeight.SemiBold)
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("player_bookmark_jump_chip")
            )
        } else if (onOpenBookmarks != null && durationMs > 0L) {
            AssistChip(
                onClick = onOpenBookmarks,
                leadingIcon = {
                    Icon(Icons.Default.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = { Text("Mark", style = OniSkin.typography.caption, fontWeight = FontWeight.SemiBold) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("player_bookmark_add_chip")
            )
        }
        if (sleepTimerResumePoint != null) {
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
                        "Resume ${formatDuration(sleepTimerResumePoint.positionMs)}",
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
}
