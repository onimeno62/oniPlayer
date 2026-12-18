package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.ImageNotSupported
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.SongEntity
import com.example.data.preferences.PlayerSettingsStore
import com.example.ui.library.LibraryInsightsAnalyzer
import com.example.ui.theme.OniSkin
import com.example.ui.viewmodel.MusicPlayerViewModel
import java.util.Locale

/** Library insights, cleanup finders, scan filters, and metadata management. */
@Composable
fun LibraryMetadataSettingsScreen(
    viewModel: MusicPlayerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val autoSearchArtistData by viewModel.autoSearchArtistData.collectAsStateWithLifecycle()
    val autoSearchWifiOnly by viewModel.autoSearchWifiOnly.collectAsStateWithLifecycle()
    val songs by viewModel.allSongs.collectAsStateWithLifecycle()
    val playerSettings by viewModel.playerSettings.collectAsStateWithLifecycle()

    val report = remember(songs) { LibraryInsightsAnalyzer.analyze(songs) }
    var showDuplicatesDialog by remember { mutableStateOf(false) }
    var showMissingArtDialog by remember { mutableStateOf(false) }
    var showMissingTagsDialog by remember { mutableStateOf(false) }
    var showExcludedFoldersDialog by remember { mutableStateOf(false) }
    var songToEdit by remember { mutableStateOf<SongEntity?>(null) }

    val totalDurationFormatted = remember(report.totalDurationMs) {
        val totalMin = report.totalDurationMs / 60_000L
        val hours = totalMin / 60L
        val mins = totalMin % 60L
        if (hours > 0L) "${hours}h ${mins}m" else "${mins}m"
    }
    val codecSummary = remember(report.codecBreakdown) {
        if (report.codecBreakdown.isEmpty()) "None"
        else report.codecBreakdown.take(4).joinToString(" · ") { "${it.first}: ${it.second}" }
    }

    SettingsPage(
        title = "Library & Metadata",
        subtitle = "Insights, scan filters, cleanup & online metadata",
        onBack = onBack,
        backButtonTestTag = "library_metadata_back_button"
    ) {
        item {
            SettingSection(
                title = "Library insights",
                description = "Read-only summary of your indexed collection."
            ) {
                SettingsInfoRow("Indexed tracks", "${report.totalTracks} ($totalDurationFormatted)")
                SettingDivider()
                SettingsInfoRow("Albums / Artists", "${report.albumCount} albums · ${report.artistCount} artists")
                SettingDivider()
                SettingsInfoRow("Quality split", "${report.losslessCount} lossless · ${report.lossyCount} lossy")
                SettingDivider()
                SettingsInfoRow("Top codecs", codecSummary)
                SettingDivider()
                SettingsInfoRow("Missing lyrics", "${report.missingLyricsCount}")
            }
        }

        item {
            SettingSection(
                title = "Cleanup finders",
                description = "Inspect potential duplicates or missing metadata safely. No files are modified automatically."
            ) {
                SettingsActionRow(
                    title = "Duplicate track finder",
                    description = if (report.duplicateGroups.isEmpty()) "No potential duplicates found"
                    else "${report.duplicateGroups.size} groups matching title, artist & duration (±3s)",
                    icon = Icons.Default.ContentCopy,
                    onClick = { showDuplicatesDialog = true },
                    testTag = "setting_find_duplicates"
                )
                SettingDivider()
                SettingsActionRow(
                    title = "Missing artwork finder",
                    description = "${report.missingArtworkSongs.size} tracks without cover art — tap to inspect or tag",
                    icon = Icons.Default.ImageNotSupported,
                    onClick = { showMissingArtDialog = true },
                    testTag = "setting_find_missing_art"
                )
                SettingDivider()
                SettingsActionRow(
                    title = "Missing tags finder",
                    description = "${report.missingTagsSongs.size} tracks missing artist, album, or title",
                    icon = Icons.Default.Tag,
                    onClick = { showMissingTagsDialog = true },
                    testTag = "setting_find_missing_tags"
                )
                SettingDivider()
                SettingsActionRow(
                    title = "Open Advanced Tag Suite",
                    description = "Batch edit metadata, lookup online tags, and rename files.",
                    icon = Icons.Default.EditNote,
                    enabled = songs.isNotEmpty(),
                    onClick = {
                        songToEdit = report.missingArtworkSongs.firstOrNull()
                            ?: report.missingTagsSongs.firstOrNull()
                            ?: songs.firstOrNull()
                    },
                    testTag = "setting_open_tag_suite"
                )
            }
        }

        item {
            SettingSection(
                title = "Scan filters & defaults",
                description = "Control which audio files are included when rescanning your device."
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Minimum track duration", style = OniSkin.typography.bodyLarge, color = OniSkin.colors.textPrimary)
                    Text("Skip short notifications, ringtones, or voice clips.", style = OniSkin.typography.bodySmall, color = OniSkin.colors.textSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    val durationPresets = listOf(0 to "Off", 15 to "15s", 30 to "30s", 60 to "60s")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        durationPresets.forEach { (secs, label) ->
                            FilterChip(
                                selected = playerSettings.minScanDurationSeconds == secs,
                                onClick = { PlayerSettingsStore.update(context, PlayerSettingsStore.MIN_SCAN_DURATION_SECONDS, secs) },
                                label = { Text(label) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("scan_min_dur_$secs")
                            )
                        }
                    }
                }
                SettingDivider()
                val excludedSummary = playerSettings.excludedFolders.trim().ifEmpty { "None" }
                SettingsActionRow(
                    title = "Excluded folders",
                    description = excludedSummary,
                    icon = Icons.Default.FolderOff,
                    onClick = { showExcludedFoldersDialog = true },
                    testTag = "setting_excluded_folders"
                )
                SettingDivider()
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Default library sort", style = OniSkin.typography.bodyLarge, color = OniSkin.colors.textPrimary)
                    Spacer(modifier = Modifier.height(8.dp))
                    val sortOptions = listOf(0 to "Title", 1 to "Artist", 2 to "Album", 3 to "Recent")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        sortOptions.forEach { (id, label) ->
                            FilterChip(
                                selected = playerSettings.libraryDefaultSort == id,
                                onClick = { PlayerSettingsStore.update(context, PlayerSettingsStore.LIBRARY_DEFAULT_SORT, id) },
                                label = { Text(label) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("library_sort_$id")
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingSection(
                title = "Search & scanning",
                description = "oniPlayer reads your music from Android's media index."
            ) {
                SettingsActionRow(
                    title = "Open Search",
                    description = "Jump to full library search and multi-criteria filters.",
                    icon = Icons.Default.Search,
                    onClick = { viewModel.openSearch() },
                    testTag = "setting_open_search"
                )
                SettingDivider()
                SettingsActionRow(
                    title = "Rescan music",
                    description = "Apply scan filters and pick up new, moved or retagged files.",
                    icon = Icons.Default.Refresh,
                    showChevron = false,
                    onClick = {
                        viewModel.rescanLibrary()
                        context.settingsToast("Scanning your music…")
                    },
                    testTag = "setting_rescan_library"
                )
                SettingDivider()
                SettingsActionRow(
                    title = "Storage permission",
                    description = "Check that oniPlayer can read your music files.",
                    icon = Icons.Default.FolderOpen,
                    onClick = {
                        context.launchFirstAvailable(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        )
                    },
                    testTag = "setting_library_permission"
                )
            }
        }

        item {
            SettingSection(
                title = "Online metadata",
                description = "Artist photos and bios fetched from the web."
            ) {
                SwitchSettingRow(
                    title = "Fetch artist info",
                    description = "Automatically look up artist images and biographies.",
                    checked = autoSearchArtistData,
                    onCheckedChange = viewModel::setAutoSearchArtistData,
                    testTag = "setting_auto_search_artist"
                )
                SettingDivider()
                SwitchSettingRow(
                    title = "Wi-Fi only",
                    description = "Never use mobile data for metadata and artwork downloads.",
                    checked = autoSearchWifiOnly,
                    onCheckedChange = viewModel::setAutoSearchWifiOnly,
                    enabled = autoSearchArtistData,
                    testTag = "setting_auto_search_wifi_only"
                )
            }
        }
    }

    if (showExcludedFoldersDialog) {
        var draft by remember(playerSettings.excludedFolders) { mutableStateOf(playerSettings.excludedFolders) }
        AlertDialog(
            onDismissRequest = { showExcludedFoldersDialog = false },
            containerColor = OniSkin.colors.surfaceElevated,
            title = { Text("Excluded folders", color = OniSkin.colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter folder names or path snippets separated by commas (for example: WhatsApp Audio, Recordings, Ringtones).",
                        style = OniSkin.typography.bodySmall,
                        color = OniSkin.colors.textSecondary
                    )
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("WhatsApp Audio, Call") },
                        singleLine = false,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("excluded_folders_input")
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    PlayerSettingsStore.update(context, PlayerSettingsStore.EXCLUDED_FOLDERS, draft.trim())
                    showExcludedFoldersDialog = false
                    context.settingsToast("Filter saved — tap Rescan music to apply")
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showExcludedFoldersDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDuplicatesDialog) {
        AlertDialog(
            onDismissRequest = { showDuplicatesDialog = false },
            containerColor = OniSkin.colors.surfaceElevated,
            title = { Text("Potential duplicates (${report.duplicateGroups.size})", color = OniSkin.colors.textPrimary) },
            text = {
                if (report.duplicateGroups.isEmpty()) {
                    Text("No tracks share the same title, artist, and duration (±3s).", color = OniSkin.colors.textSecondary)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(report.duplicateGroups, key = { it.key }) { group ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "${group.title} — ${group.artist}",
                                    style = OniSkin.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = OniSkin.colors.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                group.songs.forEach { s ->
                                    val fmt = LibraryInsightsAnalyzer.normalizedFormat(s)
                                    val dur = String.format(Locale.US, "%d:%02d", s.duration / 60_000L, (s.duration / 1000L) % 60L)
                                    Text(
                                        "$fmt · ${s.bitrate} kbps · $dur\n${s.filePath}",
                                        style = OniSkin.typography.caption,
                                        color = OniSkin.colors.textSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDuplicatesDialog = false }) { Text("Close") }
            }
        )
    }

    if (showMissingArtDialog) {
        SongInspectDialog(
            title = "Missing artwork (${report.missingArtworkSongs.size})",
            emptyMessage = "All indexed tracks have artwork URIs.",
            songs = report.missingArtworkSongs,
            onSelectSong = {
                showMissingArtDialog = false
                songToEdit = it
            },
            onDismiss = { showMissingArtDialog = false }
        )
    }

    if (showMissingTagsDialog) {
        SongInspectDialog(
            title = "Missing core tags (${report.missingTagsSongs.size})",
            emptyMessage = "All indexed tracks have title, artist, and album tags.",
            songs = report.missingTagsSongs,
            onSelectSong = {
                showMissingTagsDialog = false
                songToEdit = it
            },
            onDismiss = { showMissingTagsDialog = false }
        )
    }

    songToEdit?.let { target ->
        TagEditorDialog(
            song = target,
            viewModel = viewModel,
            onDismiss = { songToEdit = null }
        )
    }
}

@Composable
private fun SongInspectDialog(
    title: String,
    emptyMessage: String,
    songs: List<SongEntity>,
    onSelectSong: (SongEntity) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OniSkin.colors.surfaceElevated,
        title = { Text(title, color = OniSkin.colors.textPrimary) },
        text = {
            if (songs.isEmpty()) {
                Text(emptyMessage, color = OniSkin.colors.textSecondary)
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(songs.take(80), key = { it.id }) { song ->
                        Surface(
                            onClick = { onSelectSong(song) },
                            color = OniSkin.colors.surface,
                            shape = OniSkin.shapes.small,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(song.displayTitle.ifBlank { "Untitled" }, style = OniSkin.typography.bodyMedium, color = OniSkin.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(song.displayArtist.ifBlank { "Unknown Artist" }, style = OniSkin.typography.caption, color = OniSkin.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("Edit", style = OniSkin.typography.labelMedium, color = OniSkin.colors.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (songs.size > 80) {
                        item {
                            Text("Showing first 80 of ${songs.size} tracks.", style = OniSkin.typography.caption, color = OniSkin.colors.textTertiary)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
