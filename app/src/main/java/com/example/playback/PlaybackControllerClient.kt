package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.data.database.OniDatabase
import com.example.data.entity.EqualizerPresetEntity
import com.example.data.entity.SongEntity
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * UI-process facade. It connects to MediaSession but never owns an audio player.
 *
 * PlaybackState is the only observable playback state owned by this client. All
 * derived playback values are read from that state by the higher UI layer.
 */
class PlaybackControllerClient(context: Context) {
    private val appContext = context.applicationContext
    private val database = OniDatabase.getDatabase(appContext)
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val ready = CompletableDeferred<MediaController>()
    private var controller: MediaController? = null
    private var future: ListenableFuture<MediaController>? = null
    private val stateMutex = Mutex()
    private val commandMutex = Mutex()
    private var lastAppliedRevision = 0L
    private val initialSyncDeferred = CompletableDeferred<Unit>()
    private val _initialSyncCompleted = MutableStateFlow(false)
    val initialSyncCompleted: StateFlow<Boolean> = _initialSyncCompleted.asStateFlow()

    suspend fun awaitInitialSync(timeoutMs: Long = 5_000L): Boolean {
        if (_initialSyncCompleted.value) return true
        return withTimeoutOrNull(timeoutMs) {
            initialSyncDeferred.await()
            true
        } ?: false
    }

    private val _state = MutableStateFlow(
        PlaybackState(
            currentSong = null,
            isPlaying = false,
            positionMs = 0,
            durationMs = 0,
            bufferedPositionMs = 0,
            beatEnergy = 0f,
            isPreparing = false,
            autoNextCountdownSeconds = null,
            shuffleEnabled = false,
            shuffleMode = ShuffleMode.RANDOM,
            repeatMode = RepeatMode.ALL,
            queue = emptyList(),
            shuffleType = ShuffleType.SONGS
        )
    )
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            val c = controller ?: return
            val pos = c.currentPosition.coerceAtLeast(0)
            val isPlaying = c.isPlaying
            val isPreparing = c.playbackState == Player.STATE_BUFFERING
            val duration = c.duration.takeIf { it != androidx.media3.common.C.TIME_UNSET && it >= 0 } ?: 0
            val bufferedPos = c.bufferedPosition.coerceAtLeast(0)
            val structuralChanged = events.containsAny(
                Player.EVENT_TIMELINE_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_PLAYLIST_METADATA_CHANGED,
                Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                Player.EVENT_REPEAT_MODE_CHANGED
            )

            if (structuralChanged || _state.value.currentSong == null || _state.value.queue.isEmpty()) {
                refreshState()
            } else {
                _state.value = _state.value.copy(
                    isPlaying = isPlaying,
                    positionMs = pos,
                    durationMs = duration,
                    bufferedPositionMs = bufferedPos,
                    isPreparing = isPreparing
                )
            }
        }
    }

    private val controllerListener = object : MediaController.Listener {
        override fun onCustomCommand(
            controller: MediaController,
            command: SessionCommand,
            args: Bundle
        ): ListenableFuture<androidx.media3.session.SessionResult> {
            if (command.customAction == "STATE_CHANGED") {
                scope.launch { applyStateChanged(args) }
            }

            return com.google.common.util.concurrent.Futures.immediateFuture(
                androidx.media3.session.SessionResult(
                    androidx.media3.session.SessionResult.RESULT_SUCCESS
                )
            )
        }
    }

    internal suspend fun applyStateChanged(args: Bundle) {
        val revision = args.getLong("state_revision", 0L)
        val restoreComplete = args.getBoolean(PlaybackController.RESTORE_COMPLETE, false)
        val explicitlyEmpty = args.getBoolean(PlaybackController.EXPLICITLY_EMPTY, false)
        stateMutex.withLock {
            if (revision > 0L && revision <= lastAppliedRevision) {
                Log.d(PlaybackPersistence.DIAG_TAG, "[C] Client ignored stale/dup STATE_CHANGED rev=$revision lastApplied=$lastAppliedRevision")
                if (restoreComplete && !_initialSyncCompleted.value) {
                    _initialSyncCompleted.value = true
                    initialSyncDeferred.complete(Unit)
                }
                return@withLock
            }

            val shuffle = args.getBoolean(
                PlaybackController.SHUFFLE_ENABLED,
                _state.value.shuffleEnabled
            )
            val shuffleModeOrdinal = args.getInt(
                PlaybackController.SHUFFLE_MODE,
                _state.value.shuffleMode.ordinal
            )
            val shuffleTypeOrdinal = args.getInt(
                PlaybackController.SHUFFLE_TYPE,
                _state.value.shuffleType.ordinal
            )
            val repeatModeOrdinal = args.getInt(
                PlaybackController.REPEAT_MODE,
                _state.value.repeatMode.ordinal
            )
            val isPlaying = args.getBoolean("is_playing", _state.value.isPlaying)
            val isPreparing = args.getBoolean("is_preparing", _state.value.isPreparing)
            val pos = args.getLong("position_ms", _state.value.positionMs)
            val duration = args.getLong("duration_ms", _state.value.durationMs)
            val bufferedPos = args.getLong(
                "buffered_position_ms",
                _state.value.bufferedPositionMs
            )
            val beatEnergy = args.getFloat("beat_energy", _state.value.beatEnergy)
            val countdown = args.getInt("auto_next_countdown", -1)
                .let { if (it <= 0) null else it }
            val currentId = args.getString("current_song_id")
            val queueIds = args.getStringArrayList("queue_ids") ?: emptyList<String>()
            val audioSessionId = args.getInt("audio_session_id", _state.value.audioSessionId)
            val loopStartMs = args.getLong(PlaybackController.LOOP_START_MS, -1L).takeIf { it >= 0L }
            val loopEndMs = args.getLong(PlaybackController.LOOP_END_MS, -1L).takeIf { it >= 0L }
            val loopEnabled = args.getBoolean(PlaybackController.LOOP_ENABLED, false)

            // Never let an un-restored or accidental empty startup snapshot wipe an already-restored queue.
            if (queueIds.isEmpty() && _state.value.queue.isNotEmpty() && !explicitlyEmpty) {
                Log.w(PlaybackPersistence.DIAG_TAG, "[C] Client ignored non-explicit empty STATE_CHANGED rev=$revision restoreComplete=$restoreComplete")
                if (restoreComplete && !_initialSyncCompleted.value) {
                    _initialSyncCompleted.value = true
                    initialSyncDeferred.complete(Unit)
                }
                return@withLock
            }

            val cacheHit = queueIds == cachedQueueIds
            val cachedSnapshot = if (cacheHit) cachedQueueSongs else emptyList()

            val (currentSongEntity, fetchedQueue) = withContext(Dispatchers.IO) {
                val dao = database.songDao()
                val current = currentId?.let { dao.getSongById(it) }
                val fetched = if (cacheHit) {
                    null
                } else {
                    loadSongsByIdsChunked(dao, queueIds)
                }
                current to fetched
            }

            if (revision > 0L && revision <= lastAppliedRevision) return@withLock
            if (revision > 0L) lastAppliedRevision = revision

            val queueSongs = if (fetchedQueue != null) {
                cachedQueueIds = queueIds
                cachedQueueSongs = fetchedQueue
                fetchedQueue
            } else {
                cachedSnapshot.map {
                    if (it.id == currentId && currentSongEntity != null) currentSongEntity else it
                }
            }

            Log.d(
                PlaybackPersistence.DIAG_TAG,
                "[C] Client applied STATE_CHANGED rev=$revision restoreComplete=$restoreComplete explicitlyEmpty=$explicitlyEmpty queueIds=${queueIds.size} resolved=${queueSongs.size} currentId=$currentId shuffle=$shuffle repeatOrd=$repeatModeOrdinal posMs=$pos"
            )

            val currentController = this@PlaybackControllerClient.controller

            val controllerId = currentController?.currentMediaItem?.mediaId
            val controllerMatches = currentController != null && controllerId == currentId

            val finalIsPlaying = if (controllerMatches) currentController!!.isPlaying else isPlaying
            val finalPos = if (controllerMatches) {
                currentController!!.currentPosition.coerceAtLeast(0)
            } else {
                pos.coerceAtLeast(0)
            }
            val finalDuration = if (controllerMatches) {
                currentController!!.duration
                    .takeIf { it != androidx.media3.common.C.TIME_UNSET && it >= 0 }
                    ?: duration
            } else {
                duration
            }
            val finalBufferedPos = if (controllerMatches) {
                currentController!!.bufferedPosition.coerceAtLeast(0)
            } else {
                bufferedPos
            }
            val finalIsPreparing = if (controllerMatches) {
                currentController!!.playbackState == Player.STATE_BUFFERING
            } else {
                isPreparing
            }

            val resolvedSong = if (currentId != null) {
                currentSongEntity ?: queueSongs.find { it.id == currentId }
            } else {
                null
            }

            _state.value = _state.value.copy(
                currentSong = resolvedSong,
                isPlaying = finalIsPlaying,
                positionMs = finalPos,
                durationMs = finalDuration,
                bufferedPositionMs = finalBufferedPos,
                beatEnergy = beatEnergy,
                isPreparing = finalIsPreparing,
                autoNextCountdownSeconds = countdown,
                shuffleEnabled = shuffle,
                shuffleMode = ShuffleMode.entries.getOrElse(shuffleModeOrdinal) {
                    _state.value.shuffleMode
                },
                shuffleType = ShuffleType.entries.getOrElse(shuffleTypeOrdinal) {
                    _state.value.shuffleType
                },
                repeatMode = RepeatMode.entries.getOrElse(repeatModeOrdinal) {
                    _state.value.repeatMode
                },
                queue = queueSongs,
                audioSessionId = audioSessionId,
                loopStartMs = loopStartMs,
                loopEndMs = loopEndMs,
                loopEnabled = loopEnabled
            )
            if (restoreComplete && !_initialSyncCompleted.value) {
                _initialSyncCompleted.value = true
                initialSyncDeferred.complete(Unit)
            }
        }
    }

    init {
        val token = SessionToken(
            appContext,
            ComponentName(appContext, MusicPlaybackService::class.java)
        )
        future = MediaController.Builder(appContext, token)
            .setListener(controllerListener)
            .buildAsync()
            .also { f ->
                f.addListener(
                    {
                        runCatching {
                            controller = f.get().also { it.addListener(playerListener) }
                            ready.complete(controller!!)
                            refreshState()
                        }
                    },
                    ContextCompat.getMainExecutor(appContext)
                )
            }

        scope.launch {
            while (currentCoroutineContext().isActive) {
                val c = controller
                if (c != null && c.isPlaying) {
                    val position = c.currentPosition.coerceAtLeast(0)
                    val duration = c.duration
                        .takeIf { it != androidx.media3.common.C.TIME_UNSET && it >= 0 }
                        ?: _state.value.durationMs
                    val bufferedPosition = c.bufferedPosition.coerceAtLeast(0)
                    _state.value = _state.value.copy(
                        positionMs = position,
                        durationMs = duration,
                        bufferedPositionMs = bufferedPosition
                    )
                }
                kotlinx.coroutines.delay(200)
            }
        }
    }

    private var cachedQueueIds = emptyList<String>()
    private var cachedQueueSongs = emptyList<SongEntity>()

    private fun logicalRepeat(c: MediaController): RepeatMode =
        RepeatMode.reconcile(c.repeatMode, _state.value.repeatMode, keepAllWhenOff = true)

    private fun refreshState() {
        val c = controller ?: return
        val ids = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }
        if (ids.isEmpty() && _state.value.queue.isNotEmpty()) {
            Log.d(PlaybackPersistence.DIAG_TAG, "[C] refreshState skipped empty MediaController mirror while queue has ${_state.value.queue.size} items")
            return
        }
        val currentId = c.currentMediaItem?.mediaId
        val extras = c.currentMediaItem?.mediaMetadata?.extras
        val posVal = c.currentPosition.coerceAtLeast(0)
        val durationVal = c.duration
            .takeIf { it != androidx.media3.common.C.TIME_UNSET && it >= 0 }
            ?: 0
        val bufferedVal = c.bufferedPosition.coerceAtLeast(0)
        val extraShuffleMode = extras?.getInt(PlaybackController.SHUFFLE_MODE, -1)?.takeIf { it in ShuffleMode.entries.indices }
            ?.let { ShuffleMode.entries[it] }
        val extraShuffleType = extras?.getInt(PlaybackController.SHUFFLE_TYPE, -1)?.takeIf { it in ShuffleType.entries.indices }
            ?.let { ShuffleType.entries[it] }

        if (ids == cachedQueueIds && cachedQueueSongs.isNotEmpty()) {
            val current = if (currentId != null) cachedQueueSongs.find { it.id == currentId } else null
            _state.value = _state.value.copy(
                currentSong = if (currentId != null) (current ?: _state.value.currentSong?.takeIf { it.id == currentId }) else null,
                isPlaying = c.isPlaying,
                positionMs = posVal,
                durationMs = durationVal,
                bufferedPositionMs = bufferedVal,
                shuffleEnabled = c.shuffleModeEnabled,
                shuffleMode = extraShuffleMode ?: _state.value.shuffleMode,
                shuffleType = extraShuffleType ?: _state.value.shuffleType,
                repeatMode = logicalRepeat(c),
                queue = cachedQueueSongs
            )
        }

        scope.launch {
            stateMutex.withLock {
                val cacheHit = ids == cachedQueueIds && cachedQueueSongs.isNotEmpty()
                val cachedSnapshot = if (cacheHit) cachedQueueSongs else emptyList()
                val (currentSongEntity, fetchedQueue) = withContext(Dispatchers.IO) {
                    val dao = database.songDao()
                    val current = currentId?.let { dao.getSongById(it) }
                    val fetched = if (cacheHit) {
                        null
                    } else {
                        loadSongsByIdsChunked(dao, ids)
                    }
                    current to fetched
                }
                val queueSongs = if (fetchedQueue != null) {
                    cachedQueueIds = ids
                    cachedQueueSongs = fetchedQueue
                    fetchedQueue
                } else {
                    cachedSnapshot.map {
                        if (it.id == currentId && currentSongEntity != null) currentSongEntity else it
                    }
                }

                val latest = controller ?: return@withLock
                val latestId = latest.currentMediaItem?.mediaId
                if (latestId != currentId) return@withLock
                if (queueSongs.isEmpty() && _state.value.queue.isNotEmpty()) {
                    Log.d(PlaybackPersistence.DIAG_TAG, "[C] refreshState async skipped empty queue over ${_state.value.queue.size} items")
                    return@withLock
                }

                val latestPosition = latest.currentPosition.coerceAtLeast(0)
                val latestDuration = latest.duration
                    .takeIf { it != androidx.media3.common.C.TIME_UNSET && it >= 0 }
                    ?: 0

                _state.value = _state.value.copy(
                    currentSong = if (currentId != null) (currentSongEntity ?: queueSongs.find { it.id == currentId }) else null,
                    isPlaying = latest.isPlaying,
                    positionMs = latestPosition,
                    durationMs = latestDuration,
                    bufferedPositionMs = latest.bufferedPosition.coerceAtLeast(0),
                    shuffleEnabled = latest.shuffleModeEnabled,
                    shuffleMode = extraShuffleMode ?: _state.value.shuffleMode,
                    shuffleType = extraShuffleType ?: _state.value.shuffleType,
                    repeatMode = logicalRepeat(latest),
                    queue = queueSongs
                )
            }
        }
    }

    fun play(song: SongEntity) = command(
        PlaybackController.PLAY_SONG,
        Bundle().apply { putString(PlaybackController.SONG_ID, song.id) }
    )

    fun pause() = withController { it.pause() }
    fun resume() = withController { it.play() }
    fun togglePlayPause() {
        if (_state.value.autoNextCountdownSeconds != null) {
            _state.value = _state.value.copy(autoNextCountdownSeconds = null, isPlaying = false)
            cancelPendingNext()
            pause()
            return
        }
        withController { if (it.isPlaying) it.pause() else it.play() }
    }
    fun seekTo(ms: Long) = withController { it.seekTo(ms.coerceAtLeast(0)) }

    fun next() = command(PlaybackController.NEXT)
    fun previous() = command(PlaybackController.PREVIOUS)

    fun stop() = withController { it.stop() }
    fun clearCurrentSource() = stop()

    fun setQueue(
        songs: List<SongEntity>,
        startIndex: Int,
        playImmediately: Boolean,
        shuffleEnabled: Boolean? = null,
        shuffleType: ShuffleType? = null
    ) = command(
        PlaybackController.SET_QUEUE,
        Bundle().apply {
            putStringArrayList(
                PlaybackController.SONG_IDS,
                ArrayList(songs.map { it.id })
            )
            putInt(PlaybackController.START_INDEX, startIndex)
            putBoolean(PlaybackController.PLAY, playImmediately)
            if (shuffleEnabled != null) {
                putBoolean(PlaybackController.SHUFFLE_ENABLED, shuffleEnabled)
            }
            if (shuffleType != null) {
                putInt(PlaybackController.SHUFFLE_TYPE, shuffleType.ordinal)
            }
        }
    )

    fun setShuffle(enabled: Boolean, mode: ShuffleMode, type: ShuffleType = _state.value.shuffleType) = command(
        PlaybackController.SET_SHUFFLE,
        Bundle().apply {
            putBoolean(PlaybackController.ENABLED, enabled)
            putInt(PlaybackController.MODE, mode.ordinal)
            putInt(PlaybackController.SHUFFLE_TYPE, type.ordinal)
        }
    )

    fun addToQueue(song: SongEntity) = command(
        PlaybackController.ADD_TO_QUEUE,
        Bundle().apply { putString(PlaybackController.SONG_ID, song.id) }
    )

    fun playNext(song: SongEntity) = command(
        PlaybackController.PLAY_NEXT,
        Bundle().apply { putString(PlaybackController.SONG_ID, song.id) }
    )

    /**
     * Removes a song from the active queue. If the song is currently playing,
     * playback advances to the next track automatically.
     */
    fun removeFromQueue(song: SongEntity) = command(
        PlaybackController.REMOVE_FROM_QUEUE,
        Bundle().apply { putString(PlaybackController.SONG_ID, song.id) }
    )
    fun moveInQueue(fromIndex: Int, toIndex: Int) = command(
        PlaybackController.MOVE_IN_QUEUE,
        Bundle().apply {
            putInt(PlaybackController.FROM_INDEX, fromIndex)
            putInt(PlaybackController.TO_INDEX, toIndex)
        }
    )


    fun updateCurrentSongMetadata(song: SongEntity) = command(
        PlaybackController.UPDATE_SONG,
        Bundle().apply { putString(PlaybackController.SONG_ID, song.id) }
    )

    fun setSongWithoutPlaying(song: SongEntity) = updateCurrentSongMetadata(song)

    fun setRepeat(one: Boolean) = setRepeatMode(if (one) RepeatMode.ONE else RepeatMode.ALL)

    fun setRepeatMode(mode: RepeatMode) = command(
        PlaybackController.SET_REPEAT,
        Bundle().apply { putInt(PlaybackController.MODE, mode.ordinal) }
    )

    fun setBandGain(index: Int, gain: Float) = command(
        PlaybackController.EQ_BAND,
        Bundle().apply {
            putInt(PlaybackController.BAND, index)
            putFloat(PlaybackController.VALUE, gain)
        }
    )

    fun setBassBoost(level: Float) = command(
        PlaybackController.BASS,
        Bundle().apply { putFloat(PlaybackController.VALUE, level) }
    )

    fun setVirtualizer(level: Float) = command(
        PlaybackController.VIRTUALIZER,
        Bundle().apply { putFloat(PlaybackController.VALUE, level) }
    )

    fun setAutoNextDelay(seconds: Int) = command(
        PlaybackController.SET_DELAY,
        Bundle().apply { putInt(PlaybackController.DELAY_SECONDS, seconds) }
    )

    fun cancelPendingNext() = command(PlaybackController.CANCEL_DELAY)
    fun triggerAutoNextWithDelay() = command(PlaybackController.TRIGGER_DELAY)

    fun setCrossfadeEnabled(enabled: Boolean) = command(
        PlaybackController.SET_CROSSFADE_ENABLED,
        Bundle().apply { putBoolean(PlaybackController.CROSSFADE_ENABLED, enabled) }
    )

    fun setCrossfadeDuration(seconds: Int) = command(
        PlaybackController.SET_CROSSFADE_DURATION,
        Bundle().apply { putInt(PlaybackController.CROSSFADE_DURATION_SECONDS, seconds) }
    )

    fun setAbLoop(startMs: Long?, endMs: Long?, enabled: Boolean) = command(
        PlaybackController.SET_AB_LOOP,
        Bundle().apply {
            putLong(PlaybackController.LOOP_START_MS, startMs ?: -1L)
            putLong(PlaybackController.LOOP_END_MS, endMs ?: -1L)
            putBoolean(PlaybackController.LOOP_ENABLED, enabled)
        }
    )

    fun clearAbLoop() = command(PlaybackController.CLEAR_AB_LOOP)

    fun setSleepFadeVolume(multiplier: Float) = command(
        PlaybackController.SET_SLEEP_FADE_VOLUME,
        Bundle().apply { putFloat(PlaybackController.SLEEP_FADE_VOLUME, multiplier.coerceIn(0f, 1f)) }
    )

    fun applyPreset(p: EqualizerPresetEntity) = command(
        PlaybackController.PRESET,
        Bundle().apply {
            putBundle(
                PlaybackController.PRESET_DATA,
                Bundle().apply {
                    putString("name", p.name)
                    putBoolean("isCustom", p.isCustom)
                    putFloat("band60Hz", p.band60Hz)
                    putFloat("band230Hz", p.band230Hz)
                    putFloat("band910Hz", p.band910Hz)
                    putFloat("band4kHz", p.band4kHz)
                    putFloat("band14kHz", p.band14kHz)
                    putFloat("bassBoost", p.bassBoost)
                    putFloat("virtualizer", p.virtualizer)
                }
            )
        }
    )

    private fun command(action: String, args: Bundle = Bundle()) {
        scope.launch {
            commandMutex.withLock {
                runCatching {
                    val c = ready.await()
                    val future = c.sendCustomCommand(
                        SessionCommand(action, Bundle.EMPTY),
                        args
                    )
                    suspendCancellableCoroutine<Unit> { continuation ->
                        future.addListener(
                            {
                                if (continuation.isActive) continuation.resume(Unit)
                            },
                            ContextCompat.getMainExecutor(appContext)
                        )
                        continuation.invokeOnCancellation { future.cancel(true) }
                    }
                }
            }
        }
    }

    private fun withController(block: (MediaController) -> Unit) {
        scope.launch {
            commandMutex.withLock {
                runCatching { block(ready.await()) }
            }
        }
    }

    fun release() {
        controller?.removeListener(playerListener)
        controller?.release()
        future?.cancel(true)
        controller = null
        future = null
        scope.cancel()
    }
}
