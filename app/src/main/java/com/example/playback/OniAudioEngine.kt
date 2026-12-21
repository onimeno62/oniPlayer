package com.example.playback

import android.content.Context
import com.example.data.entity.SongEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * UI-process playback facade.
 *
 * PlaybackController owns ExoPlayer and MediaSession in the playback service.
 * This class deliberately does not maintain a second playback state. All
 * observable playback state is derived from PlaybackControllerClient.state.
 */
class OniAudioEngine private constructor(context: Context) {
    companion object {
        @Volatile
        private var instance: OniAudioEngine? = null

        fun getInstance(context: Context): OniAudioEngine {
            return instance ?: synchronized(this) {
                instance ?: OniAudioEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val client = PlaybackControllerClient(context)

    /** Single playback state exposed to the UI process. */
    val state: StateFlow<PlaybackState> = client.state

    /** True once the service has finished startup queue restoration and pushed its initial snapshot. */
    val initialSyncCompleted: StateFlow<Boolean> = client.initialSyncCompleted

    suspend fun awaitInitialSync(timeoutMs: Long = 5_000L): Boolean = client.awaitInitialSync(timeoutMs)

    val isPlaying: StateFlow<Boolean> = state
        .map { it.isPlaying }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val beatEnergy: StateFlow<Float> = state
        .map { it.beatEnergy }
        .stateIn(scope, SharingStarted.Eagerly, 0f)

    val isPreparing: StateFlow<Boolean> = state
        .map { it.isPreparing }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val currentSong: StateFlow<SongEntity?> = state
        .map { it.currentSong }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val position: StateFlow<Long> = state
        .map { it.positionMs }
        .stateIn(scope, SharingStarted.Eagerly, 0L)

    val duration: StateFlow<Long> = state
        .map { it.durationMs }
        .stateIn(scope, SharingStarted.Eagerly, 0L)

    val currentPlaylist: StateFlow<List<SongEntity>> = state
        .map { it.queue }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val isShuffle: StateFlow<Boolean> = state
        .map { it.shuffleEnabled }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val shuffleMode: StateFlow<ShuffleMode> = state
        .map { it.shuffleMode }
        .stateIn(scope, SharingStarted.Eagerly, ShuffleMode.RANDOM)

    val shuffleType: StateFlow<ShuffleType> = state
        .map { it.shuffleType }
        .stateIn(scope, SharingStarted.Eagerly, ShuffleType.SONGS)

    val repeatMode: StateFlow<RepeatMode> = state
        .map { it.repeatMode }
        .stateIn(scope, SharingStarted.Eagerly, RepeatMode.ALL)

    val isRepeat: StateFlow<Boolean> = state
        .map { it.repeatMode == RepeatMode.ONE }
        .stateIn(scope, SharingStarted.Eagerly, false)

    private val _floatingLyricsEnabled = kotlinx.coroutines.flow.MutableStateFlow(false)
    val floatingLyricsEnabled: StateFlow<Boolean> = _floatingLyricsEnabled.asStateFlow()

    // Local UI-process cache for the currently selected audio-effect values.
    private val currentBandGains = FloatArray(5)
    private var currentBassBoostLevel = 0f
    private var currentVirtualizerLevel = 0f

    init {
        scope.launch {
            state.collect { playbackState ->
                com.example.ui.widgets.updater.WidgetUpdateManager.onPlaybackStateChanged(context, playbackState)
            }
        }
    }

    fun setSongWithoutPlaying(song: SongEntity) {
        client.setSongWithoutPlaying(song)
    }

    fun play(song: SongEntity) {
        client.play(song)
    }

    fun updateCurrentSongMetadata(song: SongEntity) {
        client.updateCurrentSongMetadata(song)
    }

    fun pause() {
        client.pause()
    }

    fun resume() {
        client.resume()
    }

    fun togglePlayPause() {
        client.togglePlayPause()
    }

    fun stop() {
        client.stop()
    }

    fun clearCurrentSource() {
        client.clearCurrentSource()
    }

    fun seekTo(posMs: Long) {
        client.seekTo(posMs)
    }

    fun setCrossfadeEnabled(enabled: Boolean) {
        client.setCrossfadeEnabled(enabled)
    }

    fun setCrossfadeDuration(seconds: Int) {
        client.setCrossfadeDuration(seconds)
    }

    fun setAbLoop(startMs: Long?, endMs: Long?, enabled: Boolean) {
        client.setAbLoop(startMs, endMs, enabled)
    }

    fun clearAbLoop() {
        client.clearAbLoop()
    }

    fun setSleepFadeVolume(multiplier: Float) {
        client.setSleepFadeVolume(multiplier)
    }

    fun release() {
        client.release()
        scope.cancel()
    }

    // --- Equalizer & FX API ---
    fun setBandGain(bandIndex: Int, gainDb: Float) {
        if (bandIndex in currentBandGains.indices) {
            currentBandGains[bandIndex] = gainDb
            client.setBandGain(bandIndex, gainDb)
        }
    }

    fun getBandGains(): FloatArray = currentBandGains.copyOf()

    fun setBassBoost(levelPercent: Float) {
        currentBassBoostLevel = levelPercent.coerceIn(0f, 100f)
        client.setBassBoost(currentBassBoostLevel)
    }

    fun getBassBoost(): Float = currentBassBoostLevel

    fun setVirtualizer(levelPercent: Float) {
        currentVirtualizerLevel = levelPercent.coerceIn(0f, 100f)
        client.setVirtualizer(currentVirtualizerLevel)
    }

    fun getVirtualizer(): Float = currentVirtualizerLevel

    fun applyPreset(preset: com.example.data.entity.EqualizerPresetEntity) {
        currentBandGains[0] = preset.band60Hz
        currentBandGains[1] = preset.band230Hz
        currentBandGains[2] = preset.band910Hz
        currentBandGains[3] = preset.band4kHz
        currentBandGains[4] = preset.band14kHz
        currentBassBoostLevel = preset.bassBoost
        currentVirtualizerLevel = preset.virtualizer

        client.applyPreset(preset)
    }

    fun setPlaylist(list: List<SongEntity>) {
        val current = state.value.currentSong
        val idx = list.indexOfFirst { it.id == current?.id }.coerceAtLeast(0)
        client.setQueue(list, idx, state.value.isPlaying)
    }

    fun setPlaylist(
        list: List<SongEntity>,
        startIndex: Int,
        playImmediately: Boolean,
        shuffleEnabled: Boolean? = null,
        shuffleType: ShuffleType? = null
    ) {
        client.setQueue(list, startIndex, playImmediately, shuffleEnabled, shuffleType)
    }

    fun addToQueue(song: SongEntity) {
        client.addToQueue(song)
    }

    fun playNext(song: SongEntity) {
        client.playNext(song)
    }

    fun removeFromQueue(song: SongEntity) {
        client.removeFromQueue(song)
    }
    fun moveInQueue(fromIndex: Int, toIndex: Int) {
        client.moveInQueue(fromIndex, toIndex)
    }

    /** Poweramp-style tap cycle: Off -> Songs -> Albums -> Songs & albums -> All songs -> Off. */
    fun toggleShuffle() {
        val s = state.value
        val next = ShuffleType.nextAfter(s.shuffleEnabled, s.shuffleType)
        if (next == null) {
            client.setShuffle(false, s.shuffleMode, s.shuffleType)
        } else {
            client.setShuffle(true, s.shuffleMode, next)
        }
    }

    fun setShuffle(value: Boolean) {
        client.setShuffle(value, state.value.shuffleMode, state.value.shuffleType)
    }

    /** Selects a shuffle scope directly (long-press menu). `null` turns shuffle off. */
    fun setShuffleType(type: ShuffleType?) {
        val s = state.value
        if (type == null) {
            client.setShuffle(false, s.shuffleMode, s.shuffleType)
        } else {
            client.setShuffle(true, s.shuffleMode, type)
        }
    }

    /** Poweramp-style tap cycle: Off -> List -> Song -> Single song -> Off. */
    fun toggleRepeat() {
        client.setRepeatMode(state.value.repeatMode.next())
    }

    fun setRepeat(value: Boolean) {
        client.setRepeat(value)
    }

    fun setRepeatMode(mode: RepeatMode) {
        client.setRepeatMode(mode)
    }

    fun setShuffleMode(mode: ShuffleMode) {
        client.setShuffle(true, mode, state.value.shuffleType)
    }

    fun setFloatingLyricsEnabled(enabled: Boolean) {
        _floatingLyricsEnabled.value = enabled
    }

    fun skipNext() {
        client.next()
    }

    fun skipPrevious() {
        client.previous()
    }

    fun setAutoNextDelay(seconds: Int) {
        client.setAutoNextDelay(seconds)
    }

    fun cancelPendingNext() {
        client.cancelPendingNext()
    }

    fun triggerAutoNextWithDelay() {
        client.triggerAutoNextWithDelay()
    }
}
