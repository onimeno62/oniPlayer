package com.example.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.preferences.LyricsSettingsStore
import com.example.ui.player.components.PlayerBookmarksDialog
import com.example.ui.player.components.PlayerMenuModal
import com.example.ui.player.components.PlayerSleepTimerDialog
import com.example.ui.lyrics.LyricsHelper
import com.example.ui.screens.audioQualityLabel
import com.example.ui.viewmodel.MusicPlayerViewModel
import java.io.File

/**
 * Connects [CanvasPlayerScreen] to the single authoritative [MusicPlayerViewModel] playback state,
 * including menu modal, bookmarks, sleep timer, and switching back to Classic layout.
 */
@Composable
fun CanvasPlayerHost(
    viewModel: MusicPlayerViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.playerUiState.collectAsStateWithLifecycle()
    val currentSeekBarStyle by viewModel.playerSeekBarStyle.collectAsStateWithLifecycle()
    val currentLyricMode by viewModel.playerLyricMode.collectAsStateWithLifecycle()
    val currentLineCount by viewModel.playerLyricLines.collectAsStateWithLifecycle()
    val nowPlayingEffect by viewModel.nowPlayingEffect.collectAsStateWithLifecycle()
    val beatEnergy by viewModel.audioEngine.beatEnergy.collectAsStateWithLifecycle()
    val playerSettings by viewModel.playerSettings.collectAsStateWithLifecycle()
    val allBookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val audioVisualizerMode by viewModel.playerAudioVisualizer.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showMenuModal by remember { mutableStateOf(false) }
    var showBookmarksDialog by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var songOffsetMs by remember { mutableStateOf(0L) }

    val song = uiState.currentSong
    val currentSongBookmarks = remember(allBookmarks, song?.id) {
        if (song == null) emptyList() else allBookmarks.filter { it.songId == song.id }
    }

    LaunchedEffect(song?.id) {
        songOffsetMs = if (song != null) {
            runCatching { LyricsSettingsStore.getSongOffsetMs(context, song.id).toLong() }.getOrDefault(0L)
        } else 0L
    }

    val parsedLyrics = remember(song?.id, song?.lyrics) {
        val raw = song?.lyrics
        if (!raw.isNullOrBlank() && LyricsHelper.isSynced(raw)) {
            LyricsHelper.parseLrc(raw).filter { it.text.isNotBlank() }
        } else emptyList()
    }
    val plainLines = remember(song?.id, song?.lyrics) {
        val raw = song?.lyrics
        if (!raw.isNullOrBlank() && !LyricsHelper.isSynced(raw)) {
            raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        } else emptyList()
    }
    val totalOffset = playerSettings.lyricsGlobalOffsetMs.toLong() + songOffsetMs
    val currentLyric = remember(parsedLyrics, plainLines, uiState.position, totalOffset) {
        when {
            parsedLyrics.isNotEmpty() -> {
                val effective = (uiState.position + totalOffset).coerceAtLeast(0L)
                val idx = LyricsHelper.getActiveLineIndex(parsedLyrics, effective).coerceAtLeast(0)
                parsedLyrics.getOrNull(idx)?.text.orEmpty()
            }
            plainLines.isNotEmpty() -> plainLines.first()
            else -> ""
        }
    }

    BackHandler(enabled = true) {
        viewModel.goBackToLibraryContext()
    }

    Box(modifier = modifier.fillMaxSize()) {
        CanvasPlayerScreen(
            title = song?.displayTitle ?: "No track selected",
            artist = song?.displayArtist ?: "Select a song from Library",
            artwork = song?.albumArtUri.orEmpty(),
            quality = song?.audioQualityLabel() ?: "Local",
            isPlaying = uiState.isPlaying,
            isFavorite = uiState.isFavorite,
            shuffleEnabled = uiState.isShuffle,
            repeatMode = uiState.repeatMode,
            currentPosition = uiState.position,
            duration = uiState.duration,
            currentLyric = currentLyric,
            lyricLineMode = LyricLineMode.entries.getOrElse(currentLyricMode) { LyricLineMode.OVER_BOTTOM },
            lyricLineCount = currentLineCount.coerceIn(1, 3),
            seekBarStyle = SeekBarStyle.entries.getOrElse(currentSeekBarStyle) { SeekBarStyle.SIMPLE },
            audioAnalyzerEnabled = audioVisualizerMode > 0,
            artworkEffectsEnabled = nowPlayingEffect > 0,
            beatEnergy = beatEnergy,
            onPlayPauseClick = { viewModel.togglePlayPause() },
            onNextClick = { viewModel.skipNext() },
            onPreviousClick = { viewModel.skipPrevious() },
            onShuffleClick = { viewModel.toggleShuffle() },
            onRepeatClick = { viewModel.setRepeatMode(uiState.repeatMode.next()) },
            onSeekTo = { viewModel.seekTo(it) },
            onMenuClick = { showMenuModal = true },
            onFavoriteClick = { song?.id?.let { viewModel.toggleFavorite(it) } },
            onDismiss = { viewModel.goBackToLibraryContext() }
        )

        if (showMenuModal) {
            PlayerMenuModal(
                song = song,
                floatingLyricsEnabled = uiState.floatingLyricsEnabled,
                isSleepTimerRunning = uiState.isSleepTimerRunning,
                sleepTimerMinutesLeft = uiState.sleepTimerMinutesLeft,
                isFavorite = uiState.isFavorite,
                audioVisualizerMode = audioVisualizerMode,
                onToggleFavorite = {
                    song?.id?.let { viewModel.toggleFavorite(it) }
                    showMenuModal = false
                },
                onOpenPlaylistPicker = {
                    showMenuModal = false
                    viewModel.setPlayerLayoutStyle(0)
                },
                onOpenFileLocation = {
                    song?.let {
                        val folderPath = File(it.filePath).parentFile?.absolutePath ?: "Internal"
                        viewModel.setActiveCategoryIndex(1)
                        viewModel.setSelectedGroup(folderPath)
                        viewModel.selectTab(0)
                    }
                    showMenuModal = false
                },
                onOpenAlbum = {
                    song?.let {
                        val albumKey = "${it.displayAlbum.ifBlank { "Unknown Album" }}|${it.displayAlbumArtist}"
                        viewModel.setActiveCategoryIndex(2)
                        viewModel.setSelectedGroup(albumKey)
                        viewModel.selectTab(0)
                    }
                    showMenuModal = false
                },
                onOpenArtist = {
                    song?.let {
                        val artistKey = it.displayArtist.ifBlank { "Unknown Artist" }
                        viewModel.setActiveCategoryIndex(3)
                        viewModel.setSelectedGroup(artistKey)
                        viewModel.selectTab(0)
                    }
                    showMenuModal = false
                },
                onToggleFloatingLyrics = { viewModel.setFloatingLyricsEnabled(!uiState.floatingLyricsEnabled) },
                onOpenSleepTimer = { showSleepTimer = true },
                onOpenKaraoke = { viewModel.setPlayerLayoutStyle(0) },
                onOpenTagEditor = { viewModel.setPlayerLayoutStyle(0) },
                onDeleteClick = { viewModel.setPlayerLayoutStyle(0) },
                onOpenAudioVisualizerPicker = { viewModel.setPlayerLayoutStyle(0) },
                onDismiss = { showMenuModal = false },
                loopStartMs = uiState.loopStartMs,
                loopEnabled = uiState.loopEnabled,
                onToggleAbLoop = { viewModel.toggleAbLoopPoint() },
                bookmarkCount = currentSongBookmarks.size,
                onOpenBookmarks = if (song != null) { { showBookmarksDialog = true } } else null
            )
        }

        if (showBookmarksDialog && song != null) {
            PlayerBookmarksDialog(
                songTitle = song.displayTitle,
                currentPositionMs = uiState.position,
                bookmarks = currentSongBookmarks,
                onAddBookmark = { note -> viewModel.addBookmarkAtCurrentPosition(note) },
                onJumpToBookmark = { bm -> viewModel.jumpToBookmark(bm) },
                onDeleteBookmark = { id -> viewModel.deleteBookmark(id) },
                onDismiss = { showBookmarksDialog = false }
            )
        }

        if (showSleepTimer) {
            PlayerSleepTimerDialog(
                isTimerRunning = uiState.isSleepTimerRunning,
                minutesLeft = uiState.sleepTimerMinutesLeft,
                timerMode = uiState.sleepTimerMode,
                fadeOutSeconds = playerSettings.sleepFadeOutSeconds,
                onSelectMinutes = { viewModel.setSleepTimer(it) },
                onSelectEndOfTrack = { viewModel.setSleepTimerEndOfTrack() },
                onSelectFinishQueue = { viewModel.setSleepTimerFinishQueue() },
                onExtend5Min = { viewModel.extendSleepTimer(5) },
                onDismiss = { showSleepTimer = false }
            )
        }
    }
}
