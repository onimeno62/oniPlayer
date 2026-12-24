package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.SongEntity
import com.example.playback.RepeatMode
import com.example.playback.ShuffleType
import com.example.ui.components.surface.OniSurface
import com.example.ui.components.surface.OniSurfaceVariant
import com.example.ui.components.music.OniArtwork
import com.example.ui.library.hero.rememberHeroColors
import com.example.ui.lyrics.LyricsHelper
import com.example.ui.player.ArtworkEffectConfig
import com.example.ui.player.AudioSpectrumVisualizer
import com.example.ui.player.AudioVisualizerMode
import com.example.ui.player.LyricLineMode
import com.example.ui.player.SeekBarStyle
import com.example.ui.player.components.*
import com.example.ui.player.components.lyrics.LyricEmphasis
import com.example.ui.player.components.lyrics.rememberLyricsAppearance
import com.example.ui.player.model.PlayerUiState
import com.example.ui.theme.LocalGlassEffectEnabled
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.OniSkin
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Color
import com.example.ui.viewmodel.MusicPlayerViewModel
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/**
 * Primary Player Screen for oniPlayer in Default Skin.
 *
 * Coordinates player presentation components, local dialog states, modal actions,
 * dynamic seekbar styles, and audio/artwork effects.
 * Consumes [PlayerUiState] from [MusicPlayerViewModel] via [collectAsStateWithLifecycle].
 */
internal fun SongEntity.audioQualityLabel(): String {
    val normalizedFormat = format.trim().uppercase().ifBlank {
        filePath.substringAfterLast('.', "").uppercase()
    }
    val bitrateLabel = bitrate.takeIf { it > 0 }?.let { "$it kbps" }
    return when {
        normalizedFormat.isNotBlank() && bitrateLabel != null -> "$normalizedFormat • $bitrateLabel"
        normalizedFormat.isNotBlank() -> normalizedFormat
        bitrateLabel != null -> bitrateLabel
        else -> "Unknown quality"
    }
}

@Composable
fun PlayerScreen(
    viewModel: MusicPlayerViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.playerUiState.collectAsStateWithLifecycle()

    var showQueueSheet by remember { mutableStateOf(false) }
    var showKaraoke by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var showTagEditor by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showMenuModal by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var showVisualizerPicker by remember { mutableStateOf(false) }
    var showBookmarksDialog by remember { mutableStateOf(false) }
    var pendingVisualizerMode by remember { mutableStateOf<Int?>(null) }

    val audioVisualizerMode by viewModel.playerAudioVisualizer.collectAsStateWithLifecycle()
    val audioSessionId by viewModel.audioSessionId.collectAsStateWithLifecycle()
    val allBookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val sleepTimerResumePoint by viewModel.sleepTimerResumePoint.collectAsStateWithLifecycle()
    val savedQueues by viewModel.savedQueues.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val visualizerPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val requestedMode = pendingVisualizerMode
        pendingVisualizerMode = null
        if (granted && requestedMode != null) {
            viewModel.setPlayerAudioVisualizer(requestedMode)
        }
    }
    val currentSeekBarStyle by viewModel.playerSeekBarStyle.collectAsStateWithLifecycle()
    val currentLyricMode by viewModel.playerLyricMode.collectAsStateWithLifecycle()
    val currentLineCount by viewModel.playerLyricLines.collectAsStateWithLifecycle()
    val nowPlayingEffect by viewModel.nowPlayingEffect.collectAsStateWithLifecycle()
    val beatEnergy by viewModel.audioEngine.beatEnergy.collectAsStateWithLifecycle()
    val playlists by viewModel.allPlaylists.collectAsStateWithLifecycle()
    val playerSettings by viewModel.playerSettings.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var songOffsetMs by remember { mutableStateOf(0L) }
    val currentSongId = uiState.currentSong?.id
    val currentSongBookmarks = remember(allBookmarks, currentSongId) {
        if (currentSongId == null) emptyList() else allBookmarks.filter { it.songId == currentSongId }
    }
    LaunchedEffect(currentSongId) {
        songOffsetMs = if (currentSongId != null) {
            runCatching { com.example.data.preferences.LyricsSettingsStore.getSongOffsetMs(context, currentSongId).toLong() }.getOrDefault(0L)
        } else {
            0L
        }
    }
    val totalLyricOffsetMs = playerSettings.lyricsGlobalOffsetMs.toLong() + songOffsetMs
    val triggerHaptic: () -> Unit = {
        if (playerSettings.hapticFeedbackEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    // Intercept hardware back button to return to library screen context
    BackHandler(enabled = true) {
        viewModel.goBackToLibraryContext()
    }

    val song = uiState.currentSong

    // Parse lyrics only when track or lyric text changes, so 200ms position ticks stay O(log N) / O(N).
    val parsedLyrics = remember(song?.id, song?.lyrics) {
        val lyrics = song?.lyrics
        if (!lyrics.isNullOrBlank() && LyricsHelper.isSynced(lyrics)) {
            LyricsHelper.parseLrc(lyrics).filter { it.text.isNotBlank() }
        } else {
            emptyList()
        }
    }
    val plainLyricLines = remember(song?.id, song?.lyrics) {
        val lyrics = song?.lyrics
        if (!lyrics.isNullOrBlank() && !LyricsHelper.isSynced(lyrics)) {
            lyrics.lines().map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            emptyList()
        }
    }
    val (currentLyricLine, nextLyricLine, thirdLyricLine) = remember(parsedLyrics, plainLyricLines, uiState.position, totalLyricOffsetMs) {
        if (parsedLyrics.isNotEmpty()) {
            val effectivePos = (uiState.position + totalLyricOffsetMs).coerceAtLeast(0L)
            val idx = LyricsHelper.getActiveLineIndex(parsedLyrics, effectivePos)
            val activeIdx = if (idx >= 0) idx else 0
            Triple(
                parsedLyrics.getOrNull(activeIdx)?.text,
                parsedLyrics.getOrNull(activeIdx + 1)?.text,
                parsedLyrics.getOrNull(activeIdx + 2)?.text
            )
        } else if (plainLyricLines.isNotEmpty()) {
            Triple(
                plainLyricLines.getOrNull(0),
                plainLyricLines.getOrNull(1),
                plainLyricLines.getOrNull(2)
            )
        } else {
            Triple(null, null, null)
        }
    }

    PlayerContent(
        uiState = uiState,
        currentLyricLine = currentLyricLine,
        nextLyricLine = nextLyricLine,
        thirdLyricLine = thirdLyricLine,
        onNavigateBack = { viewModel.goBackToLibraryContext() },
        onOpenQueue = { showQueueSheet = true },
        onOpenMenuModal = { showMenuModal = true },
        onDeleteClick = { showDeleteDialog = true },
        onTogglePlayPause = { triggerHaptic(); viewModel.togglePlayPause() },
        onSkipNext = { triggerHaptic(); viewModel.skipNext() },
        onSkipPrevious = { triggerHaptic(); viewModel.skipPrevious() },
        onSeek = { viewModel.seekTo(it) },
        onToggleShuffle = { triggerHaptic(); viewModel.toggleShuffle() },
        onToggleRepeat = { triggerHaptic(); viewModel.toggleRepeat() },
        onToggleFavorite = { triggerHaptic(); song?.id?.let { viewModel.toggleFavorite(it) } },
        onToggleFloatingLyrics = { viewModel.setFloatingLyricsEnabled(!uiState.floatingLyricsEnabled) },
        onOpenSleepTimer = { showSleepTimer = true },
        onOpenTagEditor = { showTagEditor = true },
        onOpenKaraoke = { showKaraoke = true },
        onSelectShuffleType = { viewModel.setShuffleType(it) },
        onSelectRepeatMode = { viewModel.setRepeatMode(it) },
        onToggleAbLoop = { triggerHaptic(); viewModel.toggleAbLoopPoint() },
        onClearAbLoop = { triggerHaptic(); viewModel.clearAbLoop() },
        doubleTapSeekSeconds = playerSettings.doubleTapSeekSeconds,
        swipeUpQueueEnabled = playerSettings.swipeUpQueueEnabled,
        seekBarStyle = when (currentSeekBarStyle) {
            1 -> SeekBarStyle.WAVY
            2 -> SeekBarStyle.DOT_LINE
            3 -> SeekBarStyle.AUDIO_SPECTRUM
            4 -> SeekBarStyle.GLOW_RAIL
            else -> SeekBarStyle.SIMPLE
        },
        lyricLineMode = when (currentLyricMode) {
            1 -> LyricLineMode.OVER_BOTTOM
            2 -> LyricLineMode.HIDDEN
            else -> LyricLineMode.UNDERNEATH
        },
        lineCount = currentLineCount,
        audioVisualizerMode = audioVisualizerMode,
        audioSessionId = audioSessionId,
        nowPlayingEffect = nowPlayingEffect,
        beatEnergy = beatEnergy,
        bookmarks = currentSongBookmarks,
        sleepTimerResumePoint = sleepTimerResumePoint,
        onOpenBookmarks = if (song != null) { { showBookmarksDialog = true } } else null,
        onResumeFromSleepTimer = { viewModel.resumeFromSleepTimer() },
        onDismissSleepTimerResume = { viewModel.dismissSleepTimerResume() },
        modifier = modifier
    )

    // Contextual Action Menu Bottom Sheet (⋮ Menu)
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
                showPlaylistPicker = true
            },
            onOpenFileLocation = {
                song?.let {
                    val folderPath = java.io.File(it.filePath).parentFile?.absolutePath ?: "Internal"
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
            onOpenKaraoke = { showKaraoke = true },
            onOpenTagEditor = { showTagEditor = true },
            onDeleteClick = { showDeleteDialog = true },
            onOpenAudioVisualizerPicker = { showMenuModal = false; showVisualizerPicker = true },
            onDismiss = { showMenuModal = false },
            loopStartMs = uiState.loopStartMs,
            loopEnabled = uiState.loopEnabled,
            onToggleAbLoop = { triggerHaptic(); viewModel.toggleAbLoopPoint() },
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

    if (showVisualizerPicker) {
        AudioVisualizerPickerDialog(
            selectedMode = audioVisualizerMode,
            onSelect = { mode ->
                if (mode == 0 || ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    viewModel.setPlayerAudioVisualizer(mode)
                    showVisualizerPicker = false
                    showMenuModal = false
                } else {
                    pendingVisualizerMode = mode
                    showVisualizerPicker = false
                    showMenuModal = false
                    visualizerPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onDismiss = { showVisualizerPicker = false }
        )
    }

    if (showPlaylistPicker && song != null) {
        PlayerPlaylistPickerSheet(
            song = song,
            playlists = playlists,
            onAddToPlaylist = { playlist ->
                viewModel.addSongToPlaylist(song.id, playlist.id)
                showPlaylistPicker = false
            },
            onCreatePlaylist = { name ->
                viewModel.createPlaylist(name, listOf(song.id))
                showPlaylistPicker = false
            },
            onDismiss = { showPlaylistPicker = false }
        )
    }

    // Dialogs & Sheets
    if (showQueueSheet) {
        PlayerQueueSheet(
            queue = uiState.queue,
            currentSong = song,
            onPlaySong = { selectedSong ->
                viewModel.playSong(selectedSong, uiState.queue)
            },
            onRemoveFromQueue = { songToRemove ->
                viewModel.removeFromQueue(songToRemove)
            },
            onMoveInQueue = { fromIndex, toIndex ->
                viewModel.moveInQueue(fromIndex, toIndex)
            },
            savedQueues = savedQueues,
            onSaveCurrentQueue = { name -> viewModel.saveCurrentQueue(name) },
            onRestoreQueue = { snapshot -> viewModel.restoreSavedQueue(snapshot) },
            onDeleteSavedQueue = { id -> viewModel.deleteSavedQueue(id) },
            onDismiss = { showQueueSheet = false }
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

    if (showDeleteDialog && song != null) {
        PlayerDeleteDialog(
            song = song,
            onConfirmDelete = { physical ->
                if (physical) {
                    viewModel.deleteSongPhysically(song.id)
                } else {
                    viewModel.deleteSong(song.id)
                }
                showDeleteDialog = false
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showKaraoke && song != null) {
        PlayerKaraokeDialog(
            song = song,
            viewModel = viewModel,
            onDismiss = { showKaraoke = false }
        )
    }

    if (showTagEditor && song != null) {
        TagEditorDialog(
            song = song,
            viewModel = viewModel,
            onDismiss = { showTagEditor = false }
        )
    }
}

/**
 * Pure presentation layout for the Player Screen.
 *
 * Implemented with Default Skin tokens, Canvas editorial styling options,
 * and contextual menu modal integration.
 */
@Composable
fun PlayerContent(
    uiState: PlayerUiState,
    currentLyricLine: String?,
    nextLyricLine: String? = null,
    thirdLyricLine: String? = null,
    onNavigateBack: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenMenuModal: () -> Unit,
    onDeleteClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleFloatingLyrics: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenTagEditor: () -> Unit,
    onOpenKaraoke: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectShuffleType: (ShuffleType?) -> Unit = {},
    onSelectRepeatMode: (RepeatMode) -> Unit = {},
    seekBarStyle: SeekBarStyle = SeekBarStyle.SIMPLE,
    lyricLineMode: LyricLineMode = LyricLineMode.UNDERNEATH,
    lineCount: Int = 2,
    audioVisualizerMode: Int = 0,
    audioSessionId: Int = -1,
    nowPlayingEffect: Int = 1,
    beatEnergy: Float = 0.5f,
    onToggleAbLoop: () -> Unit = {},
    onClearAbLoop: () -> Unit = {},
    doubleTapSeekSeconds: Int = 10,
    swipeUpQueueEnabled: Boolean = true,
    bookmarks: List<com.example.data.preferences.PlaybackBookmark> = emptyList(),
    sleepTimerResumePoint: MusicPlayerViewModel.SleepTimerResumePoint? = null,
    onOpenBookmarks: (() -> Unit)? = null,
    onResumeFromSleepTimer: () -> Unit = {},
    onDismissSleepTimerResume: () -> Unit = {}
) {
    val song = uiState.currentSong
    val reduceMotion = LocalReduceMotion.current
    val effectParams = remember(nowPlayingEffect, uiState.isPlaying, reduceMotion) {
        ArtworkEffectConfig.resolve(nowPlayingEffect, uiState.isPlaying, reduceMotion)
    }
    val infinite = if (effectParams.breathingEnabled) {
        rememberInfiniteTransition(label = "artwork_living_pulse")
    } else {
        null
    }
    val artworkPulseScaleState = if (infinite != null) {
        infinite.animateFloat(
            initialValue = 1.0f,
            targetValue = effectParams.breathTargetScale,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5600, easing = FastOutSlowInEasing),
                repeatMode = AnimRepeatMode.Reverse
            ),
            label = "artwork_breath_scale"
        )
    } else {
        null
    }
    val artworkParallaxYState = if (infinite != null && effectParams.parallaxMaxPx > 0f) {
        infinite.animateFloat(
            initialValue = -effectParams.parallaxMaxPx,
            targetValue = effectParams.parallaxMaxPx,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7200, easing = FastOutSlowInEasing),
                repeatMode = AnimRepeatMode.Reverse
            ),
            label = "artwork_parallax_y"
        )
    } else {
        null
    }
    val ambientColors = rememberHeroColors(
        artworkUri = if (effectParams.ambientGlowMidAlpha > 0f) song?.albumArtUri else null,
        fallbackAccent = OniSkin.colors.primary
    )
    val ambientGlowColor = ambientColors.dominant
    val showAmbientGlow = effectParams.ambientGlowMidAlpha > 0f && song != null
    val scrollState = rememberScrollState()
    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val artworkDragOffsetY = remember { Animatable(0f) }
    val dismissThresholdPx = with(density) { 120.dp.toPx() }

    Surface(
        color = if (song == null) OniSkin.colors.background else Color.Black,
        modifier = modifier
            .fillMaxSize()
            .testTag("player_screen")
            .pointerInput(isRtl) {
                var accumulatedDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { accumulatedDrag = 0f },
                    onDragEnd = {
                        if (accumulatedDrag.absoluteValue > 80f) {
                            val isForward = if (isRtl) accumulatedDrag > 0 else accumulatedDrag < 0
                            if (isForward) onSkipNext() else onSkipPrevious()
                        }
                        accumulatedDrag = 0f
                    },
                    onDragCancel = { accumulatedDrag = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        accumulatedDrag += dragAmount
                    }
                )
            }
    ) {
        if (song == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(OniSkin.spacing.screenHorizontal),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    OniSurface(
                        variant = OniSurfaceVariant.Soft,
                        shape = CircleShape,
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = OniSkin.colors.primary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = "No Track Selected",
                        style = OniSkin.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = OniSkin.colors.textPrimary
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Choose a song from your library to start playback",
                        style = OniSkin.typography.bodySmall,
                        color = OniSkin.colors.textSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = onNavigateBack,
                        colors = ButtonDefaults.buttonColors(containerColor = OniSkin.colors.primary),
                        shape = OniSkin.shapes.medium
                    ) {
                        Text(
                            text = "Go to Library",
                            style = OniSkin.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize()
            ) {
                val isLandscape = maxWidth > maxHeight && (maxWidth >= 480.dp || maxHeight < 500.dp)
                val availableHeight = maxHeight
                val availableWidth = maxWidth

                if (!isLandscape) {
                    val visibleLyricLines = lineCount.coerceIn(1, 3)
                    val fontScale = density.fontScale.coerceAtLeast(1f)
                    val useScrollFallback = availableHeight < (440f + (fontScale - 1f) * 90f).dp

                    if (useScrollFallback) {
                        val fallbackArtHeight = (availableHeight * 0.48f).coerceIn(160.dp, 260.dp)
                        val fadeOverlayHeight = minOf(180.dp, fallbackArtHeight * 0.65f)
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black)
                                .verticalScroll(scrollState),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(fallbackArtHeight)
                                    .clipToBounds()
                            ) {
                                if (audioVisualizerMode == AudioVisualizerMode.OFF.ordinal) {
                                    Crossfade(
                                        targetState = song.albumArtUri,
                                        animationSpec = tween(durationMillis = effectParams.crossfadeDurationMs),
                                        label = "fallback_artwork_crossfade"
                                    ) { artworkUri ->
                                        OniArtwork(
                                            artworkUri = artworkUri,
                                            contentDescription = "Album art for ${song.displayTitle}",
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    val pulse = artworkPulseScaleState?.value ?: 1.0f
                                                    scaleX = pulse
                                                    scaleY = pulse
                                                    translationY = artworkParallaxYState?.value ?: 0f
                                                },
                                            shape = RectangleShape,
                                            elevation = 0.dp,
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                } else {
                                    AudioSpectrumVisualizer(
                                        mode = AudioVisualizerMode.entries.getOrElse(audioVisualizerMode) { AudioVisualizerMode.BARS },
                                        audioSessionId = audioSessionId,
                                        isPlaying = uiState.isPlaying,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(100.dp)
                                        .align(Alignment.TopCenter)
                                        .background(
                                            Brush.verticalGradient(
                                                0f to Color.Black.copy(alpha = 0.88f),
                                                0.5f to Color.Black.copy(alpha = 0.35f),
                                                1f to Color.Transparent
                                            )
                                        )
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(fadeOverlayHeight)
                                        .align(Alignment.BottomCenter)
                                        .background(
                                            Brush.verticalGradient(
                                                0f to Color.Transparent,
                                                0.45f to Color.Black.copy(alpha = 0.60f),
                                                1f to Color.Black
                                            )
                                        )
                                )

                                PlayerTopBar(
                                    title = "",
                                    onNavigateBack = onNavigateBack,
                                    onQueueClick = onOpenQueue,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .widthIn(max = 720.dp)
                                        .fillMaxWidth()
                                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                                        .padding(horizontal = OniSkin.spacing.screenHorizontal)
                                )

                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .widthIn(max = 560.dp)
                                        .fillMaxWidth()
                                        .padding(horizontal = OniSkin.spacing.screenHorizontal, vertical = 6.dp)
                                ) {
                                    if (lyricLineMode == LyricLineMode.OVER_BOTTOM) {
                                        PlayerLyricsPreview(
                                            currentLyricLine = currentLyricLine,
                                            nextLyricLine = nextLyricLine,
                                            thirdLyricLine = thirdLyricLine,
                                            hasSynchronizedLyrics = uiState.hasSynchronizedLyrics,
                                            onClick = onOpenKaraoke,
                                            isFetchingLyrics = uiState.isFetchingLyrics,
                                            lyricLineMode = lyricLineMode,
                                            lineCount = visibleLyricLines,
                                            horizontalPadding = 0.dp
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }
                                    PlayerTrackInfo(
                                        title = song.displayTitle,
                                        artist = song.displayArtist,
                                        album = song.displayAlbum,
                                        isFavorite = uiState.isFavorite,
                                        onToggleFavorite = onToggleFavorite,
                                        horizontalPadding = 0.dp,
                                        useSerifFont = true,
                                        qualityBadge = song.audioQualityLabel(),
                                        onMenuClick = onOpenMenuModal,
                                        highContrast = true
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .widthIn(max = 560.dp)
                                    .fillMaxWidth()
                                    .padding(
                                        start = OniSkin.spacing.screenHorizontal,
                                        end = OniSkin.spacing.screenHorizontal,
                                        bottom = 8.dp
                                    )
                            ) {
                                PlayerControllerCard(
                                    uiState = uiState,
                                    currentLyricLine = currentLyricLine,
                                    nextLyricLine = nextLyricLine,
                                    thirdLyricLine = thirdLyricLine,
                                    lyricLineMode = lyricLineMode,
                                    visibleLyricLines = visibleLyricLines,
                                    seekBarStyle = seekBarStyle,
                                    beatEnergy = beatEnergy,
                                    onOpenKaraoke = onOpenKaraoke,
                                    onSeek = onSeek,
                                    onTogglePlayPause = onTogglePlayPause,
                                    onSkipNext = onSkipNext,
                                    onSkipPrevious = onSkipPrevious,
                                    onToggleShuffle = onToggleShuffle,
                                    onToggleRepeat = onToggleRepeat,
                                    onSelectShuffleType = onSelectShuffleType,
                                    onSelectRepeatMode = onSelectRepeatMode,
                                    onToggleAbLoop = onToggleAbLoop,
                                    onClearAbLoop = onClearAbLoop,
                                    bookmarks = bookmarks,
                                    sleepTimerResumePoint = sleepTimerResumePoint,
                                    onOpenBookmarks = onOpenBookmarks,
                                    onResumeFromSleepTimer = onResumeFromSleepTimer,
                                    onDismissSleepTimerResume = onDismissSleepTimerResume
                                )
                            }
                        }
                    } else {
                        // Portrait composition:
                        // Artwork fills remaining vertical space above the controller card so metadata
                        // and controls never collide at any font scale or viewport height.
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clipToBounds()
                                    .pointerInput(uiState.position, uiState.duration, doubleTapSeekSeconds, isRtl) {
                                        detectTapGestures(
                                            onDoubleTap = { offset ->
                                                val stepMs = doubleTapSeekSeconds.coerceIn(5, 60) * 1000L
                                                val tappedLeft = offset.x < size.width / 2f
                                                val seekForward = if (isRtl) tappedLeft else !tappedLeft
                                                val target = if (seekForward) {
                                                    (uiState.position + stepMs).coerceAtMost(uiState.duration.coerceAtLeast(0L))
                                                } else {
                                                    (uiState.position - stepMs).coerceAtLeast(0L)
                                                }
                                                onSeek(target)
                                            }
                                        )
                                    }
                                    .pointerInput(swipeUpQueueEnabled) {
                                        if (!swipeUpQueueEnabled) return@pointerInput
                                        var dy = 0f
                                        detectVerticalDragGestures(
                                            onDragStart = { dy = 0f },
                                            onDragEnd = {
                                                if (dy < -90f) onOpenQueue()
                                                dy = 0f
                                            },
                                            onDragCancel = { dy = 0f },
                                            onVerticalDrag = { _, dragAmount -> dy += dragAmount }
                                        )
                                    }
                            ) {
                                if (audioVisualizerMode == AudioVisualizerMode.OFF.ordinal) {
                                    Crossfade(
                                        targetState = song.albumArtUri,
                                        animationSpec = tween(durationMillis = effectParams.crossfadeDurationMs),
                                        label = "portrait_artwork_crossfade"
                                    ) { artworkUri ->
                                        OniArtwork(
                                            artworkUri = artworkUri,
                                            contentDescription = "Album art for ${song.displayTitle}",
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    val pulse = artworkPulseScaleState?.value ?: 1.0f
                                                    scaleX = pulse
                                                    scaleY = pulse
                                                    translationY = artworkParallaxYState?.value ?: 0f
                                                },
                                            shape = RectangleShape,
                                            elevation = 0.dp,
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                } else {
                                    AudioSpectrumVisualizer(
                                        mode = AudioVisualizerMode.entries.getOrElse(audioVisualizerMode) { AudioVisualizerMode.BARS },
                                        audioSessionId = audioSessionId,
                                        isPlaying = uiState.isPlaying,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp)
                                        .align(Alignment.TopCenter)
                                        .background(
                                            Brush.verticalGradient(
                                                0f to Color.Black.copy(alpha = 0.88f),
                                                0.35f to Color.Black.copy(alpha = 0.50f),
                                                0.72f to Color.Black.copy(alpha = 0.14f),
                                                1f to Color.Transparent
                                            )
                                        )
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(0.65f)
                                        .align(Alignment.BottomCenter)
                                        .background(
                                            Brush.verticalGradient(
                                                0f to Color.Transparent,
                                                0.18f to (if (showAmbientGlow) ambientGlowColor.copy(alpha = effectParams.ambientGlowTopAlpha) else Color.Black.copy(alpha = 0.18f)),
                                                0.36f to (if (showAmbientGlow) ambientGlowColor.copy(alpha = effectParams.ambientGlowMidAlpha) else Color.Black.copy(alpha = 0.46f)),
                                                0.56f to Color.Black.copy(alpha = 0.72f),
                                                0.74f to Color.Black.copy(alpha = 0.91f),
                                                0.88f to Color.Black.copy(alpha = 0.98f),
                                                1f to Color.Black
                                            )
                                        )
                                )

                                PlayerTopBar(
                                    title = "",
                                    onNavigateBack = onNavigateBack,
                                    onQueueClick = onOpenQueue,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .widthIn(max = 720.dp)
                                        .fillMaxWidth()
                                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                                        .padding(horizontal = OniSkin.spacing.screenHorizontal)
                                )

                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .widthIn(max = 560.dp)
                                        .fillMaxWidth()
                                        .padding(
                                            start = OniSkin.spacing.screenHorizontal,
                                            end = OniSkin.spacing.screenHorizontal,
                                            bottom = 6.dp
                                        )
                                ) {
                                    if (lyricLineMode == LyricLineMode.OVER_BOTTOM) {
                                        PlayerLyricsPreview(
                                            currentLyricLine = currentLyricLine,
                                            nextLyricLine = nextLyricLine,
                                            thirdLyricLine = thirdLyricLine,
                                            hasSynchronizedLyrics = uiState.hasSynchronizedLyrics,
                                            onClick = onOpenKaraoke,
                                            isFetchingLyrics = uiState.isFetchingLyrics,
                                            lyricLineMode = lyricLineMode,
                                            lineCount = visibleLyricLines,
                                            horizontalPadding = 0.dp
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }
                                    PlayerTrackInfo(
                                        title = song.displayTitle,
                                        artist = song.displayArtist,
                                        album = song.displayAlbum,
                                        isFavorite = uiState.isFavorite,
                                        onToggleFavorite = onToggleFavorite,
                                        horizontalPadding = 0.dp,
                                        useSerifFont = true,
                                        qualityBadge = song.audioQualityLabel(),
                                        onMenuClick = onOpenMenuModal,
                                        highContrast = true
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .widthIn(max = 560.dp)
                                    .fillMaxWidth()
                                    .padding(
                                        start = OniSkin.spacing.screenHorizontal,
                                        end = OniSkin.spacing.screenHorizontal,
                                        bottom = 4.dp
                                    )
                            ) {
                                PlayerControllerCard(
                                    uiState = uiState,
                                    currentLyricLine = currentLyricLine,
                                    nextLyricLine = nextLyricLine,
                                    thirdLyricLine = thirdLyricLine,
                                    lyricLineMode = lyricLineMode,
                                    visibleLyricLines = visibleLyricLines,
                                    seekBarStyle = seekBarStyle,
                                    beatEnergy = beatEnergy,
                                    onOpenKaraoke = onOpenKaraoke,
                                    onSeek = onSeek,
                                    onTogglePlayPause = onTogglePlayPause,
                                    onSkipNext = onSkipNext,
                                    onSkipPrevious = onSkipPrevious,
                                    onToggleShuffle = onToggleShuffle,
                                    onToggleRepeat = onToggleRepeat,
                                    onSelectShuffleType = onSelectShuffleType,
                                    onSelectRepeatMode = onSelectRepeatMode,
                                    onToggleAbLoop = onToggleAbLoop,
                                    onClearAbLoop = onClearAbLoop,
                                    bookmarks = bookmarks,
                                    sleepTimerResumePoint = sleepTimerResumePoint,
                                    onOpenBookmarks = onOpenBookmarks,
                                    onResumeFromSleepTimer = onResumeFromSleepTimer,
                                    onDismissSleepTimerResume = onDismissSleepTimerResume
                                )
                            }
                        }
                    }
                } else {
                    // Landscape Responsive Two-Pane Layout
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                            .padding(horizontal = OniSkin.spacing.screenHorizontal, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        PlayerTopBar(
                            title = "NOW PLAYING",
                            subtitle = song.displayAlbum,
                            onNavigateBack = onNavigateBack,
                            onQueueClick = onOpenQueue,
                            modifier = Modifier.widthIn(max = 1040.dp)
                        )

                        Row(
                            modifier = Modifier
                                .widthIn(max = 1040.dp)
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(0.42f)
                                    .fillMaxHeight(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                val landscapeArtMax = (availableHeight - 88.dp).coerceIn(88.dp, 320.dp)
                                if (audioVisualizerMode == AudioVisualizerMode.OFF.ordinal) {
                                    PlayerArtwork(
                                        song = song,
                                        isPlaying = uiState.isPlaying,
                                        maxSize = landscapeArtMax,
                                        horizontalPadding = 0.dp,
                                        onClick = onTogglePlayPause
                                    )
                                } else {
                                    AudioSpectrumVisualizer(
                                        mode = AudioVisualizerMode.entries.getOrElse(audioVisualizerMode) { AudioVisualizerMode.BARS },
                                        audioSessionId = audioSessionId,
                                        isPlaying = uiState.isPlaying,
                                        modifier = Modifier
                                            .size(landscapeArtMax)
                                            .clip(OniSkin.artwork.shape)
                                    )
                                }
                            }

                            val rightPaneScrollState = rememberScrollState()
                            Column(
                                modifier = Modifier
                                    .weight(0.58f)
                                    .fillMaxHeight()
                                    .verticalScroll(rightPaneScrollState),
                                verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm, Alignment.CenterVertically),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                PlayerTrackInfo(
                                    title = song.displayTitle,
                                    artist = song.displayArtist,
                                    album = song.displayAlbum,
                                    isFavorite = uiState.isFavorite,
                                    onToggleFavorite = onToggleFavorite,
                                    horizontalPadding = 0.dp,
                                    useSerifFont = true,
                                    qualityBadge = song.audioQualityLabel(),
                                    onMenuClick = onOpenMenuModal,
                                    highContrast = true
                                )

                                PlayerProgress(
                                    positionMs = uiState.position,
                                    durationMs = uiState.duration,
                                    onSeek = onSeek,
                                    horizontalPadding = 0.dp,
                                    seekBarStyle = seekBarStyle,
                                    beatEnergy = beatEnergy,
                                    isPlaying = uiState.isPlaying,
                                    loopStartMs = uiState.loopStartMs,
                                    loopEndMs = uiState.loopEndMs,
                                    loopEnabled = uiState.loopEnabled,
                                    bookmarkPositionsMs = bookmarks.map { it.positionMs }
                                )

                                com.example.ui.player.components.PlayerBookmarksQuickBar(
                                    positionMs = uiState.position,
                                    durationMs = uiState.duration,
                                    bookmarks = bookmarks,
                                    sleepTimerResumePoint = sleepTimerResumePoint,
                                    onSeek = onSeek,
                                    onOpenBookmarks = onOpenBookmarks,
                                    onResumeFromSleepTimer = onResumeFromSleepTimer,
                                    onDismissSleepTimerResume = onDismissSleepTimerResume
                                )

                                PlayerPlaybackControls(
                                    isPlaying = uiState.isPlaying,
                                    isPreparing = uiState.isPreparing,
                                    isShuffle = uiState.isShuffle,
                                    isRepeat = uiState.isRepeat,
                                    playbackDelayCountdown = uiState.playbackDelayCountdown,
                                    playbackDelayTotalSeconds = uiState.playbackDelayTotalSeconds,
                                    onTogglePlayPause = onTogglePlayPause,
                                    onSkipNext = onSkipNext,
                                    onSkipPrevious = onSkipPrevious,
                                    onToggleShuffle = onToggleShuffle,
                                    onToggleRepeat = onToggleRepeat,
                                    horizontalPadding = 0.dp,
                                    shuffleType = uiState.shuffleType,
                                    repeatMode = uiState.repeatMode,
                                    onSelectShuffleType = onSelectShuffleType,
                                    onSelectRepeatMode = onSelectRepeatMode,
                                    trackKey = song.id,
                                    currentPositionMs = uiState.position,
                                    durationMs = uiState.duration,
                                    onSeek = onSeek
                                )

                                PlayerFeatureActions(
                                    onLyricsClick = onOpenKaraoke,
                                    floatingLyricsEnabled = uiState.floatingLyricsEnabled,
                                    onToggleFloatingLyrics = onToggleFloatingLyrics,
                                    isSleepTimerRunning = uiState.isSleepTimerRunning,
                                    sleepTimerMinutesLeft = uiState.sleepTimerMinutesLeft,
                                    onSleepTimerClick = onOpenSleepTimer,
                                    onEditTagsClick = onOpenTagEditor,
                                    onDeleteClick = onDeleteClick,
                                    horizontalPadding = 0.dp,
                                    buttonHeight = 48.dp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerControllerCard(
    uiState: PlayerUiState,
    currentLyricLine: String?,
    nextLyricLine: String?,
    thirdLyricLine: String?,
    lyricLineMode: LyricLineMode,
    visibleLyricLines: Int,
    seekBarStyle: SeekBarStyle,
    beatEnergy: Float,
    onOpenKaraoke: () -> Unit,
    onSeek: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onSelectShuffleType: (ShuffleType?) -> Unit,
    onSelectRepeatMode: (RepeatMode) -> Unit,
    onToggleAbLoop: () -> Unit = {},
    onClearAbLoop: () -> Unit = {},
    bookmarks: List<com.example.data.preferences.PlaybackBookmark> = emptyList(),
    sleepTimerResumePoint: MusicPlayerViewModel.SleepTimerResumePoint? = null,
    onOpenBookmarks: (() -> Unit)? = null,
    onResumeFromSleepTimer: () -> Unit = {},
    onDismissSleepTimerResume: () -> Unit = {}
) {
    val glassEnabled = LocalGlassEffectEnabled.current
    val surfaceStyle = if (glassEnabled) OniSkin.surfaces.frosted else OniSkin.surfaces.soft
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(OniSkin.shapes.xxl)
            .background(surfaceStyle.containerColor)
            .border(
                surfaceStyle.borderStroke ?: BorderStroke(
                    1.dp,
                    OniSkin.colors.outline.copy(alpha = 0.5f)
                ),
                OniSkin.shapes.xxl
            )
    ) {
        if (glassEnabled) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.02f),
                                Color.White.copy(alpha = 0.14f),
                                Color.White.copy(alpha = 0.02f)
                            )
                        )
                    )
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            if (lyricLineMode == LyricLineMode.UNDERNEATH) {
                PlayerLyricsPreview(
                    currentLyricLine = currentLyricLine,
                    nextLyricLine = nextLyricLine,
                    thirdLyricLine = thirdLyricLine,
                    hasSynchronizedLyrics = uiState.hasSynchronizedLyrics,
                    onClick = onOpenKaraoke,
                    isFetchingLyrics = uiState.isFetchingLyrics,
                    lyricLineMode = lyricLineMode,
                    lineCount = visibleLyricLines,
                    horizontalPadding = 0.dp
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .height(1.dp)
                        .background(OniSkin.colors.outline.copy(alpha = 0.28f))
                )

                Spacer(modifier = Modifier.height(10.dp))
            }

            if (uiState.loopStartMs != null || uiState.loopEnabled) {
                val loopLabel = when {
                    uiState.loopEnabled && uiState.loopStartMs != null && uiState.loopEndMs != null ->
                        "Loop A–B (${formatAbTime(uiState.loopStartMs)}–${formatAbTime(uiState.loopEndMs)}) · Tap to clear"
                    uiState.loopStartMs != null ->
                        "Point A set at ${formatAbTime(uiState.loopStartMs)} · Tap to set B"
                    else -> "A–B Loop"
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    AssistChip(
                        onClick = if (uiState.loopEnabled) onClearAbLoop else onToggleAbLoop,
                        label = { Text(loopLabel, style = OniSkin.typography.caption, fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.heightIn(min = 36.dp).testTag("player_ab_loop_chip")
                    )
                }
            }

            PlayerProgress(
                positionMs = uiState.position,
                durationMs = uiState.duration,
                onSeek = onSeek,
                horizontalPadding = 0.dp,
                seekBarStyle = seekBarStyle,
                beatEnergy = beatEnergy,
                isPlaying = uiState.isPlaying,
                loopStartMs = uiState.loopStartMs,
                loopEndMs = uiState.loopEndMs,
                loopEnabled = uiState.loopEnabled,
                bookmarkPositionsMs = bookmarks.map { it.positionMs }
            )

            com.example.ui.player.components.PlayerBookmarksQuickBar(
                positionMs = uiState.position,
                durationMs = uiState.duration,
                bookmarks = bookmarks,
                sleepTimerResumePoint = sleepTimerResumePoint,
                onSeek = onSeek,
                onOpenBookmarks = onOpenBookmarks,
                onResumeFromSleepTimer = onResumeFromSleepTimer,
                onDismissSleepTimerResume = onDismissSleepTimerResume
            )

            Spacer(modifier = Modifier.height(8.dp))

            PlayerPlaybackControls(
                isPlaying = uiState.isPlaying,
                isPreparing = uiState.isPreparing,
                isShuffle = uiState.isShuffle,
                isRepeat = uiState.isRepeat,
                playbackDelayCountdown = uiState.playbackDelayCountdown,
                playbackDelayTotalSeconds = uiState.playbackDelayTotalSeconds,
                onTogglePlayPause = onTogglePlayPause,
                onSkipNext = onSkipNext,
                onSkipPrevious = onSkipPrevious,
                onToggleShuffle = onToggleShuffle,
                onToggleRepeat = onToggleRepeat,
                horizontalPadding = 0.dp,
                shuffleType = uiState.shuffleType,
                repeatMode = uiState.repeatMode,
                onSelectShuffleType = onSelectShuffleType,
                onSelectRepeatMode = onSelectRepeatMode,
                trackKey = uiState.currentSong?.id,
                currentPositionMs = uiState.position,
                durationMs = uiState.duration,
                onSeek = onSeek
            )
        }
    }
}

private fun formatAbTime(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    return "%d:%02d".format(totalSec / 60L, totalSec % 60L)
}
