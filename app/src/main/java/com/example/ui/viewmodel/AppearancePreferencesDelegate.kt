package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.data.preferences.oniSettingsDataStore
import com.example.ui.theme.OniTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Owns appearance/theme/player-visual preference flows, DataStore persistence,
 * JSON backup export/import, and reset logic extracted from [MusicPlayerViewModel].
 */
internal class AppearancePreferencesDelegate(
    private val application: Application,
    private val scope: CoroutineScope
) {
    private val _currentTheme = MutableStateFlow(OniTheme.HIGH_DENSITY)
    val currentTheme: StateFlow<OniTheme> = _currentTheme.asStateFlow()

    private val _selectedThemeOption = MutableStateFlow("Dark")
    val selectedThemeOption: StateFlow<String> = _selectedThemeOption.asStateFlow()

    private val _customAccentColor = MutableStateFlow("#3B73E3")
    val customAccentColor: StateFlow<String> = _customAccentColor.asStateFlow()

    private val _materialYouEnabled = MutableStateFlow(false)
    val materialYouEnabled: StateFlow<Boolean> = _materialYouEnabled.asStateFlow()

    private val _useArtworkAccent = MutableStateFlow(false)
    val useArtworkAccent: StateFlow<Boolean> = _useArtworkAccent.asStateFlow()

    private val _uiFontScale = MutableStateFlow(1f)
    val uiFontScale: StateFlow<Float> = _uiFontScale.asStateFlow()

    private val _glassEffectEnabled = MutableStateFlow(true)
    val glassEffectEnabled: StateFlow<Boolean> = _glassEffectEnabled.asStateFlow()

    private val _blurStrength = MutableStateFlow(20f)
    val blurStrength: StateFlow<Float> = _blurStrength.asStateFlow()

    private val _cornerRadius = MutableStateFlow(16f)
    val cornerRadius: StateFlow<Float> = _cornerRadius.asStateFlow()

    private val _backgroundTransparency = MutableStateFlow(50f)
    val backgroundTransparency: StateFlow<Float> = _backgroundTransparency.asStateFlow()

    private val _reduceMotionEnabled = MutableStateFlow(false)
    val reduceMotionEnabled: StateFlow<Boolean> = _reduceMotionEnabled.asStateFlow()

    private val _nowPlayingEffect = MutableStateFlow(1)
    val nowPlayingEffect: StateFlow<Int> = _nowPlayingEffect.asStateFlow()

    private val _playerSeekBarStyle = MutableStateFlow(0)
    val playerSeekBarStyle: StateFlow<Int> = _playerSeekBarStyle.asStateFlow()

    private val _playerLyricMode = MutableStateFlow(0)
    val playerLyricMode: StateFlow<Int> = _playerLyricMode.asStateFlow()

    private val _playerLyricLines = MutableStateFlow(2)
    val playerLyricLines: StateFlow<Int> = _playerLyricLines.asStateFlow()

    private val _playerAudioVisualizer = MutableStateFlow(0)
    val playerAudioVisualizer: StateFlow<Int> = _playerAudioVisualizer.asStateFlow()

    private val _playerBottomNav = MutableStateFlow(true)
    val playerBottomNav: StateFlow<Boolean> = _playerBottomNav.asStateFlow()

    private val _playerLayoutStyle = MutableStateFlow(0)
    val playerLayoutStyle: StateFlow<Int> = _playerLayoutStyle.asStateFlow()

    fun applyFromPreferences(preferences: Preferences) {
        _selectedThemeOption.value = preferences[THEME_OPTION_KEY] ?: "Dark"
        _customAccentColor.value = preferences[ACCENT_COLOR_KEY] ?: "#3B73E3"
        _materialYouEnabled.value = preferences[MATERIAL_YOU_KEY] ?: false
        _useArtworkAccent.value = preferences[USE_ARTWORK_ACCENT_KEY] ?: false
        _uiFontScale.value = (preferences[UI_FONT_SCALE_KEY] ?: 1f).coerceIn(0.85f, 1.25f)
        _glassEffectEnabled.value = preferences[GLASS_EFFECT_KEY] ?: true
        _blurStrength.value = preferences[BLUR_STRENGTH_KEY] ?: 20f
        _nowPlayingEffect.value = (preferences[NOW_PLAYING_EFFECT_KEY] ?: 1).coerceIn(0, 2)
        _playerSeekBarStyle.value = (preferences[PLAYER_SEEKBAR_STYLE_KEY] ?: 0).coerceIn(0, 4)
        _playerLyricMode.value = (preferences[PLAYER_LYRIC_MODE_KEY] ?: 0).coerceIn(0, 2)
        _playerLyricLines.value = (preferences[PLAYER_LYRIC_LINES_KEY] ?: 2).coerceIn(1, 3)
        _playerAudioVisualizer.value = (preferences[PLAYER_AUDIO_VISUALIZER_KEY] ?: 0).coerceIn(0, 4)
        _playerBottomNav.value = preferences[PLAYER_BOTTOM_NAV_KEY] ?: true
        _playerLayoutStyle.value = (preferences[PLAYER_LAYOUT_STYLE_KEY] ?: 0).coerceIn(0, 1)
        _cornerRadius.value = preferences[CORNER_RADIUS_KEY] ?: 16f
        _backgroundTransparency.value = preferences[BACKGROUND_TRANSPARENCY_KEY] ?: 50f
        _reduceMotionEnabled.value = preferences[REDUCE_MOTION_KEY] ?: false
    }

    fun setTheme(theme: OniTheme) {
        _currentTheme.value = theme
    }

    fun updateThemeFromOption(option: String, isSystemDark: Boolean) {
        _currentTheme.value = resolveTheme(option, isSystemDark)
    }

    fun setThemeOption(option: String, isSystemDark: Boolean) {
        _selectedThemeOption.value = option
        updateThemeFromOption(option, isSystemDark)
        persist("theme option") { it[THEME_OPTION_KEY] = option }
    }

    fun setCustomAccentColor(hex: String) {
        _customAccentColor.value = hex
        persist("custom accent color") { it[ACCENT_COLOR_KEY] = hex }
    }

    fun setMaterialYouEnabled(enabled: Boolean) {
        _materialYouEnabled.value = enabled
        persist("material you") { it[MATERIAL_YOU_KEY] = enabled }
    }

    fun setUseArtworkAccent(enabled: Boolean) {
        _useArtworkAccent.value = enabled
        persist("artwork accent") { it[USE_ARTWORK_ACCENT_KEY] = enabled }
    }

    fun setUiFontScale(scale: Float) {
        val value = scale.coerceIn(0.85f, 1.25f)
        _uiFontScale.value = value
        persist("ui font scale") { it[UI_FONT_SCALE_KEY] = value }
    }

    fun setGlassEffectEnabled(enabled: Boolean) {
        _glassEffectEnabled.value = enabled
        persist("glass effect") { it[GLASS_EFFECT_KEY] = enabled }
    }

    fun setBlurStrength(strength: Float) {
        _blurStrength.value = strength
        persist("blur strength") { it[BLUR_STRENGTH_KEY] = strength }
    }

    fun setCornerRadius(radius: Float) {
        _cornerRadius.value = radius
        persist("corner radius") { it[CORNER_RADIUS_KEY] = radius }
    }

    fun setBackgroundTransparency(transparency: Float) {
        _backgroundTransparency.value = transparency
        persist("background transparency") { it[BACKGROUND_TRANSPARENCY_KEY] = transparency }
    }

    fun setPlayerSeekBarStyle(style: Int) {
        val value = style.coerceIn(0, 4)
        _playerSeekBarStyle.value = value
        persist("seek bar style") { it[PLAYER_SEEKBAR_STYLE_KEY] = value }
    }

    fun setPlayerLyricMode(mode: Int) {
        val value = mode.coerceIn(0, 2)
        _playerLyricMode.value = value
        persist("lyric mode") { it[PLAYER_LYRIC_MODE_KEY] = value }
    }

    fun setPlayerLyricLines(lines: Int) {
        val value = lines.coerceIn(1, 3)
        _playerLyricLines.value = value
        persist("lyric lines") { it[PLAYER_LYRIC_LINES_KEY] = value }
    }

    fun setPlayerAudioVisualizer(mode: Int) {
        val value = mode.coerceIn(0, 4)
        _playerAudioVisualizer.value = value
        persist("audio visualizer") { it[PLAYER_AUDIO_VISUALIZER_KEY] = value }
    }

    fun setPlayerBottomNav(enabled: Boolean) {
        _playerBottomNav.value = enabled
        persist("player bottom nav") { it[PLAYER_BOTTOM_NAV_KEY] = enabled }
    }

    fun setPlayerLayoutStyle(style: Int) {
        val value = style.coerceIn(0, 1)
        _playerLayoutStyle.value = value
        persist("player layout style") { it[PLAYER_LAYOUT_STYLE_KEY] = value }
    }

    fun setNowPlayingEffect(effect: Int) {
        val value = effect.coerceIn(0, 2)
        _nowPlayingEffect.value = value
        persist("now playing effect") { it[NOW_PLAYING_EFFECT_KEY] = value }
    }

    fun setReduceMotionEnabled(enabled: Boolean) {
        _reduceMotionEnabled.value = enabled
        persist("reduce motion") { it[REDUCE_MOTION_KEY] = enabled }
    }

    fun resetDefaults() {
        setThemeOption("Dark", false)
        setCustomAccentColor("#3B73E3")
        setMaterialYouEnabled(false)
        setUseArtworkAccent(false)
        setUiFontScale(1f)
        setGlassEffectEnabled(true)
        setBlurStrength(20f)
        setCornerRadius(16f)
        setBackgroundTransparency(50f)
        setReduceMotionEnabled(false)
        setNowPlayingEffect(1)
        setPlayerSeekBarStyle(0)
        setPlayerLyricMode(0)
        setPlayerLyricLines(2)
        setPlayerAudioVisualizer(0)
        setPlayerBottomNav(true)
        setPlayerLayoutStyle(0)
    }

    suspend fun exportJson(): JSONObject {
        val prefs = application.oniSettingsDataStore.data.first()
        return JSONObject().apply {
            prefs[THEME_OPTION_KEY]?.let { put("theme_option", it) }
            prefs[ACCENT_COLOR_KEY]?.let { put("accent_color_hex", it) }
            prefs[MATERIAL_YOU_KEY]?.let { put("material_you_enabled", it) }
            prefs[USE_ARTWORK_ACCENT_KEY]?.let { put("use_artwork_accent", it) }
            prefs[UI_FONT_SCALE_KEY]?.let { put("ui_font_scale", it.toDouble()) }
            prefs[GLASS_EFFECT_KEY]?.let { put("glass_effect_enabled", it) }
            prefs[BLUR_STRENGTH_KEY]?.let { put("blur_strength", it.toDouble()) }
            prefs[CORNER_RADIUS_KEY]?.let { put("corner_radius", it.toDouble()) }
            prefs[BACKGROUND_TRANSPARENCY_KEY]?.let { put("background_transparency", it.toDouble()) }
            prefs[REDUCE_MOTION_KEY]?.let { put("reduce_motion_enabled", it) }
            prefs[NOW_PLAYING_EFFECT_KEY]?.let { put("now_playing_effect", it) }
            prefs[PLAYER_SEEKBAR_STYLE_KEY]?.let { put("player_seekbar_style", it) }
            prefs[PLAYER_LYRIC_MODE_KEY]?.let { put("player_lyric_mode", it) }
            prefs[PLAYER_LYRIC_LINES_KEY]?.let { put("player_lyric_lines", it) }
            prefs[PLAYER_AUDIO_VISUALIZER_KEY]?.let { put("player_audio_visualizer", it) }
            prefs[PLAYER_BOTTOM_NAV_KEY]?.let { put("player_bottom_nav_v2", it) }
            prefs[PLAYER_LAYOUT_STYLE_KEY]?.let { put("player_layout_style", it) }
            prefs[PLAYBACK_DELAY_KEY]?.let { put("playback_delay", it) }
            prefs[CROSSFADE_ENABLED_KEY]?.let { put("crossfade_enabled", it) }
            prefs[CROSSFADE_DURATION_KEY]?.let { put("crossfade_duration", it) }
            prefs[AUTO_SEARCH_ARTIST_DATA_KEY]?.let { put("auto_search_artist_data", it) }
            prefs[AUTO_SEARCH_WIFI_ONLY_KEY]?.let { put("auto_search_wifi_only", it) }
            prefs[AUTO_DOWNLOAD_LYRICS_KEY]?.let { put("auto_download_lyrics", it) }
            prefs[AUTO_DOWNLOAD_LYRICS_WIFI_ONLY_KEY]?.let { put("auto_download_lyrics_wifi_only", it) }
        }
    }

    suspend fun importJson(source: JSONObject) {
        application.oniSettingsDataStore.edit { prefs ->
            if (source.has("theme_option")) prefs[THEME_OPTION_KEY] = source.getString("theme_option")
            if (source.has("accent_color_hex")) prefs[ACCENT_COLOR_KEY] = source.getString("accent_color_hex")
            if (source.has("material_you_enabled")) prefs[MATERIAL_YOU_KEY] = source.getBoolean("material_you_enabled")
            if (source.has("use_artwork_accent")) prefs[USE_ARTWORK_ACCENT_KEY] = source.getBoolean("use_artwork_accent")
            if (source.has("ui_font_scale")) prefs[UI_FONT_SCALE_KEY] = source.getDouble("ui_font_scale").toFloat().coerceIn(0.85f, 1.25f)
            if (source.has("glass_effect_enabled")) prefs[GLASS_EFFECT_KEY] = source.getBoolean("glass_effect_enabled")
            if (source.has("blur_strength")) prefs[BLUR_STRENGTH_KEY] = source.getDouble("blur_strength").toFloat()
            if (source.has("corner_radius")) prefs[CORNER_RADIUS_KEY] = source.getDouble("corner_radius").toFloat()
            if (source.has("background_transparency")) prefs[BACKGROUND_TRANSPARENCY_KEY] = source.getDouble("background_transparency").toFloat()
            if (source.has("reduce_motion_enabled")) prefs[REDUCE_MOTION_KEY] = source.getBoolean("reduce_motion_enabled")
            if (source.has("now_playing_effect")) prefs[NOW_PLAYING_EFFECT_KEY] = source.getInt("now_playing_effect").coerceIn(0, 2)
            if (source.has("player_seekbar_style")) prefs[PLAYER_SEEKBAR_STYLE_KEY] = source.getInt("player_seekbar_style").coerceIn(0, 4)
            if (source.has("player_lyric_mode")) prefs[PLAYER_LYRIC_MODE_KEY] = source.getInt("player_lyric_mode").coerceIn(0, 2)
            if (source.has("player_lyric_lines")) prefs[PLAYER_LYRIC_LINES_KEY] = source.getInt("player_lyric_lines").coerceIn(1, 3)
            if (source.has("player_audio_visualizer")) prefs[PLAYER_AUDIO_VISUALIZER_KEY] = source.getInt("player_audio_visualizer").coerceIn(0, 4)
            if (source.has("player_bottom_nav_v2")) prefs[PLAYER_BOTTOM_NAV_KEY] = source.getBoolean("player_bottom_nav_v2")
            if (source.has("player_layout_style")) prefs[PLAYER_LAYOUT_STYLE_KEY] = source.getInt("player_layout_style").coerceIn(0, 1)
            if (source.has("playback_delay")) prefs[PLAYBACK_DELAY_KEY] = source.getInt("playback_delay").coerceIn(0, 600)
            if (source.has("crossfade_enabled")) prefs[CROSSFADE_ENABLED_KEY] = source.getBoolean("crossfade_enabled")
            if (source.has("crossfade_duration")) prefs[CROSSFADE_DURATION_KEY] = source.getInt("crossfade_duration").coerceIn(1, 20)
            if (source.has("auto_search_artist_data")) prefs[AUTO_SEARCH_ARTIST_DATA_KEY] = source.getBoolean("auto_search_artist_data")
            if (source.has("auto_search_wifi_only")) prefs[AUTO_SEARCH_WIFI_ONLY_KEY] = source.getBoolean("auto_search_wifi_only")
            if (source.has("auto_download_lyrics")) prefs[AUTO_DOWNLOAD_LYRICS_KEY] = source.getBoolean("auto_download_lyrics")
            if (source.has("auto_download_lyrics_wifi_only")) prefs[AUTO_DOWNLOAD_LYRICS_WIFI_ONLY_KEY] = source.getBoolean("auto_download_lyrics_wifi_only")
        }
    }

    private fun persist(label: String, editBlock: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        scope.launch(Dispatchers.IO) {
            try {
                application.oniSettingsDataStore.edit(editBlock)
            } catch (e: Exception) {
                Log.e(TAG, "Error saving $label: ${e.message}")
            }
        }
    }

    companion object {
        private const val TAG = "AppearancePrefs"

        val THEME_OPTION_KEY = stringPreferencesKey("theme_option")
        val ACCENT_COLOR_KEY = stringPreferencesKey("accent_color_hex")
        val MATERIAL_YOU_KEY = booleanPreferencesKey("material_you_enabled")
        val GLASS_EFFECT_KEY = booleanPreferencesKey("glass_effect_enabled")
        val BLUR_STRENGTH_KEY = floatPreferencesKey("blur_strength")
        val CORNER_RADIUS_KEY = floatPreferencesKey("corner_radius")
        val BACKGROUND_TRANSPARENCY_KEY = floatPreferencesKey("background_transparency")
        val REDUCE_MOTION_KEY = booleanPreferencesKey("reduce_motion_enabled")
        val NOW_PLAYING_EFFECT_KEY = intPreferencesKey("now_playing_effect")
        val PLAYER_SEEKBAR_STYLE_KEY = intPreferencesKey("player_seekbar_style")
        val PLAYER_LYRIC_MODE_KEY = intPreferencesKey("player_lyric_mode")
        val PLAYER_LYRIC_LINES_KEY = intPreferencesKey("player_lyric_lines")
        val PLAYER_AUDIO_VISUALIZER_KEY = intPreferencesKey("player_audio_visualizer")
        val PLAYER_BOTTOM_NAV_KEY = booleanPreferencesKey("player_bottom_nav_v2")
        val PLAYER_LAYOUT_STYLE_KEY = intPreferencesKey("player_layout_style")
        val AUTO_SEARCH_ARTIST_DATA_KEY = booleanPreferencesKey("auto_search_artist_data")
        val AUTO_SEARCH_WIFI_ONLY_KEY = booleanPreferencesKey("auto_search_wifi_only")
        val AUTO_DOWNLOAD_LYRICS_KEY = booleanPreferencesKey("auto_download_lyrics")
        val AUTO_DOWNLOAD_LYRICS_WIFI_ONLY_KEY = booleanPreferencesKey("auto_download_lyrics_wifi_only")
        val PLAYBACK_DELAY_KEY = intPreferencesKey("playback_delay_seconds")
        val CROSSFADE_ENABLED_KEY = booleanPreferencesKey("crossfade_enabled")
        val CROSSFADE_DURATION_KEY = intPreferencesKey("crossfade_duration_seconds")
        val USE_ARTWORK_ACCENT_KEY = booleanPreferencesKey("use_artwork_accent")
        val UI_FONT_SCALE_KEY = floatPreferencesKey("ui_font_scale")

        internal fun resolveTheme(option: String, isSystemDark: Boolean): OniTheme = when (option) {
            "Light" -> OniTheme.AERO_LIGHT
            "Dark" -> OniTheme.CLASSIC_DARK
            "AMOLED" -> OniTheme.COSMIC_OBSIDIAN
            "Follow System" -> if (isSystemDark) OniTheme.CLASSIC_DARK else OniTheme.AERO_LIGHT
            else -> OniTheme.CLASSIC_DARK
        }
    }
}
