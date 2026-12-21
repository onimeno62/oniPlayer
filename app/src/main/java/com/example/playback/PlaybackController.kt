package com.example.playback

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaSession
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import androidx.media3.common.util.UnstableApi
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import com.example.data.database.OniDatabase
import com.example.data.entity.EqualizerPresetEntity
import com.example.data.entity.SongEntity
import com.example.data.preferences.PlayerSettings
import com.example.data.preferences.PlayerSettingsStore
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import com.example.data.preferences.oniSettingsDataStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Service-owned playback engine. The Activity and ViewModels never own ExoPlayer. */

@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackController(private val service: MediaSessionService) {
    companion object {
        const val SET_QUEUE = "com.example.oniplayer.SET_QUEUE"
        const val PLAY_SONG = "com.example.oniplayer.PLAY_SONG"
        const val SET_SHUFFLE = "com.example.oniplayer.SET_SHUFFLE"
        const val SET_REPEAT = "com.example.oniplayer.SET_REPEAT"
        const val ADD_TO_QUEUE = "com.example.oniplayer.ADD_TO_QUEUE"
        const val PLAY_NEXT = "com.example.oniplayer.PLAY_NEXT"
        const val UPDATE_SONG = "com.example.oniplayer.UPDATE_SONG"
        const val TOGGLE_FAVORITE = "com.example.oniplayer.TOGGLE_FAVORITE"
        const val EQ_BAND = "com.example.oniplayer.EQ_BAND"
        const val BASS = "com.example.oniplayer.BASS"
        const val VIRTUALIZER = "com.example.oniplayer.VIRTUALIZER"
        const val PRESET = "com.example.oniplayer.PRESET"
        const val SET_DELAY = "com.example.oniplayer.SET_DELAY"
        const val CANCEL_DELAY = "com.example.oniplayer.CANCEL_DELAY"
        const val TRIGGER_DELAY = "com.example.oniplayer.TRIGGER_DELAY"
        const val NEXT = "com.example.oniplayer.NEXT"
        const val PREVIOUS = "com.example.oniplayer.PREVIOUS"
        const val REMOVE_FROM_QUEUE = "com.example.oniplayer.REMOVE_FROM_QUEUE"
        const val MOVE_IN_QUEUE = "com.example.oniplayer.MOVE_IN_QUEUE"
        const val END_SESSION = "com.example.oniplayer.END_SESSION"
        const val SET_CROSSFADE_ENABLED = "com.example.oniplayer.SET_CROSSFADE_ENABLED"
        const val SET_CROSSFADE_DURATION = "com.example.oniplayer.SET_CROSSFADE_DURATION"
        const val SET_AB_LOOP = "com.example.oniplayer.SET_AB_LOOP"
        const val CLEAR_AB_LOOP = "com.example.oniplayer.CLEAR_AB_LOOP"
        const val SET_SLEEP_FADE_VOLUME = "com.example.oniplayer.SET_SLEEP_FADE_VOLUME"

        const val SONG_IDS = "song_ids"
        const val SONG_ID = "song_id"
        const val START_INDEX = "start_index"
        const val PLAY = "play"
        const val ENABLED = "enabled"
        const val MODE = "mode"
        const val VALUE = "value"
        const val BAND = "band"
        const val DELAY_SECONDS = "delay_seconds"
        const val PRESET_DATA = "preset"
        const val SHUFFLE_ENABLED = "shuffle_enabled"
        const val SHUFFLE_MODE = "shuffle_mode"
        const val SHUFFLE_TYPE = "shuffle_type"
        const val REPEAT_MODE = "repeat_mode"
        const val SHUFFLE_ORDER = "shuffle_order"
        const val FROM_INDEX = "from_index"
        const val TO_INDEX = "to_index"
        const val CROSSFADE_ENABLED = "crossfade_enabled"
        const val CROSSFADE_DURATION_SECONDS = "crossfade_duration_seconds"
        const val LOOP_START_MS = "loop_start_ms"
        const val LOOP_END_MS = "loop_end_ms"
        const val LOOP_ENABLED = "loop_enabled"
        const val SLEEP_FADE_VOLUME = "sleep_fade_volume"
        const val RESTORE_COMPLETE = "restore_complete"
        const val EXPLICITLY_EMPTY = "explicitly_empty"

        private const val RESTART_ON_PREVIOUS_THRESHOLD_MS = 3_000L
        private const val DIAG_TAG = PlaybackPersistence.DIAG_TAG
    }

    private val context: Context = service.applicationContext
    private val dao = OniDatabase.getDatabase(context).songDao()
    private val persistence = PlaybackPersistence(context)
    private val audioEffectsController = AudioEffectsController(context)
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    internal val commandMutex = Mutex()
    private val _isReleased = AtomicBoolean(false)
    private val isRestoring = AtomicBoolean(true)
    private val restorationFinished = AtomicBoolean(false)
    private val hasExplicitQueueCommand = AtomicBoolean(false)
    private val queueExplicitlyCleared = AtomicBoolean(false)
    @Volatile private var pendingShuffleOverride: Triple<Boolean, ShuffleMode, ShuffleType>? = null
    @Volatile private var pendingRepeatOverride: RepeatMode? = null
    private val persistenceRevision = AtomicLong(0L)
    val isReleased: Boolean get() = _isReleased.get()
    val isRestoreComplete: Boolean get() = restorationFinished.get()
    private val playbackDelayController = PlaybackDelayController(
        scope = scope,
        onDelayFinished = {
            if (isReleased) return@PlaybackDelayController
            delayedAdvancePending = false
            crossfadeAtBoundary = false
            crossfadeGain = 1f
            applyMasterVolume()
            player.play()
        }
    )

    private val stereoBalanceProcessor = StereoBalanceAudioProcessor()
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var lastOutputRoute: AudioOutputRoute? = null

    private val renderersFactory = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean
        ): AudioSink {
            return DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(stereoBalanceProcessor))
                .build()
        }

        override fun buildVideoRenderers(
            context: Context,
            extensionRendererMode: Int,
            mediaCodecSelector: MediaCodecSelector,
            enableDecoderFallback: Boolean,
            eventHandler: Handler,
            eventListener: VideoRendererEventListener,
            allowedVideoJoiningTimeMs: Long,
            out: ArrayList<Renderer>
        ) {
        }

        override fun buildCameraMotionRenderers(
            context: Context,
            extensionRendererMode: Int,
            out: ArrayList<Renderer>
        ) {
        }

        override fun buildImageRenderers(
            context: Context,
            out: ArrayList<Renderer>
        ) {
        }

        override fun buildMiscellaneousRenderers(
            context: Context,
            eventHandler: Handler,
            extensionRendererMode: Int,
            out: ArrayList<Renderer>
        ) {
        }

    }.apply {
        setEnableDecoderFallback(true)
        setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
    }

    private val trackSelector = DefaultTrackSelector(context).apply {
        setParameters(
            buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                .setTrackTypeDisabled(C.TRACK_TYPE_IMAGE, true)
                .setTrackTypeDisabled(C.TRACK_TYPE_CAMERA_MOTION, true)
        )
    }

    val player = ExoPlayer.Builder(context, renderersFactory)
        .setTrackSelector(trackSelector)
        .setHandleAudioBecomingNoisy(true)
        .build()
    val mediaSession = MediaSession.Builder(service, player)
        .setId("oni_session_${System.identityHashCode(this)}")
        .setCallback(SessionCallback())
        .setMediaButtonPreferences(
            listOf(
                CommandButton.Builder(CommandButton.ICON_STOP)
                    .setDisplayName("End oniPlayer")
                    .setSessionCommand(SessionCommand(END_SESSION, Bundle.EMPTY))
                    .build()
            )
        )
        .build()

    private val _state = MutableStateFlow(PlaybackState(null, false, 0, 0, 0, 0f, false, null, false, ShuffleMode.RANDOM, RepeatMode.ALL, emptyList()))
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var baseQueue = emptyList<SongEntity>()
    private var shuffleEnabled = false
    private var shuffleMode = ShuffleMode.RANDOM
    private var shuffleType = ShuffleType.SONGS
    private var repeatMode = RepeatMode.ALL
    private var preparing = false

    private var preShuffleAllQueue: List<String> = emptyList()

    private var publishSuppressed = false

    private var playerSettings = PlayerSettings()
    private var crossfadeEnabled = false
    private var crossfadeDurationMs = 0L
    private var crossfadeJob: Job? = null
    private var crossfadeWatcherJob: Job? = null
    private var crossfadeAtBoundary = false
    private var crossfadeGain = 1f
    private var sleepFadeMultiplier = 1f
    private var abLoopState = AbLoopState()
    private var abLoopWatcherJob: Job? = null
    private var delayedAdvancePending = false
    private var appliedAudioFocus: Boolean? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var loudnessSessionId = C.AUDIO_SESSION_ID_UNSET
    private val musicAudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (isReleased) return
            val addedBluetooth = addedDevices?.any {
                it.isSink && (it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
            } == true
            applyOutputRoutePreset(force = false)
            if (addedBluetooth && playerSettings.bluetoothAutoResume && !player.isPlaying && player.currentMediaItem != null) {
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            if (isReleased) return
            applyOutputRoutePreset(force = false)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isReleased) return
            if (!isPlaying && !crossfadeAtBoundary) {
                crossfadeGain = 1f
                applyMasterVolume()
                crossfadeJob?.cancel()
                crossfadeJob = null
            }
            syncCrossfadeWatcher()
            syncAbLoopWatcher()
            publish()
            savePlaybackState()
        }
        override fun onPlaybackStateChanged(state: Int) {
            if (isReleased) return
            preparing = state == Player.STATE_BUFFERING
            publish()
            savePlaybackState()
        }
        override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
            if (isReleased) return
            // Clear per-track A-B loop when changing tracks.
            if (abLoopState.startMs != null || abLoopState.endMs != null) {
                abLoopState = AbLoopState()
                syncAbLoopWatcher()
            }
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && playbackDelayController.hasDelay) {
                delayedAdvancePending = true
                crossfadeAtBoundary = true
                crossfadeJob?.cancel()
                crossfadeJob = null
                crossfadeGain = 1f
                applyMasterVolume()
                player.pause()
                playbackDelayController.startDelay()
            } else if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && !delayedAdvancePending) {
                cancelDelay(publishState = false)
                crossfadeAtBoundary = false
                crossfadeJob?.cancel()
                crossfadeGain = 1f
                applyMasterVolume()
            } else if (delayedAdvancePending) {
                crossfadeAtBoundary = true
                crossfadeGain = 1f
                applyMasterVolume()
            } else if (crossfadeEnabled && crossfadeDurationMs > 0L && playerSettings.gaplessEnabled) {
                crossfadeAtBoundary = true
                crossfadeGain = 0f
                applyMasterVolume()
                startFadeIn()
            } else {
                crossfadeAtBoundary = false
                crossfadeGain = 1f
                applyMasterVolume()
            }
            publish()
            if (item != null && player.playWhenReady && reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                scope.launch { recordPlay(item.mediaId) }
            }
            savePlaybackState()
        }
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (isReleased) return
            val itemChanged = oldPosition.mediaItem?.mediaId != newPosition.mediaItem?.mediaId
            if (!itemChanged) publish()
            savePlaybackState()
        }
        override fun onAudioSessionIdChanged(id: Int) {
            if (isReleased) return
            audioEffectsController.attachToAudioSession(id)
            applyLoudnessBoost(id)
            publish()
        }
        override fun onRepeatModeChanged(playerRepeatMode: Int) {
            if (isReleased || isRestoring.get()) return
            val reconciled = RepeatMode.reconcile(playerRepeatMode, repeatMode, keepAllWhenOff = playbackDelayController.hasDelay)
            if (reconciled != repeatMode) {
                repeatMode = reconciled
                player.pauseAtEndOfMediaItems = repeatMode == RepeatMode.SINGLE
            }
            publish()
            savePlaybackState("onRepeatModeChanged")
        }
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (isReleased || isRestoring.get()) return
            this@PlaybackController.shuffleEnabled = shuffleModeEnabled
            publish()
            savePlaybackState("onShuffleModeEnabledChanged")
        }
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            if (isReleased) return
            preparing = false
            Log.e("PlaybackController", "ExoPlayer error: ${error.errorCodeName}", error)
            publish()
        }
    }

    init {
        Log.d(DIAG_TAG, "[B] PlaybackController created instance=${System.identityHashCode(this)}")
        player.addListener(playerListener)
        runCatching { audioManager.registerAudioDeviceCallback(audioDeviceCallback, Handler(Looper.getMainLooper())) }
        scope.launch {
            PlayerSettingsStore.settings(context).collect { settings ->
                if (!isReleased) applyPlayerSettings(settings)
            }
        }
        scope.launch {
            while (isActive && !isReleased) {
                if (player.isPlaying) {
                    val pos = player.currentPosition
                    withContext(Dispatchers.IO) {
                        if (!isReleased) persistence.savePosition(pos)
                    }
                }
                delay(5000)
            }
        }
        scope.launch {
            playbackDelayController.countdown.collect {
                if (!isReleased) publish()
            }
        }
        scope.launch {
            context.oniSettingsDataStore.data.collect { prefs ->
                if (isReleased) return@collect
                val savedDelay = (prefs[intPreferencesKey("playback_delay_seconds")] ?: 0).coerceAtLeast(0)
                if (savedDelay != playbackDelayController.delaySeconds) {
                    playbackDelayController.setDelay(savedDelay)
                    if (!isRestoring.get()) {
                        applyRepeatMode()
                        publish()
                    } else {
                        Log.d(DIAG_TAG, "[B] Delay setting ($savedDelay s) received during restore; deferred applyRepeatMode/publish")
                    }
                }
                crossfadeEnabled = prefs[booleanPreferencesKey("crossfade_enabled")] ?: false
                crossfadeDurationMs = (prefs[intPreferencesKey("crossfade_duration_seconds")] ?: 5)
                    .coerceIn(0, 30) * 1000L
                syncCrossfadeWatcher()
            }
        }
        restorePlaybackState()
    }

    private fun applyPlayerSettings(settings: PlayerSettings) {
        val prevRoutePresets = Triple(playerSettings.eqPresetSpeaker, playerSettings.eqPresetWired, playerSettings.eqPresetBluetooth)
        playerSettings = settings
        try {
            val effectivePitch = if (settings.pitchLock) 1f else settings.playbackPitch
            val params = PlaybackParameters(settings.playbackSpeed, effectivePitch)
            if (player.playbackParameters != params) player.playbackParameters = params
            if (player.skipSilenceEnabled != settings.skipSilence) player.skipSilenceEnabled = settings.skipSilence
            if (appliedAudioFocus != settings.handleAudioFocus) {
                player.setAudioAttributes(musicAudioAttributes, settings.handleAudioFocus)
                appliedAudioFocus = settings.handleAudioFocus
            }
            player.setHandleAudioBecomingNoisy(settings.pauseOnDisconnect)
            stereoBalanceProcessor.setBalance(settings.stereoBalance)
        } catch (t: Throwable) {
            Log.w("PlaybackController", "Failed to apply player settings", t)
        }
        applyMasterVolume()
        applyLoudnessBoost(player.audioSessionId)
        syncCrossfadeWatcher()
        val newRoutePresets = Triple(settings.eqPresetSpeaker, settings.eqPresetWired, settings.eqPresetBluetooth)
        if (newRoutePresets != prevRoutePresets) {
            applyOutputRoutePreset(force = true)
        }
    }

    private fun currentOutputRoute(): AudioOutputRoute {
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull().orEmpty()
        return when {
            outputs.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
            } -> AudioOutputRoute.BLUETOOTH
            outputs.any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_DEVICE
            } -> AudioOutputRoute.WIRED
            else -> AudioOutputRoute.SPEAKER
        }
    }

    private fun applyOutputRoutePreset(force: Boolean) {
        val route = currentOutputRoute()
        if (!force && route == lastOutputRoute) return
        lastOutputRoute = route
        val presetName = when (route) {
            AudioOutputRoute.SPEAKER -> playerSettings.eqPresetSpeaker
            AudioOutputRoute.WIRED -> playerSettings.eqPresetWired
            AudioOutputRoute.BLUETOOTH -> playerSettings.eqPresetBluetooth
        }.trim()
        if (presetName.isEmpty()) return
        scope.launch {
            val preset = withContext(Dispatchers.IO) {
                runCatching { dao.getAllPresets().first().firstOrNull { it.name.equals(presetName, ignoreCase = true) } }.getOrNull()
            }
            if (preset != null && !isReleased) {
                audioEffectsController.applyPreset(preset)
            }
        }
    }

    private fun applyMasterVolume() {
        val song = _state.value.currentSong
        val rg = AudioTransitionMath.replayGainMultiplier(
            mode = playerSettings.replayGainMode,
            format = song?.format,
            bitrate = song?.bitrate ?: 320
        )
        player.volume = (crossfadeGain * sleepFadeMultiplier * rg).coerceIn(0f, 1f)
    }

    private fun applyLoudnessBoost(sessionId: Int) {
        val gainMb = (playerSettings.loudnessBoostDb * 100f).toInt()
        try {
            if (gainMb <= 0 || sessionId <= 0 || sessionId == C.AUDIO_SESSION_ID_UNSET) {
                loudnessEnhancer?.setEnabled(false)
                return
            }
            val supported = runCatching {
                AudioEffect.queryEffects()?.any { it.type == AudioEffect.EFFECT_TYPE_LOUDNESS_ENHANCER } == true
            }.getOrDefault(false)
            if (!supported) {
                loudnessEnhancer?.setEnabled(false)
                return
            }
            if (loudnessEnhancer == null || loudnessSessionId != sessionId) {
                loudnessEnhancer?.release()
                loudnessEnhancer = LoudnessEnhancer(sessionId)
                loudnessSessionId = sessionId
            }
            loudnessEnhancer?.setTargetGain(gainMb)
            loudnessEnhancer?.setEnabled(true)
        } catch (t: Throwable) {
            Log.w("PlaybackController", "LoudnessEnhancer unavailable", t)
            runCatching { loudnessEnhancer?.release() }
            loudnessEnhancer = null
            loudnessSessionId = C.AUDIO_SESSION_ID_UNSET
        }
    }

    suspend fun setQueue(
        ids: List<String>,
        startIndex: Int,
        playImmediately: Boolean,
        shuffleOverride: Boolean? = null,
        shuffleTypeOverride: ShuffleType? = null
    ) {
        if (isReleased) return
        markExplicitQueueCommand("SET_QUEUE(count=${ids.size})")
        queueExplicitlyCleared.set(false)
        val distinctIds = ids.distinct()
        val songs = withContext(Dispatchers.IO) {
            if (isReleased) return@withContext emptyList()
            loadSongsByIdsChunked(dao, distinctIds)
        }
        if (isReleased || songs.isEmpty()) {
            Log.w(DIAG_TAG, "[D] setQueue ignored: requested=${distinctIds.size} resolved=${songs.size} isReleased=$isReleased")
            return
        }
        if (shuffleOverride != null) {
            shuffleEnabled = shuffleOverride
        }
        if (shuffleTypeOverride != null) {
            shuffleType = shuffleTypeOverride
        }
        baseQueue = songs
        preShuffleAllQueue = emptyList()
        val sourceIndex = startIndex.coerceIn(0, songs.lastIndex)
        val startId = songs[sourceIndex].id
        preparing = true
        player.setMediaItems(songs.map(::mediaItem), sourceIndex, 0L)
        if (shuffleEnabled && shuffleType == ShuffleType.ALL) {
            expandToLibrary()
        }
        if (shuffleEnabled) {
            player.setShuffleOrder(buildShuffleOrder(currentQueue(), startId))
        } else {
            player.setShuffleOrder(ShuffleOrder.UnshuffledShuffleOrder(player.mediaItemCount))
        }
        player.setShuffleModeEnabled(shuffleEnabled)
        applyRepeatMode()
        player.prepare()
        if (playImmediately) {
            player.play()
            scope.launch { recordPlay(startId) }
        } else player.pause()
        publish(currentQueue())
        savePlaybackStateAndAwait("setQueue")
    }

    suspend fun playSong(id: String) {
        if (isReleased) return
        markExplicitQueueCommand("PLAY_SONG($id)")
        queueExplicitlyCleared.set(false)
        val currentItem = player.currentMediaItem
        if (currentItem?.mediaId == id) {
            if (!player.isPlaying) {
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
            return
        }
        val index = indexOf(id)
        if (index >= 0) {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.seekTo(index, 0L)
            player.play()
            scope.launch { recordPlay(id) }
            savePlaybackStateAndAwait("playSong:existing")
            return
        }
        val song = withContext(Dispatchers.IO) {
            if (isReleased) return@withContext null
            dao.getSongById(id)
        } ?: return
        if (isReleased) return
        val insertIndex = if (player.mediaItemCount == 0) 0 else (player.currentMediaItemIndex + 1).coerceAtMost(player.mediaItemCount)
        val currentId = player.currentMediaItem?.mediaId ?: if (player.mediaItemCount > 0) _state.value.currentSong?.id else null
        val baseIndex = baseQueue.indexOfFirst { it.id == currentId }
        baseQueue = if (baseIndex >= 0) {
            baseQueue.toMutableList().apply { add(baseIndex + 1, song) }
        } else {
            baseQueue + song
        }
        player.addMediaItem(insertIndex, mediaItem(song))
        player.seekTo(insertIndex, 0L)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
        scope.launch { recordPlay(id) }
        publish()
        savePlaybackStateAndAwait("playSong:inserted")
    }

    fun pause() {
        if (!isReleased) {
            if (playbackDelayController.countdown.value != null) {
                cancelDelay(publishState = false)
            }
            player.pause()
            publish()
            savePlaybackState()
        }
    }
    fun resume() {
        if (!isReleased) {
            if (playbackDelayController.countdown.value != null) {
                cancelDelay(publishState = false)
            }
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }
    fun toggle() {
        if (!isReleased) {
            if (playbackDelayController.countdown.value != null) {
                cancelDelay(publishState = false)
                player.pause()
                publish()
                return
            }
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
        }
    }
    fun seek(positionMs: Long) { if (!isReleased) player.seekTo(positionMs.coerceAtLeast(0)) }
    fun next() {
        if (!isReleased) {
            cancelDelay(publishState = false)
            crossfadeAtBoundary = false
            delayedAdvancePending = false
            crossfadeJob?.cancel()
            crossfadeGain = 1f
            applyMasterVolume()
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.seekToNextMediaItem()
            player.play()
        }
    }
    fun previous() {
        if (!isReleased) {
            cancelDelay(publishState = false)
            crossfadeAtBoundary = false
            crossfadeJob?.cancel()
            crossfadeGain = 1f
            applyMasterVolume()
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            if (playerSettings.rewindOnPrevious && player.currentPosition > RESTART_ON_PREVIOUS_THRESHOLD_MS) {
                player.seekTo(0L)
            } else {
                player.seekToPreviousMediaItem()
            }
            player.play()
        }
    }
    fun stop() { if (!isReleased) player.stop() }

    suspend fun setShuffle(
        enabled: Boolean,
        mode: ShuffleMode,
        type: ShuffleType = shuffleType,
        suppliedOrder: IntArray? = null
    ) {
        if (isReleased) return
        if (isRestoring.get() && !restorationFinished.get()) {
            Log.d(DIAG_TAG, "[B] Startup SET_SHUFFLE received before restore completed (enabled=$enabled mode=$mode type=$type) — queuing without cancelling restore")
            pendingShuffleOverride = Triple(enabled, mode, type)
            shuffleEnabled = enabled
            shuffleMode = mode
            shuffleType = type
            return
        }
        val wasShuffleAll = shuffleEnabled && shuffleType == ShuffleType.ALL
        val willShuffleAll = enabled && type == ShuffleType.ALL
        shuffleEnabled = enabled
        shuffleMode = mode
        shuffleType = type
        if (player.mediaItemCount > 0) {
            if (willShuffleAll && !wasShuffleAll) {
                expandToLibrary()
            } else if (wasShuffleAll && !willShuffleAll) {
                restorePreShuffleAllQueue()
            }
            if (isReleased) return
            val currentId = player.currentMediaItem?.mediaId
            val count = player.mediaItemCount
            val isValidSuppliedOrder = type == ShuffleType.SONGS &&
                suppliedOrder != null &&
                suppliedOrder.size == count &&
                suppliedOrder.toSet().size == count &&
                suppliedOrder.all { it in 0 until count }
            val shuffleOrder = if (enabled) {
                if (isValidSuppliedOrder) {
                    ShuffleOrder.DefaultShuffleOrder(suppliedOrder, System.nanoTime())
                } else {
                    buildShuffleOrder(currentQueue(), currentId)
                }
            } else {
                ShuffleOrder.UnshuffledShuffleOrder(count)
            }
            player.setShuffleOrder(shuffleOrder)
            player.setShuffleModeEnabled(enabled)
        }
        publish(currentQueue())
        savePlaybackStateAndAwait("setShuffle")
    }

    private suspend fun expandToLibrary() {
        val currentId = player.currentMediaItem?.mediaId ?: return
        val before = currentQueue()
        val library = withContext(Dispatchers.IO) {
            if (isReleased) emptyList() else runCatching { dao.getAllSongs().first() }.getOrDefault(emptyList())
        }
        if (isReleased || library.isEmpty()) return
        val currentSong = before.find { it.id == currentId } ?: library.find { it.id == currentId } ?: return
        if (preShuffleAllQueue.isEmpty()) preShuffleAllQueue = before.map { it.id }
        replaceQueueKeepingCurrent(listOf(currentSong) + library.filter { it.id != currentId })
    }

    private suspend fun restorePreShuffleAllQueue() {
        val ids = preShuffleAllQueue
        preShuffleAllQueue = emptyList()
        if (ids.isEmpty()) return
        val currentId = player.currentMediaItem?.mediaId ?: return
        val songs = withContext(Dispatchers.IO) {
            if (isReleased) return@withContext emptyList()
            loadSongsByIdsChunked(dao, ids)
        }
        if (isReleased || songs.isEmpty()) return
        val target = if (songs.any { it.id == currentId }) {
            songs
        } else {
            val current = currentQueue().find { it.id == currentId } ?: return
            listOf(current) + songs
        }
        replaceQueueKeepingCurrent(target)
    }

    private fun replaceQueueKeepingCurrent(target: List<SongEntity>) {
        val currentId = player.currentMediaItem?.mediaId ?: return
        val pivot = target.indexOfFirst { it.id == currentId }
        if (pivot < 0) return
        publishSuppressed = true
        try {
            val currentIndex = player.currentMediaItemIndex
            val count = player.mediaItemCount
            if (currentIndex + 1 < count) player.removeMediaItems(currentIndex + 1, count)
            if (currentIndex > 0) player.removeMediaItems(0, currentIndex)
            val before = target.subList(0, pivot)
            val after = target.subList(pivot + 1, target.size)
            if (after.isNotEmpty()) player.addMediaItems(1, after.map(::mediaItem))
            if (before.isNotEmpty()) player.addMediaItems(0, before.map(::mediaItem))
            baseQueue = target
        } finally {
            publishSuppressed = false
        }
    }

    suspend fun addToQueue(id: String) {
        if (isReleased) return
        markExplicitQueueCommand("ADD_TO_QUEUE($id)")
        queueExplicitlyCleared.set(false)
        val song = withContext(Dispatchers.IO) {
            if (isReleased) return@withContext null
            dao.getSongById(id)
        } ?: return
        if (isReleased || indexOf(id) >= 0) return
        baseQueue = baseQueue + song
        player.addMediaItem(mediaItem(song))
        publish(currentQueue())
        savePlaybackStateAndAwait("addToQueue")
    }

    /** Stops playback, clears the active queue, persists the cleared state, and stops the service. */
    private fun endPlaybackSession() {
        if (isReleased) return
        markExplicitQueueCommand("END_SESSION")
        queueExplicitlyCleared.set(true)
        player.stop()
        player.clearMediaItems()
        baseQueue = emptyList()
        publish(emptyList())
        persistStateNow(allowEmpty = true, reason = "endPlaybackSession")
        service.stopSelf()
    }

    /** Reorders the active Media3 playlist without interrupting the current track. */
    suspend fun moveInQueue(fromIndex: Int, toIndex: Int) {
        if (isReleased) return
        markExplicitQueueCommand("MOVE_IN_QUEUE($fromIndex->$toIndex)")
        val count = player.mediaItemCount
        if (fromIndex !in 0 until count || toIndex !in 0 until count || fromIndex == toIndex) return
        player.moveMediaItem(fromIndex, toIndex)
        val reorderedIds = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
        val byId = baseQueue.associateBy { it.id }
        baseQueue = reorderedIds.mapNotNull { byId[it] }
        publish(currentQueue())
        savePlaybackStateAndAwait("moveInQueue")
    }

    /** Removes a song from the queue. If it's currently playing, advances to next. */
    suspend fun removeFromQueue(id: String) {
        if (isReleased) return
        markExplicitQueueCommand("REMOVE_FROM_QUEUE($id)")
        val index = indexOf(id)
        if (index < 0) return
        val isCurrentlyPlaying = player.currentMediaItem?.mediaId == id
        var emptiedExplicitly = false
        baseQueue = baseQueue.filter { it.id != id }
        if (isCurrentlyPlaying) {
            if (player.mediaItemCount <= 1) {
                emptiedExplicitly = true
                queueExplicitlyCleared.set(true)
                player.stop()
                player.clearMediaItems()
                baseQueue = emptyList()
            } else {
                val nextIndex = if (index + 1 < player.mediaItemCount) index else index - 1
                player.removeMediaItem(index)
                if (nextIndex in 0 until player.mediaItemCount) {
                    player.seekTo(nextIndex, 0L)
                }
            }
        } else {
            player.removeMediaItem(index)
        }
        publish(currentQueue())
        savePlaybackStateAndAwait(reason = "removeFromQueue", allowEmpty = emptiedExplicitly)
    }

    suspend fun playNext(id: String) {
        val currentId = player.currentMediaItem?.mediaId ?: if (player.mediaItemCount > 0) _state.value.currentSong?.id else null
        if (isReleased || id == currentId) return
        markExplicitQueueCommand("PLAY_NEXT($id)")
        queueExplicitlyCleared.set(false)
        val song = withContext(Dispatchers.IO) {
            if (isReleased) return@withContext null
            dao.getSongById(id)
        } ?: return
        if (isReleased) return
        val old = indexOf(id)
        val currentIndex = if (player.mediaItemCount > 0) player.currentMediaItemIndex.coerceIn(0, player.mediaItemCount - 1) else 0
        val filtered = baseQueue.filterNot { it.id == id }
        val baseIndex = filtered.indexOfFirst { it.id == currentId }
        baseQueue = if (baseIndex >= 0) filtered.toMutableList().apply { add(baseIndex + 1, song) } else filtered + song

        val insertIndex = if (player.mediaItemCount == 0) {
            0
        } else if (old in 0 until currentIndex) {
            player.removeMediaItem(old)
            currentIndex.coerceAtMost(player.mediaItemCount)
        } else {
            if (old > currentIndex) player.removeMediaItem(old)
            (currentIndex + 1).coerceAtMost(player.mediaItemCount)
        }
        player.addMediaItem(insertIndex, mediaItem(song))
        publish(currentQueue())
        savePlaybackStateAndAwait("playNext")
    }

    suspend fun updateSong(id: String) {
        if (isReleased) return
        val song = withContext(Dispatchers.IO) {
            if (isReleased) return@withContext null
            dao.getSongById(id)
        } ?: return
        if (isReleased) return
        val index = indexOf(id)
        if (index >= 0) player.replaceMediaItem(index, mediaItem(song))
        baseQueue = baseQueue.map { if (it.id == id) song else it }
        if (player.currentMediaItem?.mediaId == id) _state.value = _state.value.copy(currentSong = song)
        publish(currentQueue())
    }

    suspend fun toggleFavorite() {
        if (isReleased) return
        val id = player.currentMediaItem?.mediaId ?: return
        val song = withContext(Dispatchers.IO) {
            if (isReleased) return@withContext null
            dao.getSongById(id)
        } ?: return
        if (isReleased) return
        withContext(Dispatchers.IO) {
            if (!isReleased) {
                dao.updateSong(song.copy(isFavorite = !song.isFavorite))
            }
        }
        if (isReleased) return
        updateSong(id)
    }

    fun setRepeat(one: Boolean) {
        setRepeatMode(if (one) RepeatMode.ONE else RepeatMode.ALL)
    }

    fun setRepeatMode(mode: RepeatMode) {
        if (isReleased) return
        if (isRestoring.get() && !restorationFinished.get()) {
            Log.d(DIAG_TAG, "[B] Startup SET_REPEAT received before restore completed (mode=$mode) — queuing without cancelling restore")
            pendingRepeatOverride = mode
            repeatMode = mode
            return
        }
        repeatMode = mode
        applyRepeatMode()
        publish()
        savePlaybackState("setRepeatMode")
    }

    fun setDelay(seconds: Int) {
        if (isReleased) return
        playbackDelayController.setDelay(seconds)
        delayedAdvancePending = false
        crossfadeAtBoundary = false
        crossfadeJob?.cancel()
        crossfadeJob = null
        crossfadeGain = 1f
        applyMasterVolume()
        applyRepeatMode()
        publish()
    }

    fun setCrossfadeEnabled(enabled: Boolean) {
        if (isReleased) return
        crossfadeEnabled = enabled
        if (!enabled) {
            crossfadeJob?.cancel()
            crossfadeJob = null
            crossfadeAtBoundary = false
            crossfadeGain = 1f
            applyMasterVolume()
        }
        syncCrossfadeWatcher()
    }

    fun setCrossfadeDuration(seconds: Int) {
        if (isReleased) return
        crossfadeDurationMs = seconds.coerceIn(0, 30) * 1000L
        if (crossfadeDurationMs == 0L) {
            crossfadeJob?.cancel()
            crossfadeJob = null
            crossfadeAtBoundary = false
            crossfadeGain = 1f
            applyMasterVolume()
        }
        syncCrossfadeWatcher()
    }

    private fun syncCrossfadeWatcher() {
        val shouldWatch = !isReleased && crossfadeEnabled && crossfadeDurationMs > 0L && playerSettings.gaplessEnabled && player.isPlaying
        if (shouldWatch) {
            if (crossfadeWatcherJob?.isActive == true) return
            crossfadeWatcherJob = scope.launch {
                while (isActive && !isReleased && crossfadeEnabled && crossfadeDurationMs > 0L && playerSettings.gaplessEnabled && player.isPlaying) {
                    updateCrossfadeVolume()
                    delay(50L)
                }
            }
        } else {
            crossfadeWatcherJob?.cancel()
            crossfadeWatcherJob = null
        }
    }

    private fun updateCrossfadeVolume() {
        if (!crossfadeEnabled || crossfadeDurationMs <= 0L || !playerSettings.gaplessEnabled || !player.isPlaying || (playbackDelayController.hasDelay && crossfadeAtBoundary)) return
        val duration = player.duration
        if (duration <= 0L || duration == C.TIME_UNSET || !player.hasNextMediaItem()) return
        val remaining = duration - player.currentPosition
        if (remaining in 1L..crossfadeDurationMs) {
            val curve = CrossfadeCurve.fromId(playerSettings.crossfadeCurve)
            crossfadeGain = curve.fadeOutGain(remaining.toFloat() / crossfadeDurationMs.toFloat())
            applyMasterVolume()
        }
    }

    private fun startFadeIn() {
        crossfadeJob?.cancel()
        if (!crossfadeEnabled || crossfadeDurationMs <= 0L || !playerSettings.gaplessEnabled) {
            crossfadeAtBoundary = false
            crossfadeGain = 1f
            applyMasterVolume()
            return
        }
        val duration = crossfadeDurationMs
        val curve = CrossfadeCurve.fromId(playerSettings.crossfadeCurve)
        crossfadeJob = scope.launch {
            val startedAt = System.currentTimeMillis()
            while (isActive && !isReleased && player.isPlaying) {
                val progress = ((System.currentTimeMillis() - startedAt).toFloat() / duration).coerceIn(0f, 1f)
                crossfadeGain = curve.fadeInGain(progress)
                applyMasterVolume()
                if (progress >= 1f) break
                delay(40L)
            }
            if (!isReleased) {
                crossfadeGain = 1f
                applyMasterVolume()
                crossfadeAtBoundary = false
            }
        }
    }

    fun setAbLoop(startMs: Long?, endMs: Long?, enabled: Boolean) {
        if (isReleased) return
        abLoopState = AbLoopState(startMs = startMs, endMs = endMs, enabled = enabled)
        syncAbLoopWatcher()
        publish()
    }

    fun clearAbLoop() {
        setAbLoop(null, null, false)
    }

    fun setSleepFadeVolume(multiplier: Float) {
        if (isReleased) return
        sleepFadeMultiplier = multiplier.coerceIn(0f, 1f)
        applyMasterVolume()
    }

    private fun syncAbLoopWatcher() {
        val shouldWatch = !isReleased && abLoopState.enabled && abLoopState.startMs != null && abLoopState.endMs != null && player.isPlaying
        if (shouldWatch) {
            if (abLoopWatcherJob?.isActive == true) return
            abLoopWatcherJob = scope.launch {
                while (isActive && !isReleased && abLoopState.enabled && player.isPlaying) {
                    val pos = player.currentPosition
                    if (abLoopState.shouldWrap(pos)) {
                        player.seekTo(abLoopState.startMs ?: 0L)
                    }
                    delay(80L)
                }
            }
        } else {
            abLoopWatcherJob?.cancel()
            abLoopWatcherJob = null
        }
    }

    fun cancelDelay(publishState: Boolean = true) {
        if (isReleased) return
        playbackDelayController.cancelDelay()
        delayedAdvancePending = false
        crossfadeAtBoundary = false
        crossfadeJob?.cancel()
        crossfadeJob = null
        crossfadeGain = 1f
        applyMasterVolume()
        if (publishState) publish()
    }

    fun triggerDelay() {
        if (isReleased) return
        if (playbackDelayController.hasDelay) {
            delayedAdvancePending = true
            crossfadeAtBoundary = true
            crossfadeJob?.cancel()
            crossfadeJob = null
            crossfadeGain = 1f
            applyMasterVolume()
            player.pause()
            playbackDelayController.startDelay()
        } else {
            next()
        }
    }

    fun setBand(index: Int, gain: Float) { if (!isReleased) audioEffectsController.setBand(index, gain) }
    fun setBass(level: Float) { if (!isReleased) audioEffectsController.setBass(level) }
    fun setVirtualizer(level: Float) { if (!isReleased) audioEffectsController.setVirtualizer(level) }
    fun applyPreset(p: EqualizerPresetEntity) { if (!isReleased) audioEffectsController.applyPreset(p) }
    fun getBandGains(): FloatArray = if (!isReleased) audioEffectsController.getBandGains() else FloatArray(AudioEffectsController.NUM_BANDS)
    fun getBass(): Float = if (!isReleased) audioEffectsController.getBass() else 0f
    fun getVirtualizer(): Float = if (!isReleased) audioEffectsController.getVirtualizer() else 0f

    private suspend fun recordPlay(id: String) {
        if (isReleased) return
        val song = withContext(Dispatchers.IO) {
            if (isReleased) return@withContext null
            dao.getSongById(id)
        } ?: return
        if (isReleased) return
        withContext(Dispatchers.IO) {
            if (!isReleased) {
                dao.updateSong(song.copy(playCount = song.playCount + 1, lastPlayedTimestamp = System.currentTimeMillis()))
            }
        }
    }

    private fun buildShuffleOrder(queue: List<SongEntity>, currentId: String?): ShuffleOrder {
        if (queue.isEmpty() || queue.size != player.mediaItemCount) {
            return ShuffleOrder.DefaultShuffleOrder(player.mediaItemCount, System.nanoTime())
        }
        val indices = ShuffleCalculator.calculateOrder(queue, currentId, shuffleMode, shuffleType)
        return ShuffleOrder.DefaultShuffleOrder(indices, System.nanoTime())
    }

    private fun indexOf(id: String?) = if (id == null) -1 else (0 until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).mediaId == id } ?: -1
    private fun currentQueue(): List<SongEntity> {
        val byId = baseQueue.associateBy { it.id }
        return (0 until player.mediaItemCount).mapNotNull { i ->
            val mediaId = player.getMediaItemAt(i).mediaId
            byId[mediaId] ?: _state.value.queue.find { it.id == mediaId }
        }
    }

    private fun applyRepeatMode() {
        player.repeatMode = when {
            repeatMode == RepeatMode.ONE -> Player.REPEAT_MODE_ONE
            repeatMode == RepeatMode.ALL && !playbackDelayController.hasDelay -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        player.pauseAtEndOfMediaItems = repeatMode == RepeatMode.SINGLE
    }

    private fun updateCurrentMetadata() {
        val i = player.currentMediaItemIndex
        val song = _state.value.currentSong ?: baseQueue.find { it.id == player.currentMediaItem?.mediaId } ?: return
        if (i in 0 until player.mediaItemCount) player.replaceMediaItem(i, mediaItem(song))
    }

    private fun mediaItem(song: SongEntity) = MediaItem.Builder().setMediaId(song.id).setUri(Uri.parse(song.filePath)).setMediaMetadata(
        MediaMetadata.Builder().setTitle(song.displayTitle).setArtist(song.displayArtist).setAlbumTitle(song.displayAlbum).setArtworkUri(song.albumArtUri?.let(Uri::parse))
            .setExtras(Bundle().apply {
                putBoolean(SHUFFLE_ENABLED, shuffleEnabled)
                putInt(SHUFFLE_MODE, shuffleMode.ordinal)
                putInt(SHUFFLE_TYPE, shuffleType.ordinal)
                putInt(REPEAT_MODE, repeatMode.ordinal)
            }).build()
    ).build()

    private fun capturePersistedSnapshot(): PersistedPlaybackState {
        val queueIds = if (player.mediaItemCount > 0) {
            (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
        } else {
            baseQueue.map { it.id }
        }
        val currentId = player.currentMediaItem?.mediaId
        val currentIndex = player.currentMediaItemIndex.takeIf { it in queueIds.indices }
            ?: if (currentId != null) queueIds.indexOf(currentId) else -1
        return PersistedPlaybackState(
            currentSongId = currentId,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            isPlaying = player.isPlaying,
            shuffleEnabled = shuffleEnabled,
            shuffleMode = shuffleMode,
            repeatMode = repeatMode,
            queueIds = queueIds,
            shuffleType = shuffleType,
            preShuffleAllQueueIds = preShuffleAllQueue,
            currentIndex = currentIndex
        )
    }

    private fun markExplicitQueueCommand(reason: String) {
        val wasRestoring = isRestoring.get() && !restorationFinished.get()
        hasExplicitQueueCommand.set(true)
        isRestoring.set(false)
        restorationFinished.set(true)
        pendingShuffleOverride?.let { (en, mode, type) ->
            shuffleEnabled = en
            shuffleMode = mode
            shuffleType = type
            pendingShuffleOverride = null
            player.setShuffleModeEnabled(en)
            Log.d(DIAG_TAG, "[B] Applied pending shuffle override before explicit queue command ($reason): $en/$mode/$type")
        }
        pendingRepeatOverride?.let { mode ->
            repeatMode = mode
            pendingRepeatOverride = null
            applyRepeatMode()
            Log.d(DIAG_TAG, "[B] Applied pending repeat override before explicit queue command ($reason): $mode")
        }
        if (wasRestoring) {
            Log.w(DIAG_TAG, "[B] Restore cancelled by explicit queue command: $reason")
        }
    }

    /** Synchronously flushes the current playback snapshot for task removal / service shutdown. */
    internal fun persistStateNow(allowEmpty: Boolean = false, reason: String = "persistStateNow") {
        if (isReleased || isRestoring.get()) {
            Log.d(DIAG_TAG, "[E] Skipped $reason (isReleased=$isReleased isRestoring=${isRestoring.get()})")
            return
        }
        val snapshot = capturePersistedSnapshot()
        if (snapshot.queueIds.isEmpty() && snapshot.currentSongId.isNullOrEmpty() && !allowEmpty && !queueExplicitlyCleared.get()) {
            Log.w(DIAG_TAG, "[E] Blocked accidental empty persist during $reason")
            return
        }
        persistenceRevision.incrementAndGet()
        persistence.save(snapshot)
    }

    private fun savePlaybackState(reason: String = "unspecified", allowEmpty: Boolean = false) {
        if (isReleased || isRestoring.get()) {
            Log.d(DIAG_TAG, "[E] Skipped async save ($reason) (isReleased=$isReleased isRestoring=${isRestoring.get()})")
            return
        }
        val snapshot = capturePersistedSnapshot()
        if (snapshot.queueIds.isEmpty() && snapshot.currentSongId.isNullOrEmpty() && !allowEmpty && !queueExplicitlyCleared.get()) {
            Log.w(DIAG_TAG, "[E] Blocked accidental empty async save ($reason)")
            return
        }
        val revision = persistenceRevision.incrementAndGet()
        scope.launch(Dispatchers.IO) {
            if (isReleased || revision != persistenceRevision.get()) return@launch
            persistence.save(snapshot)
        }
    }

    private suspend fun savePlaybackStateAndAwait(reason: String = "unspecified", allowEmpty: Boolean = false) {
        if (isReleased || isRestoring.get()) {
            Log.d(DIAG_TAG, "[E] Skipped awaited save ($reason) (isReleased=$isReleased isRestoring=${isRestoring.get()})")
            return
        }
        val snapshot = capturePersistedSnapshot()
        if (snapshot.queueIds.isEmpty() && snapshot.currentSongId.isNullOrEmpty() && !allowEmpty && !queueExplicitlyCleared.get()) {
            Log.w(DIAG_TAG, "[E] Blocked accidental empty awaited save ($reason)")
            return
        }
        val revision = persistenceRevision.incrementAndGet()
        withContext(Dispatchers.IO) {
            if (isReleased || revision != persistenceRevision.get()) return@withContext
            persistence.save(snapshot)
        }
    }

    private fun restorePlaybackState() {
        Log.d(DIAG_TAG, "[B] restorePlaybackState start")
        scope.launch {
            var restoredNonEmpty = false
            var cancelledByQueueCommand = false
            var shouldResave = false
            try {
                if (isReleased || hasExplicitQueueCommand.get()) {
                    cancelledByQueueCommand = hasExplicitQueueCommand.get()
                    Log.w(DIAG_TAG, "[B] restorePlaybackState aborted before load (isReleased=$isReleased hasExplicitQueueCommand=$cancelledByQueueCommand)")
                    return@launch
                }
                val persisted = withContext(Dispatchers.IO) {
                    if (isReleased || hasExplicitQueueCommand.get()) return@withContext null
                    persistence.load()
                }
                if (persisted == null) {
                    if (hasExplicitQueueCommand.get()) {
                        cancelledByQueueCommand = true
                        Log.w(DIAG_TAG, "[B] restorePlaybackState aborted after load (explicit queue command)")
                    } else {
                        Log.d(DIAG_TAG, "[B] restorePlaybackState complete: no persisted state")
                    }
                    return@launch
                }
                if (isReleased || hasExplicitQueueCommand.get()) {
                    cancelledByQueueCommand = hasExplicitQueueCommand.get()
                    Log.w(DIAG_TAG, "[B] restorePlaybackState aborted after load (isReleased=$isReleased hasExplicitQueueCommand=$cancelledByQueueCommand)")
                    return@launch
                }
                val rememberPosition = runCatching {
                    PlayerSettingsStore.current(context).rememberPosition
                }.getOrDefault(true)
                if (isReleased || hasExplicitQueueCommand.get()) {
                    cancelledByQueueCommand = hasExplicitQueueCommand.get()
                    Log.w(DIAG_TAG, "[B] restorePlaybackState aborted after settings read (isReleased=$isReleased hasExplicitQueueCommand=$cancelledByQueueCommand)")
                    return@launch
                }
                val currentSongId = persisted.currentSongId?.takeIf { it.isNotEmpty() }
                    ?: persisted.queueIds.firstOrNull()
                if (currentSongId == null) {
                    Log.d(DIAG_TAG, "[B] restorePlaybackState complete: empty persisted ids")
                    return@launch
                }
                val queueIds = persisted.queueIds.ifEmpty { listOf(currentSongId) }
                val songs = withContext(Dispatchers.IO) {
                    if (isReleased || hasExplicitQueueCommand.get()) return@withContext emptyList()
                    loadSongsByIdsChunked(dao, queueIds)
                }
                if (isReleased || hasExplicitQueueCommand.get()) {
                    cancelledByQueueCommand = hasExplicitQueueCommand.get()
                    Log.w(DIAG_TAG, "[B] restorePlaybackState aborted after Room query (isReleased=$isReleased hasExplicitQueueCommand=$cancelledByQueueCommand)")
                    return@launch
                }
                if (songs.isEmpty()) {
                    Log.w(DIAG_TAG, "[D] Persisted queue had ${queueIds.size} IDs (currentId=$currentSongId) but Room resolved 0 songs; preserving persisted snapshot")
                    return@launch
                }
                if (songs.size != queueIds.size) {
                    Log.w(DIAG_TAG, "[D] Partial Room resolution during restore: resolved=${songs.size}/${queueIds.size}")
                    shouldResave = true
                }
                baseQueue = songs
                val shuffleOverride = pendingShuffleOverride
                pendingShuffleOverride = null
                val repeatOverride = pendingRepeatOverride
                pendingRepeatOverride = null

                shuffleEnabled = shuffleOverride?.first ?: persisted.shuffleEnabled
                shuffleMode = shuffleOverride?.second ?: persisted.shuffleMode
                shuffleType = shuffleOverride?.third ?: persisted.shuffleType
                repeatMode = repeatOverride ?: persisted.repeatMode
                preShuffleAllQueue = persisted.preShuffleAllQueueIds
                if (shuffleOverride != null || repeatOverride != null) {
                    shouldResave = true
                    Log.d(DIAG_TAG, "[B] Applied deferred startup overrides: shuffle=$shuffleOverride repeat=$repeatOverride")
                }

                val matchedIndex = when {
                    persisted.currentIndex in songs.indices && songs[persisted.currentIndex].id == currentSongId ->
                        persisted.currentIndex
                    else -> songs.indexOfFirst { it.id == currentSongId }
                }
                if (matchedIndex < 0) shouldResave = true
                val currentIndex = if (matchedIndex >= 0) matchedIndex else 0
                val restoredPositionMs = if (matchedIndex >= 0 && rememberPosition) persisted.positionMs else 0L
                val actualCurrentId = songs[currentIndex].id
                preparing = false
                publishSuppressed = true
                try {
                    player.setMediaItems(songs.map(::mediaItem), currentIndex, restoredPositionMs)
                    if (shuffleEnabled) {
                        player.setShuffleOrder(buildShuffleOrder(songs, actualCurrentId))
                    } else {
                        player.setShuffleOrder(ShuffleOrder.UnshuffledShuffleOrder(songs.size))
                    }
                    player.setShuffleModeEnabled(shuffleEnabled)
                    applyRepeatMode()
                    player.playWhenReady = false
                    player.pause()
                } finally {
                    publishSuppressed = false
                }
                restoredNonEmpty = true
                Log.d(
                    DIAG_TAG,
                    "[B] restorePlaybackState restored queueCount=${songs.size} currentId=$actualCurrentId idx=$currentIndex posMs=$restoredPositionMs shuffle=$shuffleEnabled/$shuffleMode/$shuffleType repeat=$repeatMode"
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(DIAG_TAG, "[D] restorePlaybackState failed: ${t.javaClass.simpleName}: ${t.message}", t)
            } finally {
                if (!cancelledByQueueCommand && !hasExplicitQueueCommand.get()) {
                    pendingShuffleOverride?.let { (en, mode, type) ->
                        shuffleEnabled = en
                        shuffleMode = mode
                        shuffleType = type
                        pendingShuffleOverride = null
                        player.setShuffleModeEnabled(en)
                        Log.d(DIAG_TAG, "[B] Applied deferred startup shuffle override on empty/fallback restore: $en/$mode/$type")
                    }
                    pendingRepeatOverride?.let { mode ->
                        repeatMode = mode
                        pendingRepeatOverride = null
                        applyRepeatMode()
                        Log.d(DIAG_TAG, "[B] Applied deferred startup repeat override on empty/fallback restore: $mode")
                    }
                } else {
                    pendingShuffleOverride = null
                    pendingRepeatOverride = null
                }
                restorationFinished.set(true)
                isRestoring.set(false)
                if (!isReleased && !cancelledByQueueCommand && !hasExplicitQueueCommand.get()) {
                    if (restoredNonEmpty) {
                        publish(baseQueue)
                        if (shouldResave) savePlaybackState("restoreCleanup")
                    } else {
                        publish()
                    }
                }
            }
        }
    }

    private var nextRevision = 1L
    private var lastPublishedRevision = 0L

    private data class PlaybackSnapshot(
        val revision: Long,
        val currentSong: SongEntity?,
        val currentSongId: String?,
        val isPlaying: Boolean,
        val positionMs: Long,
        val durationMs: Long,
        val bufferedPositionMs: Long,
        val beatEnergy: Float,
        val isPreparing: Boolean,
        val autoNextCountdownSeconds: Int?,
        val shuffleEnabled: Boolean,
        val shuffleMode: ShuffleMode,
        val shuffleType: ShuffleType,
        val repeatMode: RepeatMode,
        val queue: List<SongEntity>,
        val audioSessionId: Int
    )

    private fun publish(queueOverride: List<SongEntity>? = null) {
        if (isReleased || publishSuppressed) return
        val q = queueOverride ?: currentQueue()
        val revision = nextRevision++
        if (revision < lastPublishedRevision) return
        val currentId = player.currentMediaItem?.mediaId
        val currentSong = if (currentId == null) {
            null
        } else {
            q.find { it.id == currentId }
                ?: baseQueue.find { it.id == currentId }
                ?: _state.value.currentSong?.takeIf { it.id == currentId }
        }
        val currentBeatEnergy = audioEffectsController.beatEnergy.value
        val isPlaying = player.isPlaying
        val positionMs = player.currentPosition.coerceAtLeast(0)
        val durationMs = player.duration
            .takeIf { it != androidx.media3.common.C.TIME_UNSET && it >= 0 }
            ?: currentSong?.duration?.coerceAtLeast(0L)
            ?: 0L
        val bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0)
        val isPreparing = preparing
        val countdownSeconds = playbackDelayController.countdown.value
        val currentShuffleEnabled = shuffleEnabled
        val currentShuffleMode = shuffleMode
        val currentShuffleType = shuffleType
        val currentRepeatMode = repeatMode

        val snapshot = PlaybackSnapshot(
            revision = revision,
            currentSong = currentSong,
            currentSongId = currentId,
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            bufferedPositionMs = bufferedPositionMs,
            beatEnergy = currentBeatEnergy,
            isPreparing = isPreparing,
            autoNextCountdownSeconds = countdownSeconds,
            shuffleEnabled = currentShuffleEnabled,
            shuffleMode = currentShuffleMode,
            shuffleType = currentShuffleType,
            repeatMode = currentRepeatMode,
            queue = q,
            audioSessionId = player.audioSessionId
        )

        lastPublishedRevision = snapshot.revision
        _state.value = _state.value.copy(
            currentSong = snapshot.currentSong,
            isPlaying = snapshot.isPlaying,
            positionMs = snapshot.positionMs,
            durationMs = snapshot.durationMs,
            bufferedPositionMs = snapshot.bufferedPositionMs,
            beatEnergy = snapshot.beatEnergy,
            isPreparing = snapshot.isPreparing,
            autoNextCountdownSeconds = snapshot.autoNextCountdownSeconds,
            shuffleEnabled = snapshot.shuffleEnabled,
            shuffleMode = snapshot.shuffleMode,
            shuffleType = snapshot.shuffleType,
            repeatMode = snapshot.repeatMode,
            queue = snapshot.queue,
            audioSessionId = snapshot.audioSessionId,
            loopStartMs = abLoopState.startMs,
            loopEndMs = abLoopState.endMs,
            loopEnabled = abLoopState.enabled,
            stereoBalance = playerSettings.stereoBalance
        )
        val bundle = buildStateBundle(snapshot)
        if (!isReleased) {
            mediaSession.broadcastCustomCommand(SessionCommand("STATE_CHANGED", Bundle.EMPTY), bundle)
        }
    }

    private fun buildStateBundle(snapshot: PlaybackSnapshot): Bundle = Bundle().apply {
        putLong("state_revision", snapshot.revision)
        putString("current_song_id", snapshot.currentSongId)
        putBoolean("is_playing", snapshot.isPlaying)
        putLong("position_ms", snapshot.positionMs)
        putLong("duration_ms", snapshot.durationMs)
        putLong("buffered_position_ms", snapshot.bufferedPositionMs)
        putFloat("beat_energy", snapshot.beatEnergy)
        putBoolean("is_preparing", snapshot.isPreparing)
        putInt("auto_next_countdown", snapshot.autoNextCountdownSeconds ?: -1)
        putBoolean(SHUFFLE_ENABLED, snapshot.shuffleEnabled)
        putInt(SHUFFLE_MODE, snapshot.shuffleMode.ordinal)
        putInt(SHUFFLE_TYPE, snapshot.shuffleType.ordinal)
        putInt(REPEAT_MODE, snapshot.repeatMode.ordinal)
        putStringArrayList("queue_ids", ArrayList(snapshot.queue.map { it.id }))
        putInt("audio_session_id", snapshot.audioSessionId)
        putLong(LOOP_START_MS, abLoopState.startMs ?: -1L)
        putLong(LOOP_END_MS, abLoopState.endMs ?: -1L)
        putBoolean(LOOP_ENABLED, abLoopState.enabled)
        putBoolean(RESTORE_COMPLETE, restorationFinished.get())
        putBoolean(EXPLICITLY_EMPTY, queueExplicitlyCleared.get())
    }

    private fun buildCurrentStateBundle(): Bundle {
        val currentState = _state.value
        val snapshot = PlaybackSnapshot(
            revision = lastPublishedRevision,
            currentSong = currentState.currentSong,
            currentSongId = player.currentMediaItem?.mediaId ?: currentState.currentSong?.id,
            isPlaying = player.isPlaying,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = player.duration
                .takeIf { it != androidx.media3.common.C.TIME_UNSET && it >= 0 }
                ?: currentState.durationMs,
            bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
            beatEnergy = audioEffectsController.beatEnergy.value,
            isPreparing = preparing,
            autoNextCountdownSeconds = playbackDelayController.countdown.value,
            shuffleEnabled = shuffleEnabled,
            shuffleMode = shuffleMode,
            shuffleType = shuffleType,
            repeatMode = repeatMode,
            queue = currentState.queue,
            audioSessionId = player.audioSessionId
        )
        return buildStateBundle(snapshot)
    }

    internal fun handleCustomCommand(command: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
        val result = SettableFuture.create<SessionResult>()
        if (isReleased) {
            result.set(SessionResult(SessionError.ERROR_SESSION_DISCONNECTED))
            return result
        }
        scope.launch {
            try {
                commandMutex.withLock {
                    if (isReleased) {
                        result.set(SessionResult(SessionError.ERROR_SESSION_DISCONNECTED))
                        return@launch
                    }
                    when (command.customAction) {
                        SET_QUEUE -> setQueue(
                            ids = args.getStringArrayList(SONG_IDS).orEmpty(),
                            startIndex = args.getInt(START_INDEX),
                            playImmediately = args.getBoolean(PLAY, true),
                            shuffleOverride = if (args.containsKey(SHUFFLE_ENABLED)) args.getBoolean(SHUFFLE_ENABLED) else null,
                            shuffleTypeOverride = if (args.containsKey(SHUFFLE_TYPE)) {
                                ShuffleType.entries.getOrNull(args.getInt(SHUFFLE_TYPE))
                            } else {
                                null
                            }
                        )
                        PLAY_SONG -> playSong(args.getString(SONG_ID) ?: return@withLock)
                        SET_SHUFFLE -> setShuffle(
                            enabled = args.getBoolean(ENABLED),
                            mode = ShuffleMode.entries.getOrElse(args.getInt(MODE)) { shuffleMode },
                            type = ShuffleType.entries.getOrElse(args.getInt(SHUFFLE_TYPE, shuffleType.ordinal)) { shuffleType },
                            suppliedOrder = args.getIntArray(SHUFFLE_ORDER)
                        )
                        SET_REPEAT -> setRepeatMode(RepeatMode.entries.getOrElse(args.getInt(MODE, repeatMode.ordinal)) { repeatMode })
                        ADD_TO_QUEUE -> addToQueue(args.getString(SONG_ID) ?: return@withLock)
                        PLAY_NEXT -> playNext(args.getString(SONG_ID) ?: return@withLock)
                        REMOVE_FROM_QUEUE -> removeFromQueue(args.getString(SONG_ID) ?: return@withLock)
                        MOVE_IN_QUEUE -> moveInQueue(args.getInt(FROM_INDEX), args.getInt(TO_INDEX))
                        END_SESSION -> endPlaybackSession()
                        UPDATE_SONG -> updateSong(args.getString(SONG_ID) ?: return@withLock)
                        TOGGLE_FAVORITE -> toggleFavorite()
                        EQ_BAND -> setBand(args.getInt(BAND), args.getFloat(VALUE))
                        BASS -> setBass(args.getFloat(VALUE))
                        VIRTUALIZER -> setVirtualizer(args.getFloat(VALUE))
                        SET_DELAY -> setDelay(args.getInt(DELAY_SECONDS))
                        CANCEL_DELAY -> cancelDelay()
                        TRIGGER_DELAY -> triggerDelay()
                        NEXT -> next()
                        PREVIOUS -> previous()
                        SET_CROSSFADE_ENABLED -> setCrossfadeEnabled(args.getBoolean(CROSSFADE_ENABLED))
                        SET_CROSSFADE_DURATION -> setCrossfadeDuration(args.getInt(CROSSFADE_DURATION_SECONDS))
                        SET_AB_LOOP -> setAbLoop(
                            startMs = args.getLong(LOOP_START_MS, -1L).takeIf { it >= 0L },
                            endMs = args.getLong(LOOP_END_MS, -1L).takeIf { it >= 0L },
                            enabled = args.getBoolean(LOOP_ENABLED, false)
                        )
                        CLEAR_AB_LOOP -> clearAbLoop()
                        SET_SLEEP_FADE_VOLUME -> setSleepFadeVolume(args.getFloat(SLEEP_FADE_VOLUME, 1f))
                        PRESET -> args.getBundle(PRESET_DATA)?.let { p -> applyPreset(EqualizerPresetEntity(p.getString("name", "Custom"), p.getBoolean("isCustom"), p.getFloat("band60Hz"), p.getFloat("band230Hz"), p.getFloat("band910Hz"), p.getFloat("band4kHz"), p.getFloat("band14kHz"), p.getFloat("bassBoost"), p.getFloat("virtualizer"))) }
                    }
                    if (isReleased) {
                        result.set(SessionResult(SessionError.ERROR_SESSION_DISCONNECTED))
                    } else {
                        result.set(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                }
            } catch (t: Throwable) {
                if (isReleased || t is kotlinx.coroutines.CancellationException) {
                    result.set(SessionResult(SessionError.ERROR_SESSION_DISCONNECTED))
                } else {
                    result.setException(t)
                }
            }
        }
        return result
    }

    private inner class SessionCallback : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(SET_QUEUE, Bundle.EMPTY)).add(SessionCommand(PLAY_SONG, Bundle.EMPTY)).add(SessionCommand(SET_SHUFFLE, Bundle.EMPTY))
                .add(SessionCommand(SET_REPEAT, Bundle.EMPTY))
                .add(SessionCommand(ADD_TO_QUEUE, Bundle.EMPTY)).add(SessionCommand(PLAY_NEXT, Bundle.EMPTY)).add(SessionCommand(UPDATE_SONG, Bundle.EMPTY))
                .add(SessionCommand(TOGGLE_FAVORITE, Bundle.EMPTY)).add(SessionCommand(EQ_BAND, Bundle.EMPTY)).add(SessionCommand(BASS, Bundle.EMPTY))
                .add(SessionCommand(VIRTUALIZER, Bundle.EMPTY)).add(SessionCommand(PRESET, Bundle.EMPTY)).add(SessionCommand(SET_DELAY, Bundle.EMPTY))
                .add(SessionCommand(CANCEL_DELAY, Bundle.EMPTY)).add(SessionCommand(TRIGGER_DELAY, Bundle.EMPTY)).add(SessionCommand(SET_CROSSFADE_ENABLED, Bundle.EMPTY)).add(SessionCommand(SET_CROSSFADE_DURATION, Bundle.EMPTY)).add(SessionCommand(SET_AB_LOOP, Bundle.EMPTY)).add(SessionCommand(CLEAR_AB_LOOP, Bundle.EMPTY)).add(SessionCommand(SET_SLEEP_FADE_VOLUME, Bundle.EMPTY)).add(SessionCommand(NEXT, Bundle.EMPTY)).add(SessionCommand(PREVIOUS, Bundle.EMPTY)).add(SessionCommand(REMOVE_FROM_QUEUE, Bundle.EMPTY)).add(SessionCommand(MOVE_IN_QUEUE, Bundle.EMPTY)).add(SessionCommand(END_SESSION, Bundle.EMPTY)).build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session).setAvailableSessionCommands(commands).build()
        }

        override fun onPostConnect(session: MediaSession, controller: MediaSession.ControllerInfo) {
            if (isReleased) return
            val bundle = buildCurrentStateBundle()
            Log.d(
                DIAG_TAG,
                "[C] onPostConnect pushing snapshot to ${controller.packageName}: rev=${bundle.getLong("state_revision")} restoreComplete=${bundle.getBoolean(RESTORE_COMPLETE)} queueCount=${bundle.getStringArrayList("queue_ids")?.size ?: 0}"
            )
            session.sendCustomCommand(controller, SessionCommand("STATE_CHANGED", Bundle.EMPTY), bundle)
        }

        override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, command: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
            return handleCustomCommand(command, args)
        }
    }

    fun release() {
        if (!_isReleased.compareAndSet(false, true)) return
        runCatching { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback) }
        abLoopWatcherJob?.cancel()
        abLoopWatcherJob = null
        crossfadeWatcherJob?.cancel()
        crossfadeWatcherJob = null
        crossfadeJob?.cancel()
        crossfadeJob = null
        player.removeListener(playerListener)
        playbackDelayController.release()
        audioEffectsController.release()
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        mediaSession.release()
        player.release()
        scope.cancel()
    }
}
