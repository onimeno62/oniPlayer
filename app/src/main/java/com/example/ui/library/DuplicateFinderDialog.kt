package com.example.ui.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.entity.SongEntity
import com.example.ui.screens.formatDuration
import com.example.ui.theme.OniSkin
import com.example.utils.DuplicateFinder

/**
 * Read-only review dialog for likely duplicate tracks. Shows quality badges and file paths
 * and optionally selects extra copies for user review — never deletes automatically.
 */
@Composable
fun DuplicateFinderDialog(
    songs: List<SongEntity>,
    onSelectExtraCopies: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val groups = remember(songs) { DuplicateFinder.findDuplicates(songs) }
    val totalExtras = remember(groups) { groups.sumOf { it.extraSongs.size } }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OniSkin.colors.surface,
        titleContentColor = OniSkin.colors.textPrimary,
        textContentColor = OniSkin.colors.textSecondary,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = OniSkin.colors.primary)
                Column {
                    Text("Duplicate Finder", style = OniSkin.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (groups.isEmpty()) "No duplicates detected" else "${groups.size} groups • $totalExtras extra copies",
                        style = OniSkin.typography.caption,
                        color = OniSkin.colors.textSecondary
                    )
                }
            }
        },
        text = {
            if (groups.isEmpty()) {
                Text(
                    "Your library looks clean! No tracks share the same title, artist, and length.",
                    style = OniSkin.typography.bodyMedium,
                    color = OniSkin.colors.textSecondary
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(groups, key = { it.key }) { group ->
                        Surface(
                            shape = OniSkin.shapes.medium,
                            color = OniSkin.colors.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "${group.title} — ${group.artist}",
                                    style = OniSkin.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = OniSkin.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                group.songs.forEach { song ->
                                    val isKeep = song.id == group.suggestedKeepId
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (isKeep) {
                                            Icon(
                                                Icons.Default.CheckCircle,
                                                contentDescription = "Best copy",
                                                tint = OniSkin.colors.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${song.format.uppercase()} • ${song.bitrate} kbps • ${formatDuration(song.duration)}" +
                                                    if (isKeep) " (Best)" else "",
                                                style = OniSkin.typography.caption,
                                                fontWeight = if (isKeep) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (isKeep) OniSkin.colors.primary else OniSkin.colors.textPrimary
                                            )
                                            Text(
                                                song.filePath,
                                                style = OniSkin.typography.caption,
                                                color = OniSkin.colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (totalExtras > 0) {
                Button(
                    onClick = {
                        onSelectExtraCopies(groups.flatMap { g -> g.extraSongs.map { it.id } })
                        onDismiss()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("duplicate_select_extras_button")
                ) {
                    Text("Select extras ($totalExtras)")
                }
            } else {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Done")
                }
            }
        },
        dismissButton = {
            if (totalExtras > 0) {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Close")
                }
            }
        }
    )
}
