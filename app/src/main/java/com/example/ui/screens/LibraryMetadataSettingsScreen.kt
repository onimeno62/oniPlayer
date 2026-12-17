package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.viewmodel.MusicPlayerViewModel

/** Library controls and metadata management. */
@Composable
fun LibraryMetadataSettingsScreen(
    viewModel: MusicPlayerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val autoSearchArtistData by viewModel.autoSearchArtistData.collectAsStateWithLifecycle()
    val autoSearchWifiOnly by viewModel.autoSearchWifiOnly.collectAsStateWithLifecycle()
    val songs by viewModel.allSongs.collectAsStateWithLifecycle()

    SettingsPage(
        title = "Library & Metadata",
        subtitle = "Search, scanning and online metadata",
        onBack = onBack,
        backButtonTestTag = "library_metadata_back_button"
    ) {
        item {
            SettingSection(
                title = "Search your library",
                description = "Search tracks, lyrics, audio formats, ratings, folders and metadata tags."
            ) {
                SettingsActionRow(
                    title = "Open Search",
                    description = "Jump to full library search and multi-criteria filters.",
                    icon = Icons.Default.Search,
                    onClick = { viewModel.openSearch() },
                    testTag = "setting_open_search"
                )
            }
        }

        item {
            SettingSection(
                title = "Music library",
                description = "oniPlayer reads your music from Android's media index."
            ) {
                SettingsInfoRow("Indexed songs", "${songs.size}")
                SettingDivider()
                SettingsActionRow(
                    title = "Rescan music",
                    description = "Pick up new, moved or retagged files.",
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
}
