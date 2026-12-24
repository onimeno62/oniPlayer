package com.example.ui.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.library.components.ListeningStatsUi
import com.example.ui.theme.OniSkin

/**
 * Full offline Listening Insights sheet with top album/genre, streak, most-played track,
 * and one-tap PNG summary card sharing.
 */
@Composable
fun ListeningInsightsDialog(
    stats: ListeningStatsUi,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = OniSkin.colors
    val primaryArgb = colors.primary.toArgb()
    val bgArgb = colors.background.toArgb()
    val surfaceArgb = colors.surface.toArgb()
    val textPrimaryArgb = colors.textPrimary.toArgb()
    val textSecondaryArgb = colors.textSecondary.toArgb()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = {
            Column {
                Text("Listening Insights", style = OniSkin.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "${stats.totalListening} • ${stats.totalPlays} total plays",
                    style = OniSkin.typography.caption,
                    color = colors.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InsightRow("Top Artist", stats.topArtist ?: "None yet")
                InsightRow("Top Album", stats.topAlbum ?: "None yet")
                InsightRow("Top Genre", stats.topGenre ?: "None yet")
                InsightRow("Most Played", stats.mostPlayedTrack ?: "None yet")
                InsightRow("Active This Week", "${stats.tracksThisWeek} tracks")
                InsightRow("Unique Tracks Played", "${stats.uniqueTracksPlayed} tracks")
                InsightRow(
                    "Listening Streak",
                    "${stats.currentStreakDays} day${if (stats.currentStreakDays == 1) "" else "s"}"
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    ListeningSummaryCardRenderer.shareSummaryCard(
                        context = context,
                        stats = stats,
                        primaryColor = primaryArgb,
                        backgroundColor = bgArgb,
                        surfaceColor = surfaceArgb,
                        textPrimaryColor = textPrimaryArgb,
                        textSecondaryColor = textSecondaryArgb
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("insights_share_card_button")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share card")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Done")
            }
        }
    )
}

@Composable
private fun InsightRow(label: String, value: String) {
    Surface(
        shape = OniSkin.shapes.medium,
        color = OniSkin.colors.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = OniSkin.typography.caption, color = OniSkin.colors.textSecondary)
            Text(
                value,
                style = OniSkin.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = OniSkin.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
