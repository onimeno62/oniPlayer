package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.data.preferences.oniSettingsDataStore
import com.example.data.database.OniDatabase
import com.example.data.entity.EqualizerPresetEntity
import com.example.data.entity.SongEntity
import com.example.data.entity.PlaylistEntity
import com.example.data.entity.ArtistSummaryEntity
import com.example.data.api.GeminiMusicService
import com.example.data.repository.MusicRepository
import com.example.data.preferences.PlayerSettings
import com.example.data.preferences.PlayerSettingsStore
import com.example.playback.AbLoopState
import com.example.playback.OniAudioEngine
import com.example.playback.RepeatMode
import com.example.playback.ShuffleMode
import com.example.playback.ShuffleType
import com.example.playback.SleepTimerMode
import com.example.ui.player.model.PlayerUiState
import com.example.ui.theme.OniTheme
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

private val android.content.Context.dataStore: DataStore<Preferences> get() = oniSettingsDataStore
private val AUTO_SEARCH_ARTIST_DATA_KEY = AppearancePreferencesDelegate.AUTO_SEARCH_ARTIST_DATA_KEY
private val AUTO_SEARCH_WIFI_ONLY_KEY = AppearancePreferencesDelegate.AUTO_SEARCH_WIFI_ONLY_KEY
private val AUTO_DOWNLOAD_LYRICS_KEY = AppearancePreferencesDelegate.AUTO_DOWNLOAD_LYRICS_KEY
private val AUTO_DOWNLOAD_LYRICS_WIFI_ONLY_KEY = AppearancePreferencesDelegate.AUTO_DOWNLOAD_LYRICS_WIFI_ONLY_KEY
private val PLAYBACK_DELAY_KEY = AppearancePreferencesDelegate.PLAYBACK_DELAY_KEY
private val CROSSFADE_ENABLED_KEY = AppearancePreferencesDelegate.CROSSFADE_ENABLED_KEY
private val CROSSFADE_DURATION_KEY = AppearancePreferencesDelegate.CROSSFADE_DURATION_KEY

class EngineStateFlowDelegate<T>(
    private val flow: StateFlow<T>,
    private val setter: (T) -> Unit
) {
    var value: T
        get() = flow.value
        set(v) { setter(v) }
}

class MusicPlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val TAG = "MusicPlayerViewModel"

    private val database = OniDatabase.getDatabase(application)
    private val repository = MusicRepository(application, database.songDao())
    val audioEngine = OniAudioEngine.getInstance(application)
    val karaokeMicEngine = com.example.ui.lyrics.KaraokeMicEngine()

    // Library scroll position persistence
    var libraryScrollIndex: Int = 0
    var libraryScrollOffset: Int = 0

    // Scroll positions for ArtistsScreen
    var artistsGridIndex: Int = 0
    var artistsGridOffset: Int = 0
    var artistsListIndex: Int = 0
    var artistsListOffset: Int = 0

    // Scroll positions for AlbumsScreen
    var albumsGridIndex: Int = 0
    var albumsGridOffset: Int = 0
    var albumsListIndex: Int = 0
    var albumsListOffset: Int = 0

    // Scroll positions for SongsListView Grid
    var songsGridIndex: Int = 0
    var songsGridOffset: Int = 0

    // Scroll positions for GroupedListView (Folders, Genres, etc.)
    var groupedGridIndex: Int = 0
    var groupedGridOffset: Int = 0
    var groupedListIndex: Int = 0
    var groupedListOffset: Int = 0

    // Scroll positions for PlaylistsScreen
    var playlistsGridIndex: Int = 0
    var playlistsGridOffset: Int = 0
    var playlistsListIndex: Int = 0
    var playlistsListOffset: Int = 0

    private val appearancePrefs = AppearancePreferencesDelegate(application, viewModelScope)

    val currentTheme: StateFlow<OniTheme> get() = appearancePrefs.currentTheme
    val selectedThemeOption: StateFlow<String> get() = appearancePrefs.selectedThemeOption
    val customAccentColor: StateFlow<String> get() = appearancePrefs.customAccentColor
    val materialYouEnabled: StateFlow<Boolean> get() = appearancePrefs.materialYouEnabled
    val useArtworkAccent: StateFlow<Boolean> get() = appearancePrefs.useArtworkAccent
    val uiFontScale: StateFlow<Float> get() = appearancePrefs.uiFontScale
    val glassEffectEnabled: StateFlow<Boolean> get() = appearancePrefs.glassEffectEnabled
    val blurStrength: StateFlow<Float> get() = appearancePrefs.blurStrength
    val cornerRadius: StateFlow<Float> get() = appearancePrefs.cornerRadius
    val reduceMotionEnabled: StateFlow<Boolean> get() = appearancePrefs.reduceMotionEnabled
    val nowPlayingEffect: StateFlow<Int> get() = appearancePrefs.nowPlayingEffect
    val playerSeekBarStyle: StateFlow<Int> get() = appearancePrefs.playerSeekBarStyle
    val playerLyricMode: StateFlow<Int> get() = appearancePrefs.playerLyricMode
    val playerLyricLines: StateFlow<Int> get() = appearancePrefs.playerLyricLines
    val playerAudioVisualizer: StateFlow<Int> get() = appearancePrefs.playerAudioVisualizer
    val playerBottomNav: StateFlow<Boolean> get() = appearancePrefs.playerBottomNav
    val playerLayoutStyle: StateFlow<Int> get() = appearancePrefs.playerLayoutStyle

    private val _nextSongDelaySeconds = MutableStateFlow(0)
    val nextSongDelaySeconds: StateFlow<Int> = _nextSongDelaySeconds.asStateFlow()

    val playbackDelayCountdown: StateFlow<Int?> = audioEngine.state
        .map { it.autoNextCountdownSeconds }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _crossfadeEnabled = MutableStateFlow(false)
    val crossfadeEnabled: StateFlow<Boolean> = _crossfadeEnabled.asStateFlow()

    private val _crossfadeDurationSeconds = MutableStateFlow(5)
    val crossfadeDurationSeconds: StateFlow<Int> = _crossfadeDurationSeconds.asStateFlow()

    val backgroundTransparency: StateFlow<Float> get() = appearancePrefs.backgroundTransparency

    // Screen selection / Tab state
    private val _currentTab = MutableStateFlow(1) // 0: Songs/Library, 1: Player, 2: Equalizer, 3: Settings
    val currentTab: StateFlow<Int> = _currentTab.asStateFlow()

    // Library category selection & hierarchical navigation states
    private val _activeCategoryIndex = MutableStateFlow<Int?>(null)
    val activeCategoryIndex: StateFlow<Int?> = _activeCategoryIndex.asStateFlow()

    private val _selectedGroup = MutableStateFlow<String?>(null)
    val selectedGroup: StateFlow<String?> = _selectedGroup.asStateFlow()

    private val _activePlaylist = MutableStateFlow<PlaylistEntity?>(null)
    val activePlaylist: StateFlow<PlaylistEntity?> = _activePlaylist.asStateFlow()

    private val _activeSmartPlaylistType = MutableStateFlow<String?>(null)
    val activeSmartPlaylistType: StateFlow<String?> = _activeSmartPlaylistType.asStateFlow()

    // Store the context where the currently playing song was selected from
    private val _playedCategoryIndex = MutableStateFlow<Int?>(null)
    val playedCategoryIndex: StateFlow<Int?> = _playedCategoryIndex.asStateFlow()

    private val _playedSelectedGroup = MutableStateFlow<String?>(null)
    val playedSelectedGroup: StateFlow<String?> = _playedSelectedGroup.asStateFlow()

    private val _playedActivePlaylist = MutableStateFlow<PlaylistEntity?>(null)
    val playedActivePlaylist: StateFlow<PlaylistEntity?> = _playedActivePlaylist.asStateFlow()

    private val _playedActiveSmartPlaylistType = MutableStateFlow<String?>(null)
    val playedActiveSmartPlaylistType: StateFlow<String?> = _playedActiveSmartPlaylistType.asStateFlow()

    fun setActiveCategoryIndex(index: Int?) {
        _activeCategoryIndex.value = index
        _selectedGroup.value = null
        _activePlaylist.value = null
        _activeSmartPlaylistType.value = null
    }

    fun setSelectedGroup(group: String?) {
        _selectedGroup.value = group
    }

    fun setActivePlaylist(playlist: PlaylistEntity?) {
        _activePlaylist.value = playlist
    }

    fun setActiveSmartPlaylistType(type: String?) {
        _activeSmartPlaylistType.value = type
    }

    fun goBackToLibraryContext() {
        val playedCategory = _playedCategoryIndex.value
        if (playedCategory != null) {
            _activeCategoryIndex.value = playedCategory
            _selectedGroup.value = _playedSelectedGroup.value
            _activePlaylist.value = _playedActivePlaylist.value
            _activeSmartPlaylistType.value = _playedActiveSmartPlaylistType.value
        } else {
            inferAndSetLibraryContextForCurrentSong()
        }
        _currentTab.value = 0
    }

    fun inferAndSetLibraryContextForCurrentSong() {
        val current = audioEngine.currentSong.value ?: return
        if (_activeCategoryIndex.value != null) return

        val artist = current.customArtist ?: current.artist
        if (artist.isNotBlank() && artist != "Unknown Artist" && artist != "<unknown>") {
            _activeCategoryIndex.value = 3
            _selectedGroup.value = artist
            return
        }

        val filePath = current.filePath
        val folderPath = try {
            File(filePath).parentFile?.absolutePath ?: "Internal"
        } catch (_: Exception) {
            "Internal"
        }
        if (folderPath.isNotBlank()) {
            _activeCategoryIndex.value = 1
            _selectedGroup.value = folderPath
            return
        }

        _activeCategoryIndex.value = 0
        _selectedGroup.value = null
    }

    // Scanning status
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    // Lyrics fetching state
    private val _isFetchingLyrics = MutableStateFlow(false)
    val isFetchingLyrics: StateFlow<Boolean> = _isFetchingLyrics.asStateFlow()

    // Lyrics configuration states
    private val _isAutoDownloadEnabled = MutableStateFlow(true)
    val isAutoDownloadEnabled: StateFlow<Boolean> = _isAutoDownloadEnabled.asStateFlow()

    // Only auto-download lyrics on Wi-Fi (default off so existing behaviour is unchanged)
    private val _isAutoDownloadWifiOnly = MutableStateFlow(false)
    val isAutoDownloadWifiOnly: StateFlow<Boolean> = _isAutoDownloadWifiOnly.asStateFlow()

    // Songs whose lyrics were already resolved/attempted this session (prevents refetch loops).
    private val lyricsAttemptedIds = mutableSetOf<String>()
    // Number of auto lyric downloads currently running (main-thread only).
    private var lyricsFetchesInFlight = 0

    private val _floatingLyricsEnabled = EngineStateFlowDelegate(audioEngine.floatingLyricsEnabled) { audioEngine.setFloatingLyricsEnabled(it) }
    val floatingLyricsEnabled: StateFlow<Boolean> = audioEngine.floatingLyricsEnabled

    // Online Tag Edit state
    private val _isOptimizingTags = MutableStateFlow(false)
    val isOptimizingTags: StateFlow<Boolean> = _isOptimizingTags.asStateFlow()

    // Active playlist being played
    private val _currentPlaylist = EngineStateFlowDelegate(audioEngine.currentPlaylist) { audioEngine.setPlaylist(it) }
    val currentPlaylist: StateFlow<List<SongEntity>> = audioEngine.currentPlaylist

    private val _pendingDeleteRequest = MutableSharedFlow<android.content.IntentSender>(extraBufferCapacity = 1)
    val pendingDeleteRequest: SharedFlow<android.content.IntentSender> = _pendingDeleteRequest.asSharedFlow()

    // Shuffle and Repeat modes
    private val _isShuffle = EngineStateFlowDelegate(audioEngine.isShuffle) { audioEngine.setShuffle(it) }
    val isShuffle: StateFlow<Boolean> = audioEngine.isShuffle

    private val _isRepeat = EngineStateFlowDelegate(audioEngine.isRepeat) { audioEngine.setRepeat(it) }
    val isRepeat: StateFlow<Boolean> = audioEngine.isRepeat

    private val _shuffleMode = EngineStateFlowDelegate(audioEngine.shuffleMode) { audioEngine.setShuffleMode(it) }
    val shuffleMode: StateFlow<ShuffleMode> = audioEngine.shuffleMode

    /** Poweramp-style shuffle scope (songs / albums / songs & albums / whole library). */
    val shuffleType: StateFlow<ShuffleType> = audioEngine.shuffleType

    /** Poweramp-style repeat mode (off / list / song / single song). */
    val repeatMode: StateFlow<RepeatMode> = audioEngine.repeatMode

    data class SearchLaunchRequest(
        val query: String = "",
        val expandFilters: Boolean = false,
        val nonce: Long = System.nanoTime()
    )

    private val _pendingSearchLaunch = MutableStateFlow<SearchLaunchRequest?>(null)
    val pendingSearchLaunch: StateFlow<SearchLaunchRequest?> = _pendingSearchLaunch.asStateFlow()

    val allSongs: StateFlow<List<SongEntity>> = repository.allSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteSongs: StateFlow<List<SongEntity>> = repository.favoriteSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPresets: StateFlow<List<EqualizerPresetEntity>> = repository.allPresets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPlaylists: StateFlow<List<PlaylistEntity>> = repository.allPlaylists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allArtistSummaries: StateFlow<List<ArtistSummaryEntity>> = repository.allArtistSummaries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentSong: StateFlow<SongEntity?> = audioEngine.currentSong
    val isPlaying: StateFlow<Boolean> = audioEngine.isPlaying
    val position: StateFlow<Long> = audioEngine.position
    val duration: StateFlow<Long> = audioEngine.duration
    val isPreparing: StateFlow<Boolean> = audioEngine.isPreparing
    val audioSessionId: StateFlow<Int> = audioEngine.state.map { it.audioSessionId }
        .stateIn(viewModelScope, SharingStarted.Eagerly, -1)

    // Engine-level pro settings exposed once from the single DataStore source.
    val playerSettings: StateFlow<PlayerSettings> = PlayerSettingsStore.settings(application.applicationContext)
        .stateIn(viewModelScope, SharingStarted.Eagerly, PlayerSettings())

    // Smart Sleep Timer (duration with smooth fade-out, end-of-track, finish-queue, +5m extend)
    private val _sleepTimerMinutesLeft = MutableStateFlow(0)
    val sleepTimerMinutesLeft: StateFlow<Int> = _sleepTimerMinutesLeft.asStateFlow()

    private val _isSleepTimerRunning = MutableStateFlow(false)
    val isSleepTimerRunning: StateFlow<Boolean> = _isSleepTimerRunning.asStateFlow()

    private val _sleepTimerMode = MutableStateFlow(SleepTimerMode.DURATION)
    val sleepTimerMode: StateFlow<SleepTimerMode> = _sleepTimerMode.asStateFlow()

    data class SleepTimerResumePoint(
        val songId: String,
        val songTitle: String,
        val positionMs: Long
    )

    private val _sleepTimerResumePoint = MutableStateFlow<SleepTimerResumePoint?>(null)
    val sleepTimerResumePoint: StateFlow<SleepTimerResumePoint?> = _sleepTimerResumePoint.asStateFlow()

    fun dismissSleepTimerResume() {
        _sleepTimerResumePoint.value = null
    }

    fun resumeFromSleepTimer() {
        val point = _sleepTimerResumePoint.value ?: return
        _sleepTimerResumePoint.value = null
        if (audioEngine.currentSong.value?.id == point.songId) {
            seekTo(point.positionMs)
            if (!audioEngine.isPlaying.value) togglePlayPause()
        } else {
            val target = allSongs.value.firstOrNull { it.id == point.songId } ?: return
            playSong(target, listOf(target))
            seekTo(point.positionMs)
        }
    }

    private fun captureSleepTimerResumePoint() {
        val song = audioEngine.currentSong.value ?: return
        val pos = audioEngine.state.value.positionMs.coerceAtLeast(0L)
        if (pos > 0L) {
            _sleepTimerResumePoint.value = SleepTimerResumePoint(
                songId = song.id,
                songTitle = song.displayTitle,
                positionMs = pos
            )
        }
    }

    private var sleepTimerJob: Job? = null
    private var sleepFadeJob: Job? = null

    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        sleepFadeJob?.cancel()
        audioEngine.setSleepFadeVolume(1f)
        if (minutes <= 0) {
            _isSleepTimerRunning.value = false
            _sleepTimerMinutesLeft.value = 0
            _sleepTimerMode.value = SleepTimerMode.DURATION
            return
        }
        _sleepTimerMode.value = SleepTimerMode.DURATION
        _isSleepTimerRunning.value = true
        _sleepTimerMinutesLeft.value = minutes
        sleepTimerJob = viewModelScope.launch {
            while (_sleepTimerMinutesLeft.value > 0 && _sleepTimerMode.value == SleepTimerMode.DURATION) {
                val current = _sleepTimerMinutesLeft.value
                val fadeSecs = playerSettings.value.sleepFadeOutSeconds.coerceIn(0, 60)
                if (current == 1 && fadeSecs > 0) {
                    val waitBeforeFadeMs = (60_000L - fadeSecs * 1000L).coerceAtLeast(0L)
                    if (waitBeforeFadeMs > 0L) kotlinx.coroutines.delay(waitBeforeFadeMs)
                    val steps = 20
                    val stepDelayMs = (fadeSecs * 1000L / steps).coerceAtLeast(100L)
                    for (i in 1..steps) {
                        audioEngine.setSleepFadeVolume(1f - i.toFloat() / steps.toFloat())
                        kotlinx.coroutines.delay(stepDelayMs)
                    }
                    captureSleepTimerResumePoint()
                    audioEngine.pause()
                    audioEngine.setSleepFadeVolume(1f)
                    _sleepTimerMinutesLeft.value = 0
                    _isSleepTimerRunning.value = false
                    break
                } else {
                    kotlinx.coroutines.delay(60_000L)
                    if (current <= 1) {
                        captureSleepTimerResumePoint()
                        _sleepTimerMinutesLeft.value = 0
                        _isSleepTimerRunning.value = false
                        audioEngine.pause()
                        audioEngine.setSleepFadeVolume(1f)
                        break
                    } else {
                        _sleepTimerMinutesLeft.value = current - 1
                    }
                }
            }
        }
    }

    fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        sleepFadeJob?.cancel()
        audioEngine.setSleepFadeVolume(1f)
        val initialSongId = audioEngine.currentSong.value?.id ?: return
        _sleepTimerMode.value = SleepTimerMode.END_OF_TRACK
        _sleepTimerMinutesLeft.value = 0
        _isSleepTimerRunning.value = true
        sleepTimerJob = viewModelScope.launch {
            audioEngine.currentSong
                .filterNotNull()
                .collect { song ->
                    if (song.id != initialSongId && _sleepTimerMode.value == SleepTimerMode.END_OF_TRACK && _isSleepTimerRunning.value) {
                        audioEngine.pause()
                        _isSleepTimerRunning.value = false
                        _sleepTimerMode.value = SleepTimerMode.DURATION
                        sleepTimerJob?.cancel()
                    }
                }
        }
    }

    fun setSleepTimerFinishQueue() {
        sleepTimerJob?.cancel()
        sleepFadeJob?.cancel()
        audioEngine.setSleepFadeVolume(1f)
        val queue = audioEngine.currentPlaylist.value
        val lastSongId = queue.lastOrNull()?.id ?: return
        _sleepTimerMode.value = SleepTimerMode.FINISH_QUEUE
        _sleepTimerMinutesLeft.value = 0
        _isSleepTimerRunning.value = true
        var reachedLastSong = audioEngine.currentSong.value?.id == lastSongId
        sleepTimerJob = viewModelScope.launch {
            audioEngine.currentSong
                .filterNotNull()
                .collect { song ->
                    if (_sleepTimerMode.value != SleepTimerMode.FINISH_QUEUE || !_isSleepTimerRunning.value) return@collect
                    if (reachedLastSong && song.id != lastSongId) {
                        audioEngine.pause()
                        _isSleepTimerRunning.value = false
                        _sleepTimerMode.value = SleepTimerMode.DURATION
                        sleepTimerJob?.cancel()
                    } else if (song.id == lastSongId) {
                        reachedLastSong = true
                    }
                }
        }
    }

    fun extendSleepTimer(extraMinutes: Int = 5) {
        if (!_isSleepTimerRunning.value) {
            setSleepTimer(extraMinutes)
            return
        }
        if (_sleepTimerMode.value == SleepTimerMode.DURATION) {
            val next = (_sleepTimerMinutesLeft.value + extraMinutes).coerceAtMost(240)
            audioEngine.setSleepFadeVolume(1f)
            setSleepTimer(next)
        } else {
            setSleepTimer(extraMinutes)
        }
    }

    fun cancelSleepTimer() {
        setSleepTimer(0)
    }

    // A-B Loop (single authoritative state in PlaybackController)
    fun toggleAbLoopPoint() {
        val st = audioEngine.state.value
        val current = AbLoopState(st.loopStartMs, st.loopEndMs, st.loopEnabled)
        val next = current.nextOnTap(st.positionMs, st.durationMs)
        audioEngine.setAbLoop(next.startMs, next.endMs, next.enabled)
    }

    fun clearAbLoop() {
        audioEngine.clearAbLoop()
    }

    fun seekTo(positionMs: Long) {
        audioEngine.seekTo(positionMs)
    }

    fun pausePlayback() {
        audioEngine.pause()
    }

    fun resumePlayback() {
        audioEngine.resume()
    }

    private data class EnginePlaybackState(
        val song: SongEntity?,
        val isPlaying: Boolean,
        val position: Long,
        val duration: Long,
        val isPreparing: Boolean
    )

    private data class EngineQueueState(
        val isShuffle: Boolean,
        val shuffleType: ShuffleType,
        val repeatMode: RepeatMode,
        val queue: List<SongEntity>,
        val favoriteIds: Set<String>
    )

    private data class PlayerFeaturesState(
        val floatingLyrics: Boolean,
        val delayCountdown: Int?,
        val timerMinutes: Int,
        val timerRunning: Boolean,
        val isFetchingLyrics: Boolean
    )

    val playerUiState: StateFlow<PlayerUiState> = combine(
        combine(audioEngine.currentSong, audioEngine.isPlaying, audioEngine.position, audioEngine.duration, audioEngine.isPreparing) { song, playing, pos, dur, prep ->
            EnginePlaybackState(song, playing, pos, dur, prep)
        },
        combine(audioEngine.isShuffle, audioEngine.shuffleType, audioEngine.repeatMode, audioEngine.currentPlaylist, favoriteSongs) { shuf, shufType, rep, q, favs ->
            EngineQueueState(shuf, shufType, rep, q, favs.map { it.id }.toSet())
        },
        combine(
            combine(floatingLyricsEnabled, playbackDelayCountdown, _sleepTimerMinutesLeft, _isSleepTimerRunning, isFetchingLyrics) { floatLrc, delaySec, timerMin, timerRun, fetching ->
                PlayerFeaturesState(floatLrc, delaySec, timerMin, timerRun, fetching)
            },
            audioEngine.state.map { Triple(it.loopStartMs, it.loopEndMs, it.loopEnabled) }.distinctUntilChanged(),
            _sleepTimerMode
        ) { features, loopTriple, timerMode ->
            Triple(features, loopTriple, timerMode)
        }
    ) { playback, queueState, extra ->
        val (features, loopTriple, timerMode) = extra
        PlayerUiState(
            currentSong = playback.song,
            isPlaying = playback.isPlaying,
            isPreparing = playback.isPreparing,
            position = playback.position,
            duration = playback.duration,
            isShuffle = queueState.isShuffle,
            isRepeat = queueState.repeatMode == RepeatMode.ONE,
            isFavorite = playback.song != null && queueState.favoriteIds.contains(playback.song.id),
            queue = queueState.queue,
            floatingLyricsEnabled = features.floatingLyrics,
            playbackDelayCountdown = features.delayCountdown,
            playbackDelayTotalSeconds = _nextSongDelaySeconds.value,
            sleepTimerMinutesLeft = features.timerMinutes,
            isSleepTimerRunning = features.timerRunning,
            isFetchingLyrics = features.isFetchingLyrics,
            shuffleType = queueState.shuffleType,
            repeatMode = queueState.repeatMode,
            loopStartMs = loopTriple.first,
            loopEndMs = loopTriple.second,
            loopEnabled = loopTriple.third,
            sleepTimerMode = timerMode
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlayerUiState()
    )

    private val playlistAndEq by lazy {
        PlaylistAndEqDelegate(
            scope = viewModelScope,
            audioEngine = audioEngine,
            repository = repository,
            songDao = database.songDao(),
            activePlaylist = _activePlaylist
        )
    }

    val currentPresetName: StateFlow<String> get() = playlistAndEq.currentPresetName
    val eqBand60Hz: StateFlow<Float> get() = playlistAndEq.eqBand60Hz
    val eqBand230Hz: StateFlow<Float> get() = playlistAndEq.eqBand230Hz
    val eqBand910Hz: StateFlow<Float> get() = playlistAndEq.eqBand910Hz
    val eqBand4kHz: StateFlow<Float> get() = playlistAndEq.eqBand4kHz
    val eqBand14kHz: StateFlow<Float> get() = playlistAndEq.eqBand14kHz
    val eqBassBoost: StateFlow<Float> get() = playlistAndEq.eqBassBoost
    val eqVirtualizer: StateFlow<Float> get() = playlistAndEq.eqVirtualizer
    val isVocalReductionActive: StateFlow<Boolean> get() = playlistAndEq.isVocalReductionActive

    private val lyricsTranslationCache = mutableMapOf<String, String>()

    init {
        scanAndLoad()

        viewModelScope.launch {
            try {
                getApplication<Application>().dataStore.data.collect { preferences ->
                    appearancePrefs.applyFromPreferences(preferences)
                    _autoSearchArtistData.value = preferences[AUTO_SEARCH_ARTIST_DATA_KEY] ?: true
                    _autoSearchWifiOnly.value = preferences[AUTO_SEARCH_WIFI_ONLY_KEY] ?: true
                    _isAutoDownloadEnabled.value = preferences[AUTO_DOWNLOAD_LYRICS_KEY] ?: true
                    _isAutoDownloadWifiOnly.value = preferences[AUTO_DOWNLOAD_LYRICS_WIFI_ONLY_KEY] ?: false

                    val savedDelay = preferences[PLAYBACK_DELAY_KEY] ?: 0
                    if (_nextSongDelaySeconds.value != savedDelay) {
                        _nextSongDelaySeconds.value = savedDelay
                        audioEngine.setAutoNextDelay(savedDelay)
                    }

                    val crossfade = preferences[CROSSFADE_ENABLED_KEY] ?: false
                    if (_crossfadeEnabled.value != crossfade) {
                        _crossfadeEnabled.value = crossfade
                        audioEngine.setCrossfadeEnabled(crossfade)
                    }

                    val crossfadeDuration = preferences[CROSSFADE_DURATION_KEY] ?: 5
                    if (_crossfadeDurationSeconds.value != crossfadeDuration) {
                        _crossfadeDurationSeconds.value = crossfadeDuration
                        audioEngine.setCrossfadeDuration(crossfadeDuration)
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e(TAG, "Error loading preferences: ${e.message}")
            }
        }

        // Resolve lyrics whenever the playing track changes (auto-advance, notification, widget,
        // headset buttons...), not only when a song is tapped in the library.
        viewModelScope.launch {
            audioEngine.currentSong
                .filterNotNull()
                .distinctUntilChangedBy { it.id }
                .collect { song -> ensureLyricsFor(song) }
        }
    }

    private fun scanAndLoad() {
        viewModelScope.launch {
            _isScanning.value = true
            repository.scanAndSyncMusic()
            _isScanning.value = false

            val initialSongs = repository.allSongs.first()
            if (initialSongs.isNotEmpty()) {
                val synced = audioEngine.awaitInitialSync(timeoutMs = 5_000L)
                if (!synced) {
                    Log.w("OniQueueRestore", "[B] scanAndLoad skipped default queue seeding because initial playback sync timed out")
                } else if (audioEngine.currentPlaylist.value.isEmpty() && audioEngine.currentSong.value == null) {
                    Log.d("OniQueueRestore", "[B] scanAndLoad seeding initial library queue (count=${initialSongs.size}) after empty restore completed")
                    _currentPlaylist.value = initialSongs

                    val lastPlayedSong = initialSongs.filter { it.lastPlayedTimestamp > 0 }
                        .maxByOrNull { it.lastPlayedTimestamp } ?: initialSongs.first()

                    audioEngine.setSongWithoutPlaying(lastPlayedSong)
                } else {
                    Log.d("OniQueueRestore", "[B] scanAndLoad preserved restored queue (count=${audioEngine.currentPlaylist.value.size}, currentId=${audioEngine.currentSong.value?.id})")
                }

                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        val uniqueArtists = initialSongs.map { it.displayArtist.ifBlank { "Unknown Artist" } }.distinct()
                        uniqueArtists.forEach { artistName ->
                            if (!_autoSearchArtistData.value) return@forEach
                            if (_autoSearchWifiOnly.value && !isWifiConnected()) return@forEach
                            if (artistName != "Unknown Artist" && artistName.isNotBlank()) {
                                val existing = repository.getArtistSummary(artistName)
                                if (existing == null) {
                                    kotlinx.coroutines.delay(1200)
                                    try {
                                        val summary = GeminiMusicService.fetchArtistSummaryFromAudioDB(artistName)
                                        var savedArtworkUri: String? = null
                                        val images = GeminiMusicService.fetchArtistImagesFromAudioDB(artistName)
                                        if (images.isNotEmpty()) {
                                            savedArtworkUri = images.firstOrNull { !it.isNullOrBlank() }
                                        }
                                        repository.saveArtistData(artistName, summary, savedArtworkUri)
                                    } catch (e: Exception) {
                                        Log.e("MusicPlayerViewModel", "Background artist fetch failed for $artistName: ${e.message}")
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        Log.e("MusicPlayerViewModel", "Error in background artist details scan", e)
                    }
                }
            }
        }
    }

    fun rescanLibrary() {
        scanAndLoad()
    }

    fun selectTab(tab: Int) {
        _currentTab.value = tab
    }

    fun goToLibraryDashboard() {
        _currentTab.value = 0
        _activeCategoryIndex.value = null
    }

    fun selectCategory(index: Int) {
        _activeCategoryIndex.value = index
    }

    fun openSearch(query: String = "", expandFilters: Boolean = false) {
        _pendingSearchLaunch.value = SearchLaunchRequest(query = query, expandFilters = expandFilters)
        _currentTab.value = 2
    }

    fun consumeSearchLaunch() {
        _pendingSearchLaunch.value = null
    }

    fun setTheme(theme: OniTheme) = appearancePrefs.setTheme(theme)
    fun updateThemeFromOption(option: String, isSystemDark: Boolean) = appearancePrefs.updateThemeFromOption(option, isSystemDark)
    fun setThemeOption(option: String, isSystemDark: Boolean) = appearancePrefs.setThemeOption(option, isSystemDark)
    fun setCustomAccentColor(hex: String) = appearancePrefs.setCustomAccentColor(hex)
    fun setMaterialYouEnabled(enabled: Boolean) = appearancePrefs.setMaterialYouEnabled(enabled)
    fun setUseArtworkAccent(enabled: Boolean) = appearancePrefs.setUseArtworkAccent(enabled)
    fun setUiFontScale(scale: Float) = appearancePrefs.setUiFontScale(scale)
    fun setGlassEffectEnabled(enabled: Boolean) = appearancePrefs.setGlassEffectEnabled(enabled)
    fun setBlurStrength(strength: Float) = appearancePrefs.setBlurStrength(strength)
    fun setCornerRadius(radius: Float) = appearancePrefs.setCornerRadius(radius)
    fun setBackgroundTransparency(transparency: Float) = appearancePrefs.setBackgroundTransparency(transparency)
    fun setPlayerSeekBarStyle(style: Int) = appearancePrefs.setPlayerSeekBarStyle(style)
    fun setPlayerLyricMode(mode: Int) = appearancePrefs.setPlayerLyricMode(mode)
    fun setPlayerLyricLines(lines: Int) = appearancePrefs.setPlayerLyricLines(lines)
    fun setPlayerAudioVisualizer(mode: Int) = appearancePrefs.setPlayerAudioVisualizer(mode)
    fun setPlayerBottomNav(enabled: Boolean) = appearancePrefs.setPlayerBottomNav(enabled)
    fun setPlayerLayoutStyle(style: Int) = appearancePrefs.setPlayerLayoutStyle(style)
    fun setNowPlayingEffect(effect: Int) = appearancePrefs.setNowPlayingEffect(effect)
    fun setReduceMotionEnabled(enabled: Boolean) = appearancePrefs.setReduceMotionEnabled(enabled)
    fun resetAppearancePreferences() = appearancePrefs.resetDefaults()
    suspend fun exportAppearanceJson(): org.json.JSONObject = appearancePrefs.exportJson()
    suspend fun importAppearanceJson(source: org.json.JSONObject) = appearancePrefs.importJson(source)

    suspend fun exportSongMetadataJson(): org.json.JSONArray = withContext(Dispatchers.IO) {
        val songs = database.songDao().getAllSongsSuspend()
        com.example.data.backup.SongMetadataBackupCodec.exportJson(songs)
    }

    suspend fun importSongMetadataJson(
        source: org.json.JSONArray?
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val entries = com.example.data.backup.SongMetadataBackupCodec.parseEntries(source)
        if (entries.isEmpty()) return@withContext 0 to 0
        val library = database.songDao().getAllSongsSuspend()
        val plan = com.example.data.backup.SongMetadataBackupCodec.planRestore(entries, library)
        if (plan.updates.isNotEmpty()) {
            database.songDao().insertSongs(plan.updates)
        }
        plan.updates.size to plan.unmatchedCount
    }

    suspend fun resetTransitionAndMetadataPreferences() {
        setNextSongDelaySeconds(0)
        setCrossfadeEnabled(false)
        setCrossfadeDurationSeconds(5)
        setAutoSearchArtistData(true)
        setAutoSearchWifiOnly(true)
        setAutoDownloadEnabled(true)
        setAutoDownloadWifiOnly(false)
    }

    fun playSong(song: SongEntity, playlist: List<SongEntity>) {
        cancelDelay()
        _currentTab.value = 1

        _playedCategoryIndex.value = _activeCategoryIndex.value
        _playedSelectedGroup.value = _selectedGroup.value
        _playedActivePlaylist.value = _activePlaylist.value
        _playedActiveSmartPlaylistType.value = _activeSmartPlaylistType.value

        viewModelScope.launch {
            val dbSong = database.songDao().getSongById(song.id) ?: song
            
            val updated = dbSong.copy(
                playCount = dbSong.playCount + 1,
                lastPlayedTimestamp = System.currentTimeMillis()
            )
            repository.updateSong(updated)
            
            if (audioEngine.currentSong.value?.id == updated.id) {
                audioEngine.resume()
            } else {
                val currentQueueIds = audioEngine.currentPlaylist.value.map { it.id }
                val isSamePlaylist = currentQueueIds == playlist.map { it.id }
                if (isSamePlaylist && currentQueueIds.contains(updated.id)) {
                    audioEngine.play(updated)
                } else {
                    val idx = playlist.indexOfFirst { it.id == updated.id }.coerceAtLeast(0)
                    audioEngine.setPlaylist(playlist, idx, true)
                }
            }

            ensureLyricsFor(updated)
        }
    }

    /**
     * Starts shuffled playback from a Library/Album/Artist/Playlist/Folder/Genre/Search context.
     *
     * Keeps [playlist] in its original unshuffled order in the engine so disabling Shuffle
     * restores the original order without restarting the current track, while atomically enabling
     * [PlaybackState.shuffleEnabled] so the Now Playing Shuffle control reflects it immediately.
     */
    fun playShuffled(
        playlist: List<SongEntity>,
        startSong: SongEntity? = null,
        shuffleType: ShuffleType = ShuffleType.SONGS
    ) {
        val deduped = playlist.distinctBy { it.id }
        if (deduped.isEmpty()) return

        val chosenSong = startSong?.takeIf { s -> deduped.any { it.id == s.id } } ?: deduped.random()
        val startIndex = deduped.indexOfFirst { it.id == chosenSong.id }.coerceAtLeast(0)

        cancelDelay()
        _currentTab.value = 1

        _playedCategoryIndex.value = _activeCategoryIndex.value
        _playedSelectedGroup.value = _selectedGroup.value
        _playedActivePlaylist.value = _activePlaylist.value
        _playedActiveSmartPlaylistType.value = _activeSmartPlaylistType.value

        viewModelScope.launch {
            val dbSong = database.songDao().getSongById(chosenSong.id) ?: chosenSong
            val updated = dbSong.copy(
                playCount = dbSong.playCount + 1,
                lastPlayedTimestamp = System.currentTimeMillis()
            )
            repository.updateSong(updated)

            audioEngine.setPlaylist(
                list = deduped,
                startIndex = startIndex,
                playImmediately = true,
                shuffleEnabled = true,
                shuffleType = shuffleType
            )

            ensureLyricsFor(updated)
        }
    }

    fun playSongAtPosition(song: SongEntity, playlist: List<SongEntity>, positionMs: Long) {
        playSong(song, playlist)
        if (positionMs > 0L) {
            viewModelScope.launch {
                kotlinx.coroutines.withTimeoutOrNull(2500L) {
                    audioEngine.currentSong.first { it?.id == song.id }
                }
                kotlinx.coroutines.delay(120L)
                audioEngine.seekTo(positionMs)
            }
        }
    }

    /**
     * Makes sure the given song has lyrics: DB copy -> sidecar .lrc -> online (when auto-download is
     * enabled and, if Wi-Fi only is on, the device is on Wi-Fi). Each song is attempted once per
     * session. While an online download runs, [isFetchingLyrics] is true so the player can animate
     * its lyrics indicator.
     */
    private fun ensureLyricsFor(song: SongEntity) {
        if (!lyricsAttemptedIds.add(song.id)) return
        viewModelScope.launch {
            try {
                val dbSong = database.songDao().getSongById(song.id) ?: song
                if (!dbSong.lyrics.isNullOrBlank()) {
                    if (song.lyrics.isNullOrBlank() && audioEngine.currentSong.value?.id == dbSong.id) {
                        audioEngine.updateCurrentSongMetadata(dbSong)
                    }
                    return@launch
                }

                val localLrc = withContext(Dispatchers.IO) {
                    com.example.ui.lyrics.LyricsHelper.findLocalLrcFile(dbSong.filePath)
                }
                if (localLrc != null) {
                    database.songDao().updateLyrics(dbSong.id, localLrc)
                    if (audioEngine.currentSong.value?.id == dbSong.id) {
                        audioEngine.updateCurrentSongMetadata(dbSong.copy(lyrics = localLrc))
                    }
                    return@launch
                }

                if (!_isAutoDownloadEnabled.value) {
                    // Allow a later attempt if the user turns auto-download on.
                    lyricsAttemptedIds.remove(song.id)
                    return@launch
                }
                if (_isAutoDownloadWifiOnly.value && !isWifiConnected()) {
                    Log.d(TAG, "Skipping lyrics auto-download for ${dbSong.id}: not on Wi-Fi")
                    lyricsAttemptedIds.remove(song.id)
                    return@launch
                }

                lyricsFetchesInFlight++
                _isFetchingLyrics.value = true
                try {
                    val fetched = repository.fetchAndCacheLyrics(
                        songId = dbSong.id,
                        title = dbSong.customTitle ?: dbSong.title,
                        artist = dbSong.customArtist ?: dbSong.artist
                    )
                    if (fetched != null && audioEngine.currentSong.value?.id == dbSong.id) {
                        val refreshed = database.songDao().getSongById(dbSong.id)
                        if (refreshed != null) {
                            audioEngine.updateCurrentSongMetadata(refreshed)
                        }
                    }
                } finally {
                    lyricsFetchesInFlight = (lyricsFetchesInFlight - 1).coerceAtLeast(0)
                    _isFetchingLyrics.value = lyricsFetchesInFlight > 0
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e(TAG, "Auto lyrics fetch failed: ${e.message}")
            }
        }
    }

    fun playSongById(songId: String) {
        viewModelScope.launch {
            val song = database.songDao().getSongById(songId)
            if (song != null) {
                val playlist = _currentPlaylist.value.ifEmpty {
                    database.songDao().getAllSongs().firstOrNull() ?: emptyList()
                }
                playSong(song, playlist)
            }
        }
    }

    fun playNext(song: SongEntity) {
        audioEngine.playNext(song)
    }

    fun removeFromQueue(song: SongEntity) {
        audioEngine.removeFromQueue(song)
    }
    fun moveInQueue(fromIndex: Int, toIndex: Int) {
        audioEngine.moveInQueue(fromIndex, toIndex)
    }

    fun addToQueue(song: SongEntity) {
        audioEngine.addToQueue(song)
    }

    fun togglePlayPause() {
        if (playbackDelayCountdown.value != null) {
            // First tap while pause-between-songs timer is active cancels the timer and stays paused.
            cancelDelay()
            audioEngine.pause()
            return
        }
        if (audioEngine.isPlaying.value) {
            audioEngine.pause()
        } else {
            if (audioEngine.currentSong.value == null && _currentPlaylist.value.isNotEmpty()) {
                val firstRaw = _currentPlaylist.value.first()
                viewModelScope.launch {
                    val dbSong = database.songDao().getSongById(firstRaw.id) ?: firstRaw
                    audioEngine.play(dbSong)
                }
            } else {
                audioEngine.resume()
            }
        }
    }

    fun pickShuffleStartSong(playlist: List<SongEntity>): SongEntity? {
        if (playlist.isEmpty()) return null
        val index = pickShuffleIndex(playlist, excludeIndex = -1)
        return playlist.getOrNull(index)
    }

    private fun pickShuffleIndex(playlist: List<SongEntity>, excludeIndex: Int): Int {
        if (playlist.size <= 1) return 0

        val weights: List<Double> = when (_shuffleMode.value) {
            ShuffleMode.DISCOVER -> playlist.map { 1.0 / (1.0 + it.playCount) }
            ShuffleMode.FAVORITES_BOOST -> playlist.map { if (it.isFavorite) 4.0 else 1.0 }
            ShuffleMode.RANDOM -> return playlist.indices.filter { it != excludeIndex }.random()
        }

        val total = weights.withIndex().filter { it.index != excludeIndex }.sumOf { it.value }
        if (total <= 0.0) return playlist.indices.filter { it != excludeIndex }.random()

        var roll = Math.random() * total
        for ((index, weight) in weights.withIndex()) {
            if (index == excludeIndex) continue
            if (roll < weight) return index
            roll -= weight
        }
        return playlist.indices.filter { it != excludeIndex }.last()
    }

    /**
     * Manual next. The playback service owns the (shuffled) play order, so it decides what comes
     * next; like Poweramp, a manual skip always advances even in "Repeat song" mode.
     */
    fun skipNext() {
        cancelDelay()
        audioEngine.skipNext()
    }

    /** Manual previous (restart-if-past-threshold behaviour lives in the service). */
    fun skipPrevious() {
        cancelDelay()
        audioEngine.skipPrevious()
    }

    /** Poweramp tap cycle: Off -> Songs -> Albums -> Songs & albums -> All songs -> Off. */
    fun toggleShuffle() {
        audioEngine.toggleShuffle()
    }

    /** Picks a shuffle scope directly (long-press menu). `null` turns shuffle off. */
    fun setShuffleType(type: ShuffleType?) {
        audioEngine.setShuffleType(type)
    }

    fun setShuffleMode(mode: ShuffleMode) {
        audioEngine.setShuffleMode(mode)
    }

    /** Poweramp tap cycle: Off -> Repeat list -> Repeat song -> Play single song -> Off. */
    fun toggleRepeat() {
        audioEngine.toggleRepeat()
    }

    fun setRepeatMode(mode: RepeatMode) {
        audioEngine.setRepeatMode(mode)
    }

    fun toggleFavorite(songId: String) {
        viewModelScope.launch {
            repository.toggleFavorite(songId)
        }
    }

    fun setAutoDownloadEnabled(enabled: Boolean) {
        _isAutoDownloadEnabled.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            try {
                getApplication<Application>().dataStore.edit { preferences ->
                    preferences[AUTO_DOWNLOAD_LYRICS_KEY] = enabled
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error saving auto download lyrics preference: ${e.message}")
            }
        }
        if (enabled) {
            audioEngine.currentSong.value?.let { ensureLyricsFor(it) }
        }
    }

    fun setAutoDownloadWifiOnly(enabled: Boolean) {
        _isAutoDownloadWifiOnly.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            try {
                getApplication<Application>().dataStore.edit { preferences ->
                    preferences[AUTO_DOWNLOAD_LYRICS_WIFI_ONLY_KEY] = enabled
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error saving auto download lyrics wifi only preference: ${e.message}")
            }
        }
    }

    fun setFloatingLyricsEnabled(enabled: Boolean) {
        _floatingLyricsEnabled.value = enabled
    }

    fun updateLyrics(songId: String, text: String?) {
        viewModelScope.launch {
            database.songDao().updateLyrics(songId, text)
            val current = audioEngine.currentSong.value
            if (current != null && current.id == songId) {
                val updated = database.songDao().getSongById(songId)
                if (updated != null) {
                    audioEngine.updateCurrentSongMetadata(updated)
                }
            }
        }
    }

    fun searchLyricsManual(songId: String, title: String, artist: String) {
        viewModelScope.launch {
            _isFetchingLyrics.value = true
            val fetched = repository.fetchAndCacheLyrics(
                songId = songId,
                title = title,
                artist = artist
            )
            if (fetched != null) {
                val updatedSong = database.songDao().getSongById(songId)
                if (updatedSong != null) {
                    val current = audioEngine.currentSong.value
                    if (current != null && current.id == songId) {
                        audioEngine.updateCurrentSongMetadata(updatedSong)
                    }
                }
            }
            _isFetchingLyrics.value = lyricsFetchesInFlight > 0
        }
    }

    fun searchLyricsOnline() {
        val current = audioEngine.currentSong.value ?: return
        viewModelScope.launch {
            _isFetchingLyrics.value = true
            val fetched = repository.fetchAndCacheLyrics(
                songId = current.id,
                title = current.customTitle ?: current.title,
                artist = current.customArtist ?: current.artist
            )
            if (fetched != null) {
                val updatedSong = database.songDao().getSongById(current.id)
                if (updatedSong != null) {
                    audioEngine.updateCurrentSongMetadata(updatedSong)
                }
            }
            _isFetchingLyrics.value = lyricsFetchesInFlight > 0
        }
    }

    /**
     * Translates or romanizes lyrics for a song using Gemini.
     * Caches in memory for instant switching.
     */
    fun translateSongLyrics(
        songId: String,
        lyricsText: String,
        targetLanguage: String,
        onResult: (Result<String>) -> Unit
    ) {
        val cacheKey = "${songId}_$targetLanguage"
        val cached = lyricsTranslationCache[cacheKey]
        if (cached != null) {
            onResult(Result.success(cached))
            return
        }

        viewModelScope.launch {
            val result = repository.translateLyrics(lyricsText, targetLanguage)
            result.onSuccess { translated ->
                lyricsTranslationCache[cacheKey] = translated
            }
            onResult(result)
        }
    }

    /**
     * Shifts the timestamps of an LRC string by offsetMs and saves to the database.
     */
    fun shiftSongLyricsTiming(songId: String, currentLyrics: String, offsetMs: Long) {
        val shifted = com.example.ui.lyrics.LyricsHelper.shiftLrcTimestamps(currentLyrics, offsetMs)
        updateLyrics(songId, shifted)
    }

    fun optimizeMetadataWithGemini(song: SongEntity, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            _isOptimizingTags.value = true
            val optimized = repository.optimizeAndEditTagsOnline(
                songId = song.id,
                currentFileName = File(song.filePath).name,
                currentTitle = song.title,
                currentArtist = song.artist,
                currentAlbum = song.album
            )
            _isOptimizingTags.value = false
            onComplete(optimized != null)
        }
    }

    fun updateTagsManual(songId: String, title: String, artist: String, album: String, genre: String) {
        viewModelScope.launch {
            repository.updateSongTagsManual(songId, title, artist, album, genre)
        }
    }

    fun deleteSong(songId: String) {
        viewModelScope.launch {
            repository.deleteSong(songId)
            if (audioEngine.currentSong.value?.id == songId) {
                skipNext()
                if (audioEngine.currentSong.value?.id == songId) {
                    audioEngine.stop()
                }
            }
        }
    }

    @Volatile
    private var pendingDeleteSongId: String? = null
    @Volatile
    private var pendingRenameAction: (() -> Unit)? = null

    fun deleteSongPhysically(songId: String) {
        viewModelScope.launch {
            val song = withContext(Dispatchers.IO) {
                database.songDao().getSongById(songId)
            } ?: return@launch

            val result = withContext(Dispatchers.IO) {
                com.example.data.storage.MediaStoreStorageHelper.deleteAudio(
                    context = getApplication(),
                    songId = song.id,
                    filePath = song.filePath
                )
            }

            when (result) {
                is com.example.data.storage.StorageDeleteResult.Deleted,
                is com.example.data.storage.StorageDeleteResult.NotFound -> {
                    pendingDeleteSongId = null
                    deleteSong(songId)
                }
                is com.example.data.storage.StorageDeleteResult.NeedsConsent -> {
                    pendingDeleteSongId = songId
                    pendingRenameAction = null
                    _pendingDeleteRequest.tryEmit(result.intentSender)
                }
                is com.example.data.storage.StorageDeleteResult.Failed -> {
                    Log.w("MusicPlayerViewModel", "Delete failed for $songId: ${result.reason}")
                }
            }
        }
    }

    fun updateBand(bandIndex: Int, gainDb: Float) = playlistAndEq.updateBand(bandIndex, gainDb)
    fun updateBassBoost(boost: Float) = playlistAndEq.updateBassBoost(boost)
    fun updateVirtualizer(virt: Float) = playlistAndEq.updateVirtualizer(virt)
    fun toggleVocalReduction() = playlistAndEq.toggleVocalReduction()
    fun setVocalReduction(enabled: Boolean) = playlistAndEq.setVocalReduction(enabled)
    fun selectPreset(preset: EqualizerPresetEntity) = playlistAndEq.selectPreset(preset)
    fun saveCustomPreset(name: String) = playlistAndEq.saveCustomPreset(name)
    fun deletePreset(preset: EqualizerPresetEntity) = playlistAndEq.deletePreset(preset)
    fun createPlaylist(name: String, initialSongIds: List<String> = emptyList()) = playlistAndEq.createPlaylist(name, initialSongIds)
    fun deletePlaylist(playlistId: String) = playlistAndEq.deletePlaylist(playlistId)
    fun renamePlaylist(playlistId: String, newName: String) = playlistAndEq.renamePlaylist(playlistId, newName)
    fun importCustomPreset(
        name: String,
        b60: Float,
        b230: Float,
        b910: Float,
        b4k: Float,
        b14k: Float,
        bass: Float,
        virt: Float
    ) = playlistAndEq.importCustomPreset(name, b60, b230, b910, b4k, b14k, bass, virt)
    fun addSongToPlaylist(songId: String, playlistId: String) = playlistAndEq.addSongToPlaylist(songId, playlistId)
    fun removeSongFromPlaylist(songId: String, playlistId: String) = playlistAndEq.removeSongFromPlaylist(songId, playlistId)

    fun updateSongRating(songId: String, rating: Int) {
        viewModelScope.launch {
            val song = database.songDao().getSongById(songId) ?: return@launch
            val updated = song.copy(rating = rating)
            repository.updateSong(updated)
            val current = audioEngine.currentSong.value
            if (current != null && current.id == songId) {
                audioEngine.updateCurrentSongMetadata(updated)
            }
        }
    }

    fun updateSongFullTags(
        songId: String,
        title: String,
        artist: String,
        album: String,
        albumArtist: String,
        genre: String,
        composer: String,
        disc: String,
        track: String,
        year: String,
        comment: String,
        bpm: String,
        albumArtUri: String?
    ) {
        viewModelScope.launch {
            val song = database.songDao().getSongById(songId) ?: return@launch
            val updated = song.copy(
                customTitle = title,
                customArtist = artist,
                customAlbum = album,
                customGenre = genre,
                customAlbumArtist = albumArtist,
                customComposer = composer,
                customDisc = disc,
                customTrack = track,
                customYear = year,
                customComment = comment,
                customBpm = bpm,
                albumArtUri = albumArtUri
            )
            repository.updateSong(updated)
            
            val current = audioEngine.currentSong.value
            if (current != null && current.id == songId) {
                audioEngine.updateCurrentSongMetadata(updated)
            }
        }
    }

    fun renameSongFile(
        songId: String,
        newFileName: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            var wasPlaying = false
            var currentPosition = 0L
            var isCurrent = false
            var activeSong: SongEntity? = null

            try {
                val song = database.songDao().getSongById(songId) ?: throw Exception("Song not found")
                val oldFile = File(song.filePath)
                val extension = oldFile.extension
                val sanitizedName = com.example.data.storage.MediaStoreStorageHelper.sanitizeFileName(newFileName, extension)
                if (sanitizedName.isEmpty()) {
                    throw Exception("Filename cannot be empty")
                }

                activeSong = audioEngine.currentSong.value
                isCurrent = activeSong != null && activeSong.id == songId
                if (isCurrent) {
                    wasPlaying = audioEngine.isPlaying.value
                    currentPosition = audioEngine.position.value
                }

                // Release active player handle only for the song being renamed.
                if (isCurrent) {
                    audioEngine.stop()
                    audioEngine.clearCurrentSource()
                }

                val renameResult = com.example.data.storage.MediaStoreStorageHelper.renameAudio(
                    context = getApplication(),
                    songId = song.id,
                    oldPath = song.filePath,
                    sanitizedName = sanitizedName
                )

                when (renameResult) {
                    is com.example.data.storage.StorageRenameResult.Renamed -> {
                        val updatedSong = song.copy(filePath = renameResult.newPath)
                        database.songDao().updateSong(updatedSong)

                        runCatching {
                            android.media.MediaScannerConnection.scanFile(
                                getApplication(),
                                arrayOf(song.filePath, renameResult.newPath),
                                null
                            ) { _, _ ->
                                viewModelScope.launch { repository.scanAndSyncMusic() }
                            }
                        }

                        if (isCurrent) {
                            audioEngine.updateCurrentSongMetadata(updatedSong)
                            if (wasPlaying) {
                                audioEngine.play(updatedSong)
                                if (currentPosition > 0) {
                                    kotlinx.coroutines.delay(250)
                                    audioEngine.seekTo(currentPosition)
                                }
                            } else {
                                audioEngine.setSongWithoutPlaying(updatedSong)
                            }
                        }

                        withContext(Dispatchers.Main) {
                            onSuccess(renameResult.newDisplayName)
                        }
                    }

                    is com.example.data.storage.StorageRenameResult.NeedsConsent -> {
                        pendingDeleteSongId = null
                        pendingRenameAction = {
                            renameSongFile(songId, sanitizedName, onSuccess, onError)
                        }
                        _pendingDeleteRequest.tryEmit(renameResult.intentSender)
                        if (isCurrent) {
                            if (wasPlaying) {
                                audioEngine.play(song)
                                if (currentPosition > 0) audioEngine.seekTo(currentPosition)
                            } else {
                                audioEngine.setSongWithoutPlaying(song)
                            }
                        }
                    }

                    is com.example.data.storage.StorageRenameResult.Failed -> {
                        throw Exception(renameResult.reason)
                    }
                }
            } catch (e: java.lang.Exception) {
                try {
                    if (isCurrent) {
                        val fallbackSong = database.songDao().getSongById(songId)
                        if (fallbackSong != null) {
                            if (wasPlaying) {
                                audioEngine.play(fallbackSong)
                                if (currentPosition > 0) {
                                    kotlinx.coroutines.delay(250)
                                    audioEngine.seekTo(currentPosition)
                                }
                            } else {
                                audioEngine.setSongWithoutPlaying(fallbackSong)
                            }
                        }
                    }
                } catch (_: Exception) {}

                withContext(Dispatchers.Main) {
                    onError(e.message ?: "Unknown error")
                }
            }
        }
    }

    fun onDeleteConsentResult(granted: Boolean = false) {
        val deleteId = pendingDeleteSongId
        val retryRename = pendingRenameAction
        pendingDeleteSongId = null
        pendingRenameAction = null

        viewModelScope.launch(Dispatchers.IO) {
            if (granted && deleteId != null) {
                deleteSong(deleteId)
            } else if (granted && retryRename != null) {
                retryRename()
            }
            repository.scanAndSyncMusic()
        }
    }

    fun batchUpdateTags(
        songIds: List<String>,
        artist: String?,
        album: String?,
        albumArtist: String?,
        genre: String?,
        composer: String?,
        disc: String?,
        track: String?,
        year: String?,
        comment: String?,
        bpm: String?,
        rating: Int?,
        albumArtUri: String?,
        removeArt: Boolean
    ) {
        viewModelScope.launch {
            for (id in songIds) {
                val song = database.songDao().getSongById(id) ?: continue
                val updated = song.copy(
                    customArtist = artist?.ifEmpty { null } ?: song.customArtist,
                    customAlbum = album?.ifEmpty { null } ?: song.customAlbum,
                    customAlbumArtist = albumArtist?.ifEmpty { null } ?: song.customAlbumArtist,
                    customGenre = genre?.ifEmpty { null } ?: song.customGenre,
                    customComposer = composer?.ifEmpty { null } ?: song.customComposer,
                    customDisc = disc?.ifEmpty { null } ?: song.customDisc,
                    customTrack = track?.ifEmpty { null } ?: song.customTrack,
                    customYear = year?.ifEmpty { null } ?: song.customYear,
                    customComment = comment?.ifEmpty { null } ?: song.customComment,
                    customBpm = bpm?.ifEmpty { null } ?: song.customBpm,
                    rating = rating ?: song.rating,
                    albumArtUri = if (removeArt) null else (albumArtUri ?: song.albumArtUri)
                )
                repository.updateSong(updated)
                
                val current = audioEngine.currentSong.value
                if (current != null && current.id == id) {
                    audioEngine.updateCurrentSongMetadata(updated)
                }
            }
        }
    }

    private val _autoSearchArtistData = MutableStateFlow(true)
    val autoSearchArtistData: StateFlow<Boolean> = _autoSearchArtistData.asStateFlow()

    private val _autoSearchWifiOnly = MutableStateFlow(true)
    val autoSearchWifiOnly: StateFlow<Boolean> = _autoSearchWifiOnly.asStateFlow()

    private val _artistSummary = MutableStateFlow<String?>(null)
    val artistSummary: StateFlow<String?> = _artistSummary.asStateFlow()

    private val _artistArtworkUri = MutableStateFlow<String?>(null)
    val artistArtworkUri: StateFlow<String?> = _artistArtworkUri.asStateFlow()

    private val _onlineArtistImages = MutableStateFlow<List<String>>(emptyList())
    val onlineArtistImages: StateFlow<List<String>> = _onlineArtistImages.asStateFlow()

    private val _isFetchingArtistImages = MutableStateFlow(false)
    val isFetchingArtistImages: StateFlow<Boolean> = _isFetchingArtistImages.asStateFlow()

    private val _isSearchingArtistSummary = MutableStateFlow(false)
    val isSearchingArtistSummary: StateFlow<Boolean> = _isSearchingArtistSummary.asStateFlow()

    fun setAutoSearchArtistData(enabled: Boolean) {
        _autoSearchArtistData.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            try {
                getApplication<Application>().dataStore.edit { preferences ->
                    preferences[AUTO_SEARCH_ARTIST_DATA_KEY] = enabled
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error saving auto search artist data preference: ${e.message}")
            }
        }
    }

    fun setAutoSearchWifiOnly(enabled: Boolean) {
        _autoSearchWifiOnly.value = enabled
        viewModelScope.launch(Dispatchers.IO) {
            try {
                getApplication<Application>().dataStore.edit { preferences ->
                    preferences[AUTO_SEARCH_WIFI_ONLY_KEY] = enabled
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error saving auto search wifi only preference: ${e.message}")
            }
        }
    }

    fun setNextSongDelaySeconds(seconds: Int) {
        val value = seconds.coerceAtLeast(0)
        _nextSongDelaySeconds.value = value
        audioEngine.setAutoNextDelay(value)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                getApplication<Application>().dataStore.edit { preferences ->
                    preferences[PLAYBACK_DELAY_KEY] = value
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error saving next song delay preference: ${e.message}")
            }
        }
    }

    fun setCrossfadeEnabled(enabled: Boolean) {
        _crossfadeEnabled.value = enabled
        audioEngine.setCrossfadeEnabled(enabled)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                getApplication<Application>().dataStore.edit { preferences ->
                    preferences[CROSSFADE_ENABLED_KEY] = enabled
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error saving crossfade enabled preference: ${e.message}")
            }
        }
    }

    fun setCrossfadeDurationSeconds(seconds: Int) {
        val value = seconds.coerceIn(0, 30)
        _crossfadeDurationSeconds.value = value
        audioEngine.setCrossfadeDuration(value)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                getApplication<Application>().dataStore.edit { preferences ->
                    preferences[CROSSFADE_DURATION_KEY] = value
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error saving crossfade duration preference: ${e.message}")
            }
        }
    }

    fun cancelDelay() {
        audioEngine.cancelPendingNext()
    }

    fun triggerAutoNextWithDelay() {
        audioEngine.triggerAutoNextWithDelay()
    }

    fun isWifiConnected(): Boolean {
        return try {
            val connectivityManager = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (connectivityManager != null) {
                val activeNetwork = connectivityManager.activeNetwork
                if (activeNetwork != null) {
                    val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
                    capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                } else false
            } else false
        } catch (e: Exception) {
            false
        }
    }

    fun loadArtistSummary(artistName: String) {
        viewModelScope.launch {
            val saved = repository.getArtistSummary(artistName)
            if (saved != null) {
                _artistSummary.value = saved.summary
                _artistArtworkUri.value = saved.artworkUri
            } else {
                _artistSummary.value = null
                _artistArtworkUri.value = null
                searchArtistSummaryOnline(artistName)
            }
        }
    }

    fun searchArtistSummaryOnline(artistName: String) {
        viewModelScope.launch {
            if (!_autoSearchArtistData.value) {
                _artistSummary.value = "Automatic search is disabled. Enable in Settings to fetch biography and images."
                return@launch
            }

            if (_autoSearchWifiOnly.value && !isWifiConnected()) {
                _artistSummary.value = "Automatic search is paused on mobile networks. Connect to Wi-Fi to fetch biography and images."
                return@launch
            }

            _isSearchingArtistSummary.value = true
            try {
                val summary = GeminiMusicService.fetchArtistSummaryFromAudioDB(artistName)
                
                var savedArtworkUri: String? = null
                try {
                    val images = GeminiMusicService.fetchArtistImagesFromAudioDB(artistName)
                    if (images.isNotEmpty()) {
                        savedArtworkUri = images.firstOrNull { !it.isNullOrBlank() }
                    }
                } catch (imgEx: Exception) {
                    Log.e("MusicPlayerViewModel", "Error fetching artist images automatically: ${imgEx.message}")
                }

                repository.saveArtistData(artistName, summary, savedArtworkUri)
                _artistSummary.value = summary
                _artistArtworkUri.value = savedArtworkUri
            } catch (e: Exception) {
                Log.e("MusicPlayerViewModel", "Error searching artist summary", e)
                _artistSummary.value = "Error: Failed to fetch biography from TheAudioDB. Please check your network connection."
            } finally {
                _isSearchingArtistSummary.value = false
            }
        }
    }

    fun fetchOnlineArtistImages(artistName: String) {
        viewModelScope.launch {
            _isFetchingArtistImages.value = true
            try {
                val images = GeminiMusicService.fetchArtistImagesFromAudioDB(artistName)
                _onlineArtistImages.value = images
            } catch (e: Exception) {
                Log.e("MusicPlayerViewModel", "Error fetching online artist images", e)
                _onlineArtistImages.value = emptyList()
            } finally {
                _isFetchingArtistImages.value = false
            }
        }
    }

    fun saveArtistArtworkUri(artistName: String, artworkUri: String?) {
        viewModelScope.launch {
            repository.saveArtistArtworkUri(artistName, artworkUri)
            _artistArtworkUri.value = artworkUri
        }
    }

    fun saveManualArtistSummary(artistName: String, summary: String) {
        viewModelScope.launch {
            repository.saveArtistSummary(artistName, summary)
            _artistSummary.value = summary
        }
    }

    private val extrasStore = com.example.data.preferences.PlaybackLibraryExtrasStore(application)
    private val _bookmarks = MutableStateFlow(extrasStore.getBookmarks())
    val bookmarks: StateFlow<List<com.example.data.preferences.PlaybackBookmark>> = _bookmarks.asStateFlow()

    private val _savedQueues = MutableStateFlow(extrasStore.getSavedQueues())
    val savedQueues: StateFlow<List<com.example.data.preferences.SavedQueueSnapshot>> = _savedQueues.asStateFlow()

    fun addBookmarkAtCurrentPosition(note: String = "") {
        val song = audioEngine.currentSong.value ?: return
        val pos = audioEngine.position.value.coerceAtLeast(0L)
        val bookmark = com.example.data.preferences.PlaybackBookmark(
            id = "bm_${System.currentTimeMillis()}",
            songId = song.id,
            songTitle = song.displayTitle,
            positionMs = pos,
            note = note.trim()
        )
        extrasStore.addBookmark(bookmark)
        _bookmarks.value = extrasStore.getBookmarks()
    }

    fun deleteBookmark(id: String) {
        extrasStore.removeBookmark(id)
        _bookmarks.value = extrasStore.getBookmarks()
    }

    fun jumpToBookmark(bookmark: com.example.data.preferences.PlaybackBookmark) {
        if (audioEngine.currentSong.value?.id == bookmark.songId) {
            seekTo(bookmark.positionMs)
        } else {
            viewModelScope.launch {
                val song = withContext(Dispatchers.IO) { database.songDao().getSongById(bookmark.songId) }
                    ?: return@launch
                val queue = audioEngine.currentPlaylist.value.ifEmpty { allSongs.value }
                val targetList = if (queue.any { it.id == song.id }) queue else listOf(song)
                playSongAtPosition(song, targetList, bookmark.positionMs)
            }
        }
    }

    fun saveCurrentQueue(name: String) {
        val cleanName = name.trim()
        val currentQueue = audioEngine.currentPlaylist.value
        if (cleanName.isEmpty() || currentQueue.isEmpty()) return
        val snapshot = com.example.data.preferences.SavedQueueSnapshot(
            id = "q_${System.currentTimeMillis()}",
            name = cleanName,
            songIds = currentQueue.map { it.id },
            currentSongId = audioEngine.currentSong.value?.id,
            positionMs = audioEngine.position.value.coerceAtLeast(0L)
        )
        extrasStore.saveQueue(snapshot)
        _savedQueues.value = extrasStore.getSavedQueues()
    }

    fun restoreSavedQueue(snapshot: com.example.data.preferences.SavedQueueSnapshot) {
        if (snapshot.songIds.isEmpty()) return
        viewModelScope.launch {
            val songs = withContext(Dispatchers.IO) {
                val byId = database.songDao().getSongsByIds(snapshot.songIds).associateBy { it.id }
                snapshot.songIds.mapNotNull { byId[it] }
            }
            if (songs.isEmpty()) return@launch
            val startSong = songs.firstOrNull { it.id == snapshot.currentSongId } ?: songs.first()
            playSongAtPosition(startSong, songs, snapshot.positionMs)
        }
    }

    fun deleteSavedQueue(id: String) {
        extrasStore.deleteQueue(id)
        _savedQueues.value = extrasStore.getSavedQueues()
    }

    override fun onCleared() {
        super.onCleared()
        karaokeMicEngine.stopMic()
    }
}
