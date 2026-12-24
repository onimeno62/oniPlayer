package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.imageLoader
import com.example.data.preferences.LyricsSettingsStore
import com.example.data.preferences.PlayerSettingsStore
import com.example.ui.theme.OniSkin
import com.example.ui.viewmodel.MusicPlayerViewModel
import com.example.ui.widgets.settings.WidgetSettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val REPO_URL = "https://github.com/onimeno62/oniPlayer"

// region Storage

@Composable
fun StorageSettingsScreen(
    viewModel: MusicPlayerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val songs by viewModel.allSongs.collectAsStateWithLifecycle()
    val playlists by viewModel.allPlaylists.collectAsStateWithLifecycle()
    val presets by viewModel.allPresets.collectAsStateWithLifecycle()

    val totalDurationMs = remember(songs) { songs.sumOf { it.duration } }
    val formattedDuration = remember(totalDurationMs) { formatDuration(totalDurationMs) }

    val losslessCount = remember(songs) {
        songs.count { s ->
            val p = s.filePath.lowercase(Locale.US)
            val f = s.format.lowercase(Locale.US)
            f in setOf("flac", "wav", "alac", "aiff", "dsf", "dff", "ape") ||
                p.endsWith(".flac") || p.endsWith(".wav") || p.endsWith(".alac")
        }
    }
    val missingArtCount = remember(songs) { songs.count { it.albumArtUri.isNullOrBlank() } }
    val missingLyricsCount = remember(songs) { songs.count { it.lyrics.isNullOrBlank() } }

    var refreshKey by remember { mutableIntStateOf(0) }
    var imageCacheBytes by remember { mutableStateOf(-1L) }
    var lyricsCacheBytes by remember { mutableStateOf(-1L) }
    var otherCacheBytes by remember { mutableStateOf(-1L) }
    var dbBytes by remember { mutableStateOf(-1L) }
    var clearing by remember { mutableStateOf(false) }
    var cleaningOrphans by remember { mutableStateOf(false) }
    var compactingDb by remember { mutableStateOf(false) }
    LaunchedEffect(refreshKey) {
        withContext(Dispatchers.IO) {
            val imgDir = File(context.cacheDir, "image_cache")
            val sharedLyricsDir = File(context.cacheDir, "shared_lyrics")
            val httpDir = File(context.cacheDir, "http_cache")
            val imgBytes = settingsDirSize(imgDir)
            val lyrBytes = settingsDirSize(sharedLyricsDir) + settingsDirSize(httpDir)
            val totalCache = settingsDirSize(context.cacheDir) + settingsDirSize(context.externalCacheDir)
            val dbSize = runCatching {
                context.databaseList().sumOf { name -> context.getDatabasePath(name)?.length() ?: 0L }
            }.getOrDefault(0L)
            imageCacheBytes = imgBytes
            lyricsCacheBytes = lyrBytes
            otherCacheBytes = (totalCache - imgBytes - lyrBytes).coerceAtLeast(0L)
            dbBytes = dbSize
        }
    }
    val totalCacheBytes = if (imageCacheBytes < 0 || lyricsCacheBytes < 0 || otherCacheBytes < 0) -1L else imageCacheBytes + lyricsCacheBytes + otherCacheBytes

    SettingsPage(
        title = "Storage & Cache",
        subtitle = "Library health, categorized cache usage, and cleanup",
        onBack = onBack,
        backButtonTestTag = "storage_back_button"
    ) {
        item {
            SettingSection(title = "Library", description = "What oniPlayer has indexed from your device.") {
                SettingsInfoRow("Songs", "${songs.size}")
                SettingDivider()
                SettingsInfoRow("Total listening time", formattedDuration)
                SettingDivider()
                SettingsInfoRow("Lossless / Lossy", "$losslessCount / ${(songs.size - losslessCount).coerceAtLeast(0)}")
                SettingDivider()
                SettingsInfoRow("Missing artwork", "$missingArtCount")
                SettingDivider()
                SettingsInfoRow("Missing lyrics", "$missingLyricsCount")
                SettingDivider()
                SettingsInfoRow("Playlists", "${playlists.size}")
                SettingDivider()
                SettingsInfoRow("Equalizer presets", "${presets.size}")
            }
        }
        item {
            SettingSection(
                title = "Storage breakdown",
                description = "Artwork thumbnails, shared/lyrics cache, temp files, and local library database."
            ) {
                SettingsInfoRow("Artwork thumbnails", if (imageCacheBytes < 0) "Calculating…" else formatSettingsBytes(imageCacheBytes))
                SettingDivider()
                SettingsInfoRow("Lyrics & metadata cache", if (lyricsCacheBytes < 0) "Calculating…" else formatSettingsBytes(lyricsCacheBytes))
                SettingDivider()
                SettingsInfoRow("Other temp cache", if (otherCacheBytes < 0) "Calculating…" else formatSettingsBytes(otherCacheBytes))
                SettingDivider()
                SettingsInfoRow("Total cache", if (totalCacheBytes < 0) "Calculating…" else formatSettingsBytes(totalCacheBytes))
                SettingDivider()
                SettingsInfoRow("Library database (healthy)", if (dbBytes < 0) "Calculating…" else formatSettingsBytes(dbBytes))
                SettingDivider()
                SettingsActionRow(
                    title = if (cleaningOrphans) "Cleaning thumbnails…" else "Clean orphaned thumbnails",
                    description = "Removes stale artwork and temporary shared lyric cards older than 7 days.",
                    icon = Icons.Default.CleaningServices,
                    showChevron = false,
                    enabled = !cleaningOrphans && !clearing,
                    onClick = {
                        cleaningOrphans = true
                        scope.launch {
                            val freedBytes = withContext(Dispatchers.IO) {
                                val cutoff = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
                                var freed = 0L
                                listOf(
                                    File(context.cacheDir, "image_cache"),
                                    File(context.cacheDir, "shared_lyrics")
                                ).forEach { dir ->
                                    if (dir.exists()) {
                                        dir.walkBottomUp().filter { it.isFile && it.lastModified() < cutoff }.forEach { f ->
                                            val len = f.length()
                                            if (runCatching { f.delete() }.getOrDefault(false)) freed += len
                                        }
                                    }
                                }
                                freed
                            }
                            cleaningOrphans = false
                            refreshKey++
                            context.settingsToast("Freed ${formatSettingsBytes(freedBytes)}")
                        }
                    },
                    testTag = "setting_clean_orphan_thumbnails"
                )
                SettingDivider()
                SettingsActionRow(
                    title = if (clearing) "Clearing…" else "Clear artwork & temp cache",
                    description = "Frees space without touching your music, playlists or settings.",
                    icon = Icons.Default.DeleteSweep,
                    showChevron = false,
                    enabled = !clearing,
                    onClick = {
                        clearing = true
                        scope.launch {
                            runCatching { context.imageLoader.memoryCache?.clear() }
                            withContext(Dispatchers.IO) {
                                runCatching { context.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
                                runCatching { context.externalCacheDir?.listFiles()?.forEach { it.deleteRecursively() } }
                            }
                            clearing = false
                            refreshKey++
                            context.settingsToast("Cache cleared")
                        }
                    },
                    testTag = "setting_clear_cache"
                )
                SettingDivider()
                SettingsActionRow(
                    title = if (compactingDb) "Compacting database…" else "Compact library database",
                    description = "Runs SQLite VACUUM to reclaim unused space and keep queries fast.",
                    icon = Icons.Default.Compress,
                    showChevron = false,
                    enabled = !compactingDb,
                    onClick = {
                        compactingDb = true
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    com.example.data.database.OniDatabase.getDatabase(context)
                                        .openHelper.writableDatabase.execSQL("VACUUM")
                                }.isSuccess
                            }
                            compactingDb = false
                            refreshKey++
                            context.settingsToast(if (ok) "Database compacted" else "Database compact skipped")
                        }
                    },
                    testTag = "setting_compact_db"
                )
            }
        }
        item {
            SettingSection(title = "Rebuild", description = "Re-read every audio file and refresh the library index.") {
                SettingsActionRow(
                    title = "Rescan library",
                    description = "Use after adding, moving or retagging files.",
                    icon = Icons.Default.Refresh,
                    showChevron = false,
                    onClick = {
                        viewModel.rescanLibrary()
                        context.settingsToast("Scanning your music…")
                    },
                    testTag = "setting_storage_rescan"
                )
            }
        }
    }
}

private fun settingsDirSize(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    return runCatching { dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)
}

private fun formatSettingsBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

// endregion

// region Backup & reset

@Composable
fun BackupSettingsScreen(
    viewModel: MusicPlayerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmReset by remember { mutableStateOf(false) }
    var restoreSettings by rememberSaveable { mutableStateOf(true) }
    var restoreAppearance by rememberSaveable { mutableStateOf(true) }
    var restoreLyrics by rememberSaveable { mutableStateOf(true) }
    var restoreWidgets by rememberSaveable { mutableStateOf(true) }
    var restorePresets by rememberSaveable { mutableStateOf(true) }
    var restorePlaylists by rememberSaveable { mutableStateOf(true) }
    var restoreSongMetadata by rememberSaveable { mutableStateOf(true) }
    var lastReport by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                val root = JSONObject()
                root.put("format", "oniPlayer-backup")
                root.put("version", com.example.data.backup.SongMetadataBackupCodec.BACKUP_VERSION_V3)
                root.put("createdAt", System.currentTimeMillis())
                root.put("playerSettings", PlayerSettingsStore.exportJson(context))
                root.put("appearanceSettings", viewModel.exportAppearanceJson())
                root.put("lyricsSettings", LyricsSettingsStore.exportJson(context))
                root.put("widgetSettings", WidgetSettingsStore.exportJson(context))

                val presetArray = JSONArray()
                viewModel.allPresets.value.filter { it.isCustom }.forEach { p ->
                    presetArray.put(
                        JSONObject()
                            .put("name", p.name)
                            .put("band60Hz", p.band60Hz.toDouble())
                            .put("band230Hz", p.band230Hz.toDouble())
                            .put("band910Hz", p.band910Hz.toDouble())
                            .put("band4kHz", p.band4kHz.toDouble())
                            .put("band14kHz", p.band14kHz.toDouble())
                            .put("bassBoost", p.bassBoost.toDouble())
                            .put("virtualizer", p.virtualizer.toDouble())
                    )
                }
                root.put("equalizerPresets", presetArray)

                val playlistArray = JSONArray()
                viewModel.allPlaylists.value.forEach { playlist ->
                    playlistArray.put(
                        JSONObject()
                            .put("name", playlist.name)
                            .put("songIds", JSONArray(parseBackupSongIds(playlist.songIdsJson)))
                    )
                }
                root.put("playlists", playlistArray)

                val songMetadataArray = viewModel.exportSongMetadataJson()
                root.put(com.example.data.backup.SongMetadataBackupCodec.KEY_SONG_METADATA, songMetadataArray)

                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(root.toString(2).toByteArray()) }
                        ?: error("Cannot open file")
                }
                "Exported full v3 backup (${presetArray.length()} custom EQ presets, ${playlistArray.length()} playlists, ${songMetadataArray.length()} song metadata records)"
            }
            val msg = result.getOrElse { "Backup failed: ${it.message ?: "error"}" }
            lastReport = msg
            context.settingsToast(if (result.isSuccess) "Full backup saved" else "Backup failed")
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: error("Cannot open file")
                }
                val root = JSONObject(text)
                require(root.optString("format") == "oniPlayer-backup") { "Not an oniPlayer backup" }
                val parts = mutableListOf<String>()

                if (restoreSettings) {
                    root.optJSONObject("playerSettings")?.let {
                        PlayerSettingsStore.importJson(context, it)
                        parts.add("playback/audio")
                    }
                }
                if (restoreAppearance) {
                    root.optJSONObject("appearanceSettings")?.let {
                        viewModel.importAppearanceJson(it)
                        parts.add("appearance")
                    }
                }
                if (restoreLyrics) {
                    root.optJSONObject("lyricsSettings")?.let {
                        LyricsSettingsStore.importJson(context, it)
                        parts.add("lyrics")
                    }
                }
                if (restoreWidgets) {
                    root.optJSONObject("widgetSettings")?.let {
                        WidgetSettingsStore.importJson(context, it)
                        com.example.ui.widgets.updater.WidgetUpdateManager.requestWithFollowUp(context)
                        parts.add("widgets")
                    }
                }
                if (restorePresets) {
                    val presetArray = root.optJSONArray("equalizerPresets") ?: JSONArray()
                    val existingNames = viewModel.allPresets.value.map { it.name }.toSet()
                    var addedPresets = 0
                    for (i in 0 until presetArray.length()) {
                        val obj = presetArray.optJSONObject(i) ?: continue
                        val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                        if (name in existingNames) continue
                        viewModel.importCustomPreset(
                            name = name,
                            b60 = obj.optDouble("band60Hz", 0.0).toFloat(),
                            b230 = obj.optDouble("band230Hz", 0.0).toFloat(),
                            b910 = obj.optDouble("band910Hz", 0.0).toFloat(),
                            b4k = obj.optDouble("band4kHz", 0.0).toFloat(),
                            b14k = obj.optDouble("band14kHz", 0.0).toFloat(),
                            bass = obj.optDouble("bassBoost", 0.0).toFloat(),
                            virt = obj.optDouble("virtualizer", 0.0).toFloat()
                        )
                        addedPresets++
                    }
                    if (addedPresets > 0) parts.add("$addedPresets EQ preset(s)")
                }
                var missingSongs = 0
                if (restorePlaylists) {
                    val availableIds = viewModel.allSongs.value.map { it.id }.toSet()
                    val existing = viewModel.allPlaylists.value.map { it.name }.toSet()
                    var restored = 0
                    val array = root.optJSONArray("playlists") ?: JSONArray()
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        val name = item.optString("name").takeIf { it.isNotBlank() } ?: continue
                        if (name in existing) continue
                        val idsArray = item.optJSONArray("songIds") ?: JSONArray()
                        val ids = List(idsArray.length()) { idsArray.get(it).toString() }
                        val presentIds = if (availableIds.isNotEmpty()) ids.filter { it in availableIds } else ids
                        missingSongs += (ids.size - presentIds.size).coerceAtLeast(0)
                        viewModel.createPlaylist(name, presentIds)
                        restored++
                    }
                    if (restored > 0) parts.add("$restored playlist(s)")
                }
                if (restoreSongMetadata) {
                    val metaArray = root.optJSONArray(com.example.data.backup.SongMetadataBackupCodec.KEY_SONG_METADATA)
                    val (updatedMeta, unmatchedMeta) = viewModel.importSongMetadataJson(metaArray)
                    if (updatedMeta > 0) parts.add("$updatedMeta track metadata record(s)")
                    missingSongs += unmatchedMeta
                }
                val summary = if (parts.isEmpty()) "Nothing new to restore" else "Restored ${parts.joinToString(", ")}"
                if (missingSongs > 0) "$summary ($missingSongs track reference(s) missing on device)" else summary
            }
            val msg = result.fold(
                onSuccess = { it },
                onFailure = { "Restore failed: ${it.message ?: "invalid file"}" }
            )
            lastReport = msg
            context.settingsToast(msg)
        }
    }

    SettingsPage(
        title = "Backup & Reset",
        subtitle = "Full v3 snapshots including settings, EQ presets, playlists, favorites, ratings, lyrics & play counts",
        onBack = onBack,
        backButtonTestTag = "backup_back_button"
    ) {
        item {
            SettingSection(
                title = "Backup",
                description = "Saves every setting store, custom EQ presets, lyric offsets, widget toggles, playlists, and per-song favorites, ratings, lyrics & play counts to JSON."
            ) {
                SettingsActionRow(
                    title = "Create full backup",
                    description = "Export a versioned v3 snapshot to Downloads, Drive, or any folder.",
                    icon = Icons.Default.Backup,
                    onClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        exportLauncher.launch("oniPlayer-backup-$stamp.json")
                    },
                    testTag = "setting_backup_export"
                )
                SettingDivider()
                SettingsActionRow(
                    title = "Restore from backup",
                    description = "Supports v3 full snapshots plus legacy v2 and v1 files.",
                    icon = Icons.Default.Restore,
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    testTag = "setting_backup_import"
                )
                if (lastReport != null) {
                    SettingsNote(lastReport!!)
                }
            }
        }
        item {
            SettingSection(
                title = "Selective restore options",
                description = "Choose which sections are applied when restoring a backup."
            ) {
                SwitchSettingRow(title = "Playback & audio settings", description = "Speed, crossfade curves, balance, ReplayGain, and filters.", checked = restoreSettings, onCheckedChange = { restoreSettings = it }, testTag = "restore_opt_playback")
                SettingDivider()
                SwitchSettingRow(title = "Appearance & theme", description = "Theme, accent, glass, seek bar style, visualizer, and layout.", checked = restoreAppearance, onCheckedChange = { restoreAppearance = it }, testTag = "restore_opt_appearance")
                SettingDivider()
                SwitchSettingRow(title = "Lyrics settings & offsets", description = "Appearance, alignment, and per-song timing offsets.", checked = restoreLyrics, onCheckedChange = { restoreLyrics = it }, testTag = "restore_opt_lyrics")
                SettingDivider()
                SwitchSettingRow(title = "Widgets configuration", description = "Enabled widget families and refresh intervals.", checked = restoreWidgets, onCheckedChange = { restoreWidgets = it }, testTag = "restore_opt_widgets")
                SettingDivider()
                SwitchSettingRow(title = "Custom EQ presets", description = "Adds custom presets without overwriting existing ones.", checked = restorePresets, onCheckedChange = { restorePresets = it }, testTag = "restore_opt_presets")
                SettingDivider()
                SwitchSettingRow(title = "Playlists", description = "Reports any track references missing from this device.", checked = restorePlaylists, onCheckedChange = { restorePlaylists = it }, testTag = "restore_opt_playlists")
                SettingDivider()
                SwitchSettingRow(title = "Favorites, ratings, lyrics & play counts", description = "Merges safely by ID or file path without overwriting existing lyrics or higher play counts.", checked = restoreSongMetadata, onCheckedChange = { restoreSongMetadata = it }, testTag = "restore_opt_song_metadata")
            }
        }
        item {
            SettingSection(title = "Reset", description = "Your music files and playlists are never deleted.") {
                SettingsActionRow(
                    title = "Reset appearance",
                    description = "Theme, accent, glass, corner, and seek bar settings back to default.",
                    icon = Icons.Default.Palette,
                    showChevron = false,
                    onClick = {
                        viewModel.resetAppearancePreferences()
                        context.settingsToast("Appearance reset")
                    },
                    testTag = "setting_reset_appearance"
                )
                SettingDivider()
                SettingsActionRow(
                    title = "Reset all settings",
                    description = "Playback, transitions, audio, lyrics, widgets, interaction, and appearance.",
                    icon = Icons.Default.RestartAlt,
                    destructive = true,
                    showChevron = false,
                    onClick = { confirmReset = true },
                    testTag = "setting_reset_all"
                )
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = OniSkin.colors.surface,
            title = { Text("Reset all settings?", color = OniSkin.colors.textPrimary) },
            text = { Text("Playback, audio, transitions, lyrics appearance/offsets, widgets, interaction, and appearance settings will return to default. Your music and playlists stay untouched.", color = OniSkin.colors.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    scope.launch {
                        runCatching { PlayerSettingsStore.resetAll(context) }
                        runCatching { LyricsSettingsStore.reset(context) }
                        runCatching { WidgetSettingsStore.reset(context) }
                        runCatching { viewModel.resetTransitionAndMetadataPreferences() }
                        viewModel.resetAppearancePreferences()
                        com.example.ui.widgets.updater.WidgetUpdateManager.requestWithFollowUp(context)
                        context.settingsToast("All settings reset")
                    }
                }) { Text("Reset", color = OniSkin.colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Cancel", color = OniSkin.colors.textPrimary) }
            }
        )
    }
}

private fun parseBackupSongIds(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        List(array.length()) { array.get(it).toString() }
    }.getOrElse {
        raw.trim('[', ']').split(',').map { it.trim().trim('"') }.filter { it.isNotEmpty() }
    }
}

// endregion

// region Interaction

@Composable
fun InteractionSettingsScreen(
    viewModel: MusicPlayerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current.applicationContext
    val reduceMotion by viewModel.reduceMotionEnabled.collectAsStateWithLifecycle()
    val settings by rememberPlayerSettings()

    SettingsPage(
        title = "Interaction & Accessibility",
        subtitle = "Start screen, motion, display and gestures",
        onBack = onBack,
        backButtonTestTag = "interaction_back_button"
    ) {
        item {
            SettingSection(title = "General", description = "How oniPlayer opens and behaves on screen.") {
                SettingsChoiceRow(
                    title = "Start screen",
                    description = "The tab shown when you open the app.",
                    options = listOf("Library", "Player", "Search"),
                    selectedIndex = settings.startTab,
                    onSelect = { PlayerSettingsStore.update(context, PlayerSettingsStore.START_TAB, it) },
                    testTag = "setting_start_tab"
                )
                SettingDivider()
                SwitchSettingRow(
                    title = "Keep screen on",
                    description = "Prevent the display from sleeping while oniPlayer is open.",
                    checked = settings.keepScreenOn,
                    onCheckedChange = { PlayerSettingsStore.update(context, PlayerSettingsStore.KEEP_SCREEN_ON, it) },
                    testTag = "setting_keep_screen_on"
                )
                SettingDivider()
                SwitchSettingRow(
                    title = "Show help icons",
                    description = "Display info icons next to settings for quick explanations.",
                    checked = settings.showSettingsHelpIcons,
                    onCheckedChange = { PlayerSettingsStore.update(context, PlayerSettingsStore.SHOW_SETTINGS_HELP_ICONS, it) },
                    testTag = "setting_show_help_icons"
                )
            }
        }
        item {
            SettingSection(title = "Motion", description = "Animation intensity across the app.") {
                SwitchSettingRow(
                    title = "Reduce motion",
                    description = "Turns off sliding transitions and ambient animations.",
                    checked = reduceMotion,
                    onCheckedChange = { viewModel.setReduceMotionEnabled(it) },
                    testTag = "setting_reduce_motion"
                )
            }
        }
        item {
            SettingSection(title = "Gestures & feedback", description = "Customize shortcuts and tactile feedback.") {
                val seekOptions = listOf(5, 10, 15, 30)
                SettingsChoiceRow(
                    title = "Double-tap seek step",
                    description = "Seconds jumped when double-tapping artwork sides.",
                    options = seekOptions.map { "${it}s" },
                    selectedIndex = seekOptions.indexOf(settings.doubleTapSeekSeconds),
                    onSelect = { PlayerSettingsStore.update(context, PlayerSettingsStore.DOUBLE_TAP_SEEK_SECONDS, seekOptions[it]) },
                    testTag = "setting_double_tap_seek"
                )
                SettingDivider()
                SwitchSettingRow(
                    title = "Swipe up for queue",
                    description = "Open the Up Next queue quickly with an upward swipe on the player.",
                    checked = settings.swipeUpQueueEnabled,
                    onCheckedChange = { PlayerSettingsStore.update(context, PlayerSettingsStore.SWIPE_UP_QUEUE_ENABLED, it) },
                    testTag = "setting_swipe_up_queue"
                )
                SettingDivider()
                SwitchSettingRow(
                    title = "Haptic feedback",
                    description = "Subtle vibration when tapping primary controls and snapping sliders.",
                    checked = settings.hapticFeedbackEnabled,
                    onCheckedChange = { PlayerSettingsStore.update(context, PlayerSettingsStore.HAPTIC_FEEDBACK_ENABLED, it) },
                    testTag = "setting_haptic_feedback"
                )
                SettingDivider()
                SettingsInfoRow("Swipe artwork left", "Next song")
                SettingDivider()
                SettingsInfoRow("Swipe artwork right", "Previous song")
                SettingDivider()
                SettingsInfoRow("Tap artwork", "Play / pause")
                SettingDivider()
                SettingsInfoRow("Long-press a track", "Tags, playlist, delete")
            }
        }
    }
}

// endregion

// region About

@Composable
fun AboutSettingsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val packageName = context.packageName
    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "Unknown"
    }
    val powerManager = remember { context.getSystemService(PowerManager::class.java) }
    val batteryUnrestricted = runCatching { powerManager?.isIgnoringBatteryOptimizations(packageName) == true }.getOrDefault(false)
    val appDetails = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))

    SettingsPage(
        title = "About",
        subtitle = "Version, system integration and licenses",
        onBack = onBack,
        backButtonTestTag = "about_back_button"
    ) {
        item {
            SettingSection(title = "oniPlayer", description = "A local-first music player for Android.") {
                SettingsInfoRow("Version", versionName)
                SettingDivider()
                SettingsInfoRow("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                SettingDivider()
                SettingsInfoRow("Device", "${Build.MANUFACTURER} ${Build.MODEL}")
            }
        }
        item {
            SettingSection(
                title = "Keep playing in the background",
                description = "Some phones kill music apps aggressively. Allow unrestricted battery use if playback stops on its own."
            ) {
                SettingsActionRow(
                    title = "Battery optimization",
                    icon = Icons.Default.BatteryChargingFull,
                    trailingText = if (batteryUnrestricted) "Unrestricted" else "Optimized",
                    onClick = { context.launchFirstAvailable(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), appDetails) },
                    testTag = "setting_battery_optimization"
                )
                SettingDivider()
                SettingsActionRow(
                    title = "Notifications",
                    description = "The playback notification and lock screen controls.",
                    icon = Icons.Default.Notifications,
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            context.launchFirstAvailable(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
                                appDetails
                            )
                        } else {
                            context.launchFirstAvailable(appDetails)
                        }
                    },
                    testTag = "setting_notifications"
                )
                SettingDivider()
                SettingsActionRow(
                    title = "App info & permissions",
                    icon = Icons.Default.Apps,
                    onClick = { context.launchFirstAvailable(appDetails) },
                    testTag = "setting_app_info"
                )
            }
        }
        item {
            SettingSection(title = "Project", description = "oniPlayer is open source.") {
                SettingsActionRow(
                    title = "Source code",
                    description = "github.com/onimeno62/oniPlayer",
                    icon = Icons.Default.Code,
                    onClick = { context.launchFirstAvailable(Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL))) },
                    testTag = "setting_source_code"
                )
                SettingDivider()
                SettingsActionRow(
                    title = "Report a bug or request a feature",
                    icon = Icons.Default.BugReport,
                    onClick = { context.launchFirstAvailable(Intent(Intent.ACTION_VIEW, Uri.parse("$REPO_URL/issues"))) },
                    testTag = "setting_report_issue"
                )
            }
        }
        item {
            SettingSection(title = "Open-source libraries", description = "Built with these great projects (Apache 2.0).") {
                SettingsInfoRow("Jetpack Compose & Material 3", "Google")
                SettingDivider()
                SettingsInfoRow("Media3 ExoPlayer & Session", "Google")
                SettingDivider()
                SettingsInfoRow("Glance app widgets", "Google")
                SettingDivider()
                SettingsInfoRow("Room, DataStore, Palette", "Google")
                SettingDivider()
                SettingsInfoRow("Coil image loading", "Coil contributors")
            }
        }
    }
}

// endregion

// region Help

private val HelpFaq = listOf(
    "Some songs are missing from my library" to "Open Library & Metadata and tap Rescan. Check Scan Filters (minimum duration / excluded folders) and verify the Music & audio permission in About > App info.",
    "Playback stops when the screen is off" to "Your phone may be killing background apps. Go to About > Battery optimization and set oniPlayer to Unrestricted.",
    "Lyrics are out of sync" to "Use Lyrics > Global lyric timing offset or adjust the per-song offset inside the Player lyrics sheet without affecting other tracks.",
    "Floating lyrics don't appear" to "The floating window needs Display over other apps permission. Open Lyrics > Display over other apps to grant it; status updates automatically when you return.",
    "Widgets look outdated or don't update" to "Open Settings > Widgets and tap Force Refresh All Widgets, or use Pin to Home Screen to place any of the 5 widget styles (Mini Player, Now Playing, Dynamic Album, Lyrics, Compact Queue).",
    "Help info icons are hidden" to "Tap the help icon in the top-right corner of Settings (or toggle Show help icons inside Interaction & Accessibility) whenever you want inline explanations.",
    "Music is too quiet or unbalanced" to "Use Audio & Equalizer for Volume boost, Stereo L/R Balance, and ReplayGain normalization. Keep boost moderate to avoid clipping.",
    "Audio keeps playing over calls or other apps" to "Enable Playback > Pause for other audio so oniPlayer respects audio focus.",
    "Moving to a new phone" to "Use Backup & Reset > Create full backup (v3 JSON). It saves playback, audio, appearance, lyrics offsets, widgets, custom EQ presets, playlists, and per-song favorites, ratings, lyrics, and play counts with selective restore."
)

@Composable
fun HelpSettingsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    SettingsPage(
        title = "Help & FAQ",
        subtitle = "Quick fixes for common problems",
        onBack = onBack,
        backButtonTestTag = "help_back_button"
    ) {
        item {
            SettingSection(title = "Frequently asked", description = "Tap a question to see the answer.") {
                HelpFaq.forEachIndexed { index, (question, answer) ->
                    SettingsFaqRow(question, answer)
                    if (index < HelpFaq.lastIndex) SettingDivider()
                }
            }
        }
        item {
            SettingSection(title = "Audio tuning tips", description = "Get the most out of the equalizer.") {
                SettingsNote("Start from a preset, then make small moves: cutting a band usually sounds cleaner than boosting others. Use the spatializer for headphones only, and save your tweaks as a custom preset.")
            }
        }
        item {
            SettingSection(title = "Still stuck?", description = "Open an issue with your device model and steps to reproduce.") {
                SettingsActionRow(
                    title = "Contact via GitHub issues",
                    icon = Icons.Default.BugReport,
                    onClick = { context.launchFirstAvailable(Intent(Intent.ACTION_VIEW, Uri.parse("$REPO_URL/issues"))) },
                    testTag = "setting_help_issues"
                )
            }
        }
    }
}

@Composable
private fun SettingsFaqRow(question: String, answer: String) {
    var expanded by rememberSaveable(question) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(horizontal = OniSkin.spacing.md, vertical = OniSkin.spacing.sm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = question,
                style = OniSkin.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = OniSkin.colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = OniSkin.colors.textTertiary
            )
        }
        AnimatedVisibility(visible = expanded) {
            Text(
                text = answer,
                style = OniSkin.typography.bodySmall,
                color = OniSkin.colors.textSecondary,
                modifier = Modifier.padding(top = OniSkin.spacing.xs)
            )
        }
    }
}

// endregion
