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
    // Computations based on rules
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
        // Render 4 Smart Playlist cards adaptively
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1040.dp)
            ) {
                item {
                    SmartPlaylistCard(
                        title = "Recently Played",
                        count = recentlyPlayed.size,
                        icon = Icons.Default.Schedule,
                        bgColor = Color(0x1F2196F3),
                        iconColor = Color(0xFF2196F3),
                        onClick = { onActiveSmartPlaylistTypeChange("Recently Played") }
                    )
                }
                item {
                    SmartPlaylistCard(
                        title = "Favorites",
                        count = favorites.size,
                        icon = Icons.Default.Favorite,
                        bgColor = Color(0x1FF44336),
                        iconColor = Color(0xFFF44336),
                        onClick = { onActiveSmartPlaylistTypeChange("Favorites") }
                    )
                }
                item {
                    SmartPlaylistCard(
                        title = "High Rating",
                        count = highRating.size,
                        icon = Icons.Default.Star,
                        bgColor = Color(0x1FFFF9800),
                        iconColor = Color(0xFFFF9800),
                        onClick = { onActiveSmartPlaylistTypeChange("High Rating") }
                    )
                }
                item {
                    SmartPlaylistCard(
                        title = "Never Played",
                        count = neverPlayed.size,
                        icon = Icons.Default.MusicOff,
                        bgColor = Color(0x1F9E9E9E),
                        iconColor = Color(0xFF9E9E9E),
                        onClick = { onActiveSmartPlaylistTypeChange("Never Played") }
                    )
                }
            }
        }
    } else {
        // Render list of matching songs
        val playlistSongs = when (activeSmartPlaylistType) {
            "Recently Played" -> recentlyPlayed
            "Favorites" -> favorites
            "High Rating" -> highRating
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
                    text = activeSmartPlaylistType,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (playlistSongs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No songs match this rule yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
}

@Composable
fun SmartPlaylistCard(
    title: String,
    count: Int,
    icon: ImageVector,
    bgColor: Color,
    iconColor: Color,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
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
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(bgColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(24.dp))
            }

            Column {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onBackground)
                Text("$count songs", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    viewModel.playSong(targetSongs.random(), targetSongs)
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
                    viewModel.playSong(songsInPlaylist.random(), songsInPlaylist)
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
    val context = LocalContext.current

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
                    Text("${selectedIds.size} selected for multi-edit", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (selectedIds.isEmpty()) {
                                selectedIds.addAll(songs.map { it.id })
                            } else {
                                selectedIds.clear()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (selectedIds.size == songs.size) "Deselect All" else "Select All")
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
                        Text("Edit Selected")
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            ) {
                items(songs) { song ->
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
