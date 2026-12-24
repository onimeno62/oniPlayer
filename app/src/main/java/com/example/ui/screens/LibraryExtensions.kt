package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.PlaylistEntity
import com.example.data.entity.SongEntity
import com.example.ui.components.music.OniArtwork
import com.example.ui.library.PlaylistDetailScreen
import com.example.ui.library.PlaylistsScreen
import com.example.ui.library.model.toPlaylistUiModels
import com.example.ui.theme.OniSkin
import com.example.ui.viewmodel.MusicPlayerViewModel
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.testTag
import com.example.data.smartplaylist.SmartPlaylistEngine
import com.example.data.smartplaylist.SmartPlaylistStore
import com.example.ui.library.DuplicateFinderDialog
import com.example.ui.library.SmartPlaylistBuilderDialog
import com.example.utils.DuplicateFinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

// --- 1. Smart Playlists View ---
@Composable
fun SmartPlaylistsView(
    songs: List<SongEntity>,
    favorites: List<SongEntity>,
    viewModel: MusicPlayerViewModel,
    activeSmartPlaylistType: String?,
    onActiveSmartPlaylistTypeChange: (String?) -> Unit,
    onShowTrackMenu: (SongEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val customPlaylists by remember(context) { SmartPlaylistStore.observe(context) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var showBuilderDialog by remember { mutableStateOf(false) }

    val recentlyPlayed = remember(songs) {
        songs.filter { it.lastPlayedTimestamp > 0 }
            .sortedByDescending { it.lastPlayedTimestamp }
    }
    val highRating = remember(songs) {
        songs.filter { it.rating >= 4 }
            .sortedByDescending { it.rating }
    }
    val neverPlayed = remember(songs) {
        songs.filter { it.playCount == 0 }
    }

    if (activeSmartPlaylistType == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1040.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilledTonalButton(
                        onClick = { showBuilderDialog = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("create_smart_playlist_button"),
                        shape = OniSkin.shapes.button
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("New Smart Playlist")
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        SmartPlaylistCard(
                            title = "Recently Played",
                            count = recentlyPlayed.size,
                            icon = Icons.Default.Schedule,
                            bgColor = OniSkin.colors.primaryContainer,
                            iconColor = OniSkin.colors.primary,
                            onClick = { onActiveSmartPlaylistTypeChange("Recently Played") }
                        )
                    }
                    item {
                        SmartPlaylistCard(
                            title = "Favorites",
                            count = favorites.size,
                            icon = Icons.Default.Favorite,
                            bgColor = OniSkin.colors.error.copy(alpha = 0.14f),
                            iconColor = OniSkin.colors.error,
                            onClick = { onActiveSmartPlaylistTypeChange("Favorites") }
                        )
                    }
                    item {
                        SmartPlaylistCard(
                            title = "High Rating",
                            count = highRating.size,
                            icon = Icons.Default.Star,
                            bgColor = OniSkin.colors.accentSecondary.copy(alpha = 0.18f),
                            iconColor = OniSkin.colors.accentSecondary,
                            onClick = { onActiveSmartPlaylistTypeChange("High Rating") }
                        )
                    }
                    item {
                        SmartPlaylistCard(
                            title = "Never Played",
                            count = neverPlayed.size,
                            icon = Icons.Default.MusicOff,
                            bgColor = OniSkin.colors.surfaceVariant,
                            iconColor = OniSkin.colors.textSecondary,
                            onClick = { onActiveSmartPlaylistTypeChange("Never Played") }
                        )
                    }
                    customPlaylists.forEach { def ->
                        item(key = def.id) {
                            val matchCount = remember(def, songs) {
                                SmartPlaylistEngine.evaluate(def, songs).size
                            }
                            SmartPlaylistCard(
                                title = def.name,
                                count = matchCount,
                                icon = Icons.Default.AutoAwesome,
                                bgColor = OniSkin.colors.primaryContainer,
                                iconColor = OniSkin.colors.primary,
                                onClick = { onActiveSmartPlaylistTypeChange(SmartPlaylistStore.CUSTOM_PREFIX + def.id) },
                                onDelete = { scope.launch { SmartPlaylistStore.delete(context, def.id) } }
                            )
                        }
                    }
                }
            }
        }
    } else {
        val customDef = if (activeSmartPlaylistType.startsWith(SmartPlaylistStore.CUSTOM_PREFIX)) {
            val id = activeSmartPlaylistType.removePrefix(SmartPlaylistStore.CUSTOM_PREFIX)
            customPlaylists.firstOrNull { it.id == id }
        } else null

        val playlistSongs = when {
            customDef != null -> remember(customDef, songs) { SmartPlaylistEngine.evaluate(customDef, songs) }
            activeSmartPlaylistType == "Recently Played" -> recentlyPlayed
            activeSmartPlaylistType == "Favorites" -> favorites
            activeSmartPlaylistType == "High Rating" -> highRating
            else -> neverPlayed
        }

        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onActiveSmartPlaylistTypeChange(null) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = customDef?.name ?: activeSmartPlaylistType,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = OniSkin.colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (customDef != null) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                SmartPlaylistStore.delete(context, customDef.id)
                                onActiveSmartPlaylistTypeChange(null)
                            }
                        }
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Delete smart playlist",
                            tint = OniSkin.colors.error
                        )
                    }
                }
            }

            if (playlistSongs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No songs match this rule yet", color = OniSkin.colors.textSecondary)
                }
            } else {
                SongsListView(
                    songs = playlistSongs,
                    viewModel = viewModel,
                    sortBy = "title",
                    isSortAscending = true,
                    onShowTrackMenu = onShowTrackMenu
                )
            }
        }
    }

    if (showBuilderDialog) {
        SmartPlaylistBuilderDialog(
            songs = songs,
            onSave = { definition ->
                scope.launch {
                    SmartPlaylistStore.save(context, definition)
                    showBuilderDialog = false
                }
            },
            onDismiss = { showBuilderDialog = false }
        )
    }
}

@Composable
fun SmartPlaylistCard(
    title: String,
    count: Int,
    icon: ImageVector,
    bgColor: Color,
    iconColor: Color,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = OniSkin.colors.surface),
        border = BorderStroke(1.dp, OniSkin.colors.outline.copy(alpha = 0.2f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(bgColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(24.dp))
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Delete $title",
                            tint = OniSkin.colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Column {
                Text(
                    title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = OniSkin.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text("$count songs", fontSize = 12.sp, color = OniSkin.colors.textSecondary)
            }
        }
    }
}

// --- 2. Manual Playlists View (Import/Export M3U) ---
@Composable
fun PlaylistsView(
    songs: List<SongEntity>,
    playlists: List<PlaylistEntity>,
    viewModel: MusicPlayerViewModel,
    activePlaylist: PlaylistEntity?,
    onActivePlaylistChange: (PlaylistEntity?) -> Unit,
    onShowTrackMenu: (SongEntity) -> Unit,
    layoutMode: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentSong by viewModel.currentSong.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()

    val playlistUiModels = remember(playlists, songs) {
        playlists.toPlaylistUiModels(songs)
    }

    if (activePlaylist == null) {
        PlaylistsScreen(
            playlists = playlistUiModels,
            layoutMode = layoutMode,
            onPlaylistClick = { uiModel ->
                val entity = playlists.find { it.id == uiModel.id }
                onActivePlaylistChange(entity)
            },
            onPlayPlaylist = { uiModel ->
                val songMap = songs.associateBy { it.id }
                val targetSongs = uiModel.songIds.mapNotNull { songMap[it] }
                if (targetSongs.isNotEmpty()) {
                    viewModel.playSong(targetSongs.first(), targetSongs)
                }
            },
            onShufflePlaylist = { uiModel ->
                val songMap = songs.associateBy { it.id }
                val targetSongs = uiModel.songIds.mapNotNull { songMap[it] }
                if (targetSongs.isNotEmpty()) {
                    viewModel.playShuffled(targetSongs)
                }
            },
            onCreatePlaylist = { name ->
                viewModel.createPlaylist(name)
                Toast.makeText(context, "Created playlist \"$name\"", Toast.LENGTH_SHORT).show()
            },
            onRenamePlaylist = { id, newName ->
                viewModel.renamePlaylist(id, newName)
                Toast.makeText(context, "Renamed playlist", Toast.LENGTH_SHORT).show()
            },
            onDeletePlaylist = { id ->
                viewModel.deletePlaylist(id)
                Toast.makeText(context, "Playlist deleted", Toast.LENGTH_SHORT).show()
            },
            onImportM3U = { name, m3uContent ->
                scope.launch(Dispatchers.IO) {
                    val entries = com.example.data.playlist.PlaylistCodec.parsePlaylist(m3uContent)
                    val matchedIds = com.example.data.playlist.PlaylistCodec.matchSongs(entries, songs).map { it.id }
                    withContext(Dispatchers.Main) {
                        viewModel.createPlaylist(name, matchedIds)
                        Toast.makeText(context, "Imported \"$name\" (${matchedIds.size} matched tracks)", Toast.LENGTH_LONG).show()
                    }
                }
            },
            gridIndex = viewModel.playlistsGridIndex,
            gridOffset = viewModel.playlistsGridOffset,
            onGridScroll = { i, o -> viewModel.playlistsGridIndex = i; viewModel.playlistsGridOffset = o },
            listIndex = viewModel.playlistsListIndex,
            listOffset = viewModel.playlistsListOffset,
            onListScroll = { i, o -> viewModel.playlistsListIndex = i; viewModel.playlistsListOffset = o }
        )
    } else {
        val songsInPlaylist = remember(songs, activePlaylist) {
            val songIds = try {
                val array = JSONArray(activePlaylist.songIdsJson)
                List(array.length()) { array.getString(it) }
            } catch (e: Exception) {
                emptyList()
            }
            val songMap = songs.associateBy { it.id }
            songIds.mapNotNull { songMap[it] }
        }
        val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
            contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("audio/x-mpegurl")
        ) { uri ->
            if (uri != null) {
                scope.launch(Dispatchers.IO) {
                    val payload = com.example.data.playlist.PlaylistCodec.exportM3u8(songsInPlaylist)
                    val result = runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(payload.toByteArray(Charsets.UTF_8))
                        } ?: error("Could not open destination stream")
                    }
                    withContext(Dispatchers.Main) {
                        if (result.isSuccess) {
                            Toast.makeText(context, "Exported ${activePlaylist.name}.m3u8", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Export failed: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }

        PlaylistDetailScreen(
            playlist = activePlaylist,
            songsInPlaylist = songsInPlaylist,
            currentSong = currentSong,
            isPlaying = isPlaying,
            onPlayAll = {
                if (songsInPlaylist.isNotEmpty()) {
                    viewModel.playSong(songsInPlaylist.first(), songsInPlaylist)
                }
            },
            onShufflePlay = {
                if (songsInPlaylist.isNotEmpty()) {
                    viewModel.playShuffled(songsInPlaylist)
                }
            },
            onSongClick = { song ->
                viewModel.playSong(song, songsInPlaylist)
            },
            onShowTrackMenu = onShowTrackMenu,
            onExportM3U = {
                exportLauncher.launch("${activePlaylist.name.replace(Regex("[\\\\/:*?\"<>|]"), "_")}.m3u8")
            }
        )
    }
}

// --- 3. Batch Tag Editor View ---
@Composable
fun BatchTagEditorView(
    songs: List<SongEntity>,
    viewModel: MusicPlayerViewModel
) {
    val selectedIds = remember { mutableStateListOf<String>() }
    var showBatchDialog by remember { mutableStateOf(false) }
    var showDuplicateDialog by remember { mutableStateOf(false) }
    var filterMode by remember { mutableStateOf(0) } // 0=All, 1=Missing Art, 2=Missing Genre, 3=Missing Year, 4=Duplicates
    val context = LocalContext.current

    val duplicateIds = remember(songs) {
        DuplicateFinder.findDuplicates(songs).flatMap { g -> g.songs.map { it.id } }.toSet()
    }
    val filteredSongs = remember(songs, filterMode, duplicateIds) {
        when (filterMode) {
            1 -> songs.filter { it.albumArtUri.isNullOrBlank() }
            2 -> songs.filter { it.displayGenre.isBlank() || it.displayGenre.equals("Unknown", true) }
            3 -> songs.filter { it.displayYear.isBlank() }
            4 -> songs.filter { it.id in duplicateIds }
            else -> songs
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 960.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Batch Tag Editor", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("${selectedIds.size} selected • ${filteredSongs.size} shown", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showDuplicateDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("batch_find_duplicates_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Duplicates")
                    }

                    Button(
                        onClick = {
                            if (selectedIds.isEmpty()) {
                                selectedIds.addAll(filteredSongs.map { it.id })
                            } else {
                                selectedIds.clear()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (selectedIds.size == filteredSongs.size && filteredSongs.isNotEmpty()) "Clear" else "Select All")
                    }

                    Button(
                        onClick = {
                            if (selectedIds.isNotEmpty()) {
                                showBatchDialog = true
                            } else {
                                Toast.makeText(context, "Please select at least one song", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.EditNote, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit")
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("All", "Missing Art", "Missing Genre", "Missing Year", "Duplicates (${duplicateIds.size})").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = filterMode == idx,
                        onClick = { filterMode = idx },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            ) {
                items(filteredSongs, key = { it.id }) { song ->
                    val isSelected = selectedIds.contains(song.id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isSelected) {
                                    selectedIds.remove(song.id)
                                } else {
                                    selectedIds.add(song.id)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { checked ->
                                if (checked == true) {
                                    selectedIds.add(song.id)
                                } else {
                                    selectedIds.remove(song.id)
                                }
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))

                        OniArtwork(
                            artworkUri = song.albumArtUri,
                            size = 48.dp,
                            shape = OniSkin.shapes.small,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(song.displayTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
                            Text(song.displayArtist, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showDuplicateDialog) {
        DuplicateFinderDialog(
            songs = songs,
            onSelectExtraCopies = { extraIds ->
                selectedIds.clear()
                selectedIds.addAll(extraIds)
                filterMode = 4
            },
            onDismiss = { showDuplicateDialog = false }
        )
    }

    if (showBatchDialog) {
        var artist by remember { mutableStateOf("") }
        var album by remember { mutableStateOf("") }
        var albumArtist by remember { mutableStateOf("") }
        var genre by remember { mutableStateOf("") }
        var composer by remember { mutableStateOf("") }
        var disc by remember { mutableStateOf("") }
        var track by remember { mutableStateOf("") }
        var year by remember { mutableStateOf("") }
        var comment by remember { mutableStateOf("") }
        var bpm by remember { mutableStateOf("") }
        var rating by remember { mutableStateOf<Int?>(null) }
        var albumArtUri by remember { mutableStateOf<String?>(null) }
        var removeArt by remember { mutableStateOf(false) }

        Dialog(onDismissRequest = { showBatchDialog = false }) {
            Card(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
                    .heightIn(max = 550.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text("Batch Edit ${selectedIds.size} Tracks", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(bottom = 12.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Text("Only fields you fill in will overwrite existing tags of selected songs.", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        item {
                            OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("Artist") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        }
                        item {
                            OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text("Album") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        }
                        item {
                            OutlinedTextField(value = albumArtist, onValueChange = { albumArtist = it }, label = { Text("Album Artist") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        }
                        item {
                            OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Genre") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        }
                        item {
                            OutlinedTextField(value = composer, onValueChange = { composer = it }, label = { Text("Composer") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        }
                        item {
                            OutlinedTextField(value = disc, onValueChange = { disc = it }, label = { Text("Disc") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        }
                        item {
                            OutlinedTextField(value = track, onValueChange = { track = it }, label = { Text("Track") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        }
                        item {
                            OutlinedTextField(value = year, onValueChange = { year = it }, label = { Text("Year") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        }
                        item {
                            OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text("Comment") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        }
                        item {
                            OutlinedTextField(value = bpm, onValueChange = { bpm = it }, label = { Text("BPM") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        }
                        item {
                            Column {
                                Text("Rating Override", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(1, 2, 3, 4, 5).forEach { stars ->
                                        IconButton(onClick = { rating = stars }) {
                                            Icon(
                                                imageVector = if (rating != null && rating!! >= stars) Icons.Default.Star else Icons.Default.StarBorder,
                                                contentDescription = "Rate $stars stars",
                                                tint = if (rating != null && rating!! >= stars) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = removeArt, onCheckedChange = { removeArt = it })
                                Text("Remove Cover Art", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showBatchDialog = false }) { Text("Cancel") }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                viewModel.batchUpdateTags(
                                    songIds = selectedIds,
                                    artist = artist,
                                    album = album,
                                    albumArtist = albumArtist,
                                    genre = genre,
                                    composer = composer,
                                    disc = disc,
                                    track = track,
                                    year = year,
                                    comment = comment,
                                    bpm = bpm,
                                    rating = rating,
                                    albumArtUri = albumArtUri,
                                    removeArt = removeArt
                                )
                                showBatchDialog = false
                                selectedIds.clear()
                                Toast.makeText(context, "Batch updated successfully!", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text("Apply")
                        }
                    }
                }
            }
        }
    }
}

// --- 5. Supreme Tag Editor Dialog (delegates to modular Tag Suite) ---
data class TagSearchResult(
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val composer: String,
    val disc: String,
    val track: String,
    val year: String,
    val comment: String,
    val bpm: String,
    val albumArtUri: String?,
    val matchDescription: String,
    val confidence: Double
)

@Composable
fun AdvancedTagEditorDialog(
    song: SongEntity,
    viewModel: MusicPlayerViewModel,
    onDismiss: () -> Unit
) {
    com.example.ui.tagsuite.AdvancedTagSuiteDialog(
        song = song,
        viewModel = viewModel,
        onDismiss = onDismiss
    )
}
