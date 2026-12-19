package com.example.ui.player.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.preferences.PlaybackBookmark
import com.example.ui.screens.formatDuration
import com.example.ui.theme.OniSkin

/**
 * Dialog for viewing, adding, jumping to, and deleting timestamp bookmarks for the current track.
 */
@Composable
fun PlayerBookmarksDialog(
    songTitle: String,
    currentPositionMs: Long,
    bookmarks: List<PlaybackBookmark>,
    onAddBookmark: (String) -> Unit,
    onJumpToBookmark: (PlaybackBookmark) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var noteText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OniSkin.colors.surface,
        titleContentColor = OniSkin.colors.textPrimary,
        textContentColor = OniSkin.colors.textSecondary,
        title = {
            Column {
                Text("Bookmarks", style = OniSkin.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    songTitle,
                    style = OniSkin.typography.caption,
                    color = OniSkin.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note (optional)") },
                    placeholder = { Text("e.g. Guitar solo, chorus") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bookmark_note_input")
                )
                FilledTonalButton(
                    onClick = {
                        onAddBookmark(noteText)
                        noteText = ""
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("bookmark_add_button"),
                    shape = OniSkin.shapes.button
                ) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save at ${formatDuration(currentPositionMs)}")
                }

                if (bookmarks.isEmpty()) {
                    Text(
                        "No bookmarks saved for this track yet.",
                        style = OniSkin.typography.bodySmall,
                        color = OniSkin.colors.textSecondary,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(bookmarks, key = { it.id }) { bm ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        onJumpToBookmark(bm)
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = OniSkin.colors.primary
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            formatDuration(bm.positionMs),
                                            fontWeight = FontWeight.Bold,
                                            color = OniSkin.colors.primary
                                        )
                                        if (bm.note.isNotBlank()) {
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                bm.note,
                                                color = OniSkin.colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { onDeleteBookmark(bm.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete bookmark",
                                        tint = OniSkin.colors.error.copy(alpha = 0.8f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}
