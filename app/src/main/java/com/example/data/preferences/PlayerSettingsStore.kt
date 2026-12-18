package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.IOException

/**
 * Engine-level player preferences. Lives in its own DataStore file so it never collides
 * with the existing `oni_settings` store (which already has two delegates).
 * Read by the service-owned PlaybackController and by the settings UI.
 */
private val Context.oniPlayerPrefsStore: DataStore<Preferences> by preferencesDataStore(name = "oni_player_prefs")

data class PlayerSettings(
    val playbackSpeed: Float = 1f,
    val playbackPitch: Float = 1f,
    val pitchLock: Boolean = false,
    val skipSilence: Boolean = false,
    val handleAudioFocus: Boolean = true,
    val pauseOnDisconnect: Boolean = true,
    val rewindOnPrevious: Boolean = true,
    val rememberPosition: Boolean = true,
    val loudnessBoostDb: Float = 0f,
    val keepScreenOn: Boolean = false,
    val startTab: Int = 1,
    val showSettingsHelpIcons: Boolean = false,
    // Pro playback & audio controls
    val gaplessEnabled: Boolean = true,
    val crossfadeCurve: Int = 1, // 0=Linear, 1=Equal Power, 2=Slow Fade, 3=Fast Cut
    val stereoBalance: Float = 0f, // -1f (Left) .. 0f (Center) .. 1f (Right)
    val replayGainMode: Int = 0, // 0=Off, 1=Track, 2=Album
    val bluetoothAutoResume: Boolean = false,
    val sleepFadeOutSeconds: Int = 30,
    // Interaction & gesture customization
    val doubleTapSeekSeconds: Int = 10,
    val swipeUpQueueEnabled: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    // Library scan filters & defaults
    val minScanDurationSeconds: Int = 0,
    val excludedFolders: String = "",
    val libraryDefaultSort: Int = 0,
    // Lyrics tool defaults
    val lyricsGlobalOffsetMs: Int = 0,
    val lyricsSmoothScroll: Boolean = true,
    val lyricsCardStyle: Int = 0, // 0=Artwork Blur, 1=Minimal, 2=AMOLED
    // Per-output EQ preset names
    val eqPresetSpeaker: String = "",
    val eqPresetWired: String = "",
    val eqPresetBluetooth: String = ""
)

object PlayerSettingsStore {
    val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
    val PLAYBACK_PITCH = floatPreferencesKey("playback_pitch")
    val PITCH_LOCK = booleanPreferencesKey("pitch_lock")
    val SKIP_SILENCE = booleanPreferencesKey("skip_silence")
    val HANDLE_AUDIO_FOCUS = booleanPreferencesKey("handle_audio_focus")
    val PAUSE_ON_DISCONNECT = booleanPreferencesKey("pause_on_disconnect")
    val REWIND_ON_PREVIOUS = booleanPreferencesKey("rewind_on_previous")
    val REMEMBER_POSITION = booleanPreferencesKey("remember_position")
    val LOUDNESS_BOOST_DB = floatPreferencesKey("loudness_boost_db")
    val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    val START_TAB = intPreferencesKey("start_tab")
    val SHOW_SETTINGS_HELP_ICONS = booleanPreferencesKey("show_settings_help_icons")

    val GAPLESS_ENABLED = booleanPreferencesKey("gapless_enabled")
    val CROSSFADE_CURVE = intPreferencesKey("crossfade_curve")
    val STEREO_BALANCE = floatPreferencesKey("stereo_balance")
    val REPLAY_GAIN_MODE = intPreferencesKey("replay_gain_mode")
    val BLUETOOTH_AUTO_RESUME = booleanPreferencesKey("bluetooth_auto_resume")
    val SLEEP_FADE_OUT_SECONDS = intPreferencesKey("sleep_fade_out_seconds")
    val DOUBLE_TAP_SEEK_SECONDS = intPreferencesKey("double_tap_seek_seconds")
    val SWIPE_UP_QUEUE_ENABLED = booleanPreferencesKey("swipe_up_queue_enabled")
    val HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
    val MIN_SCAN_DURATION_SECONDS = intPreferencesKey("min_scan_duration_seconds")
    val EXCLUDED_FOLDERS = stringPreferencesKey("excluded_folders")
    val LIBRARY_DEFAULT_SORT = intPreferencesKey("library_default_sort")
    val LYRICS_GLOBAL_OFFSET_MS = intPreferencesKey("lyrics_global_offset_ms")
    val LYRICS_SMOOTH_SCROLL = booleanPreferencesKey("lyrics_smooth_scroll")
    val LYRICS_CARD_STYLE = intPreferencesKey("lyrics_card_style")
    val EQ_PRESET_SPEAKER = stringPreferencesKey("eq_preset_speaker")
    val EQ_PRESET_WIRED = stringPreferencesKey("eq_preset_wired")
    val EQ_PRESET_BLUETOOTH = stringPreferencesKey("eq_preset_bluetooth")

    private val floatKeys = listOf(PLAYBACK_SPEED, PLAYBACK_PITCH, LOUDNESS_BOOST_DB, STEREO_BALANCE)
    private val booleanKeys = listOf(
        PITCH_LOCK, SKIP_SILENCE, HANDLE_AUDIO_FOCUS, PAUSE_ON_DISCONNECT, REWIND_ON_PREVIOUS,
        REMEMBER_POSITION, KEEP_SCREEN_ON, SHOW_SETTINGS_HELP_ICONS,
        GAPLESS_ENABLED, BLUETOOTH_AUTO_RESUME, SWIPE_UP_QUEUE_ENABLED,
        HAPTIC_FEEDBACK_ENABLED, LYRICS_SMOOTH_SCROLL
    )
    private val intKeys = listOf(
        START_TAB, CROSSFADE_CURVE, REPLAY_GAIN_MODE, SLEEP_FADE_OUT_SECONDS,
        DOUBLE_TAP_SEEK_SECONDS, MIN_SCAN_DURATION_SECONDS, LIBRARY_DEFAULT_SORT,
        LYRICS_GLOBAL_OFFSET_MS, LYRICS_CARD_STYLE
    )
    private val stringKeys = listOf(EXCLUDED_FOLDERS, EQ_PRESET_SPEAKER, EQ_PRESET_WIRED, EQ_PRESET_BLUETOOTH)

    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun store(context: Context): DataStore<Preferences> = context.applicationContext.oniPlayerPrefsStore

    fun settings(context: Context): Flow<PlayerSettings> = store(context).data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toSettings() }
        .distinctUntilChanged()

    suspend fun current(context: Context): PlayerSettings = settings(context).first()

    /** Fire-and-forget write that survives the calling screen leaving composition. */
    fun <T> update(context: Context, key: Preferences.Key<T>, value: T) {
        val app = context.applicationContext
        writeScope.launch { runCatching { store(app).edit { it[key] = value } } }
    }

    fun resetSpeedAndPitch(context: Context) {
        val app = context.applicationContext
        writeScope.launch {
            runCatching {
                store(app).edit {
                    it.remove(PLAYBACK_SPEED)
                    it.remove(PLAYBACK_PITCH)
                }
            }
        }
    }

    suspend fun resetAll(context: Context) {
        store(context).edit { it.clear() }
    }

    suspend fun exportJson(context: Context): JSONObject {
        val prefs = store(context).data.first()
        val out = JSONObject()
        floatKeys.forEach { key -> prefs[key]?.let { out.put(key.name, it.toDouble()) } }
        booleanKeys.forEach { key -> prefs[key]?.let { out.put(key.name, it) } }
        intKeys.forEach { key -> prefs[key]?.let { out.put(key.name, it) } }
        stringKeys.forEach { key -> prefs[key]?.let { out.put(key.name, it) } }
        return out
    }

    suspend fun importJson(context: Context, source: JSONObject) {
        store(context).edit { prefs ->
            floatKeys.forEach { key -> if (source.has(key.name)) prefs[key] = source.getDouble(key.name).toFloat() }
            booleanKeys.forEach { key -> if (source.has(key.name)) prefs[key] = source.getBoolean(key.name) }
            intKeys.forEach { key -> if (source.has(key.name)) prefs[key] = source.getInt(key.name) }
            stringKeys.forEach { key -> if (source.has(key.name)) prefs[key] = source.getString(key.name) }
        }
    }

    private fun Preferences.toSettings(): PlayerSettings = PlayerSettings(
        playbackSpeed = (this[PLAYBACK_SPEED] ?: 1f).coerceIn(0.25f, 3f),
        playbackPitch = (this[PLAYBACK_PITCH] ?: 1f).coerceIn(0.25f, 3f),
        pitchLock = this[PITCH_LOCK] ?: false,
        skipSilence = this[SKIP_SILENCE] ?: false,
        handleAudioFocus = this[HANDLE_AUDIO_FOCUS] ?: true,
        pauseOnDisconnect = this[PAUSE_ON_DISCONNECT] ?: true,
        rewindOnPrevious = this[REWIND_ON_PREVIOUS] ?: true,
        rememberPosition = this[REMEMBER_POSITION] ?: true,
        loudnessBoostDb = (this[LOUDNESS_BOOST_DB] ?: 0f).coerceIn(0f, 15f),
        keepScreenOn = this[KEEP_SCREEN_ON] ?: false,
        startTab = (this[START_TAB] ?: 1).coerceIn(0, 2),
        showSettingsHelpIcons = this[SHOW_SETTINGS_HELP_ICONS] ?: false,
        gaplessEnabled = this[GAPLESS_ENABLED] ?: true,
        crossfadeCurve = (this[CROSSFADE_CURVE] ?: 1).coerceIn(0, 3),
        stereoBalance = (this[STEREO_BALANCE] ?: 0f).coerceIn(-1f, 1f),
        replayGainMode = (this[REPLAY_GAIN_MODE] ?: 0).coerceIn(0, 2),
        bluetoothAutoResume = this[BLUETOOTH_AUTO_RESUME] ?: false,
        sleepFadeOutSeconds = (this[SLEEP_FADE_OUT_SECONDS] ?: 30).coerceIn(0, 120),
        doubleTapSeekSeconds = (this[DOUBLE_TAP_SEEK_SECONDS] ?: 10).coerceIn(5, 60),
        swipeUpQueueEnabled = this[SWIPE_UP_QUEUE_ENABLED] ?: true,
        hapticFeedbackEnabled = this[HAPTIC_FEEDBACK_ENABLED] ?: true,
        minScanDurationSeconds = (this[MIN_SCAN_DURATION_SECONDS] ?: 0).coerceIn(0, 300),
        excludedFolders = this[EXCLUDED_FOLDERS] ?: "",
        libraryDefaultSort = (this[LIBRARY_DEFAULT_SORT] ?: 0).coerceIn(0, 4),
        lyricsGlobalOffsetMs = (this[LYRICS_GLOBAL_OFFSET_MS] ?: 0).coerceIn(-10_000, 10_000),
        lyricsSmoothScroll = this[LYRICS_SMOOTH_SCROLL] ?: true,
        lyricsCardStyle = (this[LYRICS_CARD_STYLE] ?: 0).coerceIn(0, 2),
        eqPresetSpeaker = this[EQ_PRESET_SPEAKER] ?: "",
        eqPresetWired = this[EQ_PRESET_WIRED] ?: "",
        eqPresetBluetooth = this[EQ_PRESET_BLUETOOTH] ?: ""
    )
}
