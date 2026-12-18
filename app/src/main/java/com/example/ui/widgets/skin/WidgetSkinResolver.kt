package com.example.ui.widgets.skin

import android.content.Context
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.palette.graphics.Palette
import com.example.data.preferences.oniSettingsDataStore
import com.example.playback.OniAudioEngine
import com.example.ui.theme.DefaultSkin
import com.example.ui.theme.OniSkinTokens
import com.example.ui.widgets.playback.WidgetPlaybackStateAdapter
import kotlinx.coroutines.flow.first

private val THEME_OPTION_KEY = stringPreferencesKey("theme_option")
private val ACCENT_COLOR_KEY = stringPreferencesKey("accent_color_hex")
private val MATERIAL_YOU_KEY = booleanPreferencesKey("material_you_enabled")
private val USE_ARTWORK_ACCENT_KEY = booleanPreferencesKey("use_artwork_accent")
private val GLASS_EFFECT_KEY = booleanPreferencesKey("glass_effect_enabled")
private val CORNER_RADIUS_KEY = floatPreferencesKey("corner_radius")
private val BACKGROUND_TRANSPARENCY_KEY = floatPreferencesKey("background_transparency")

/**
 * Resolves the active skin for AppWidget rendering without blocking the
 * Glance rendering thread.
 *
 * Glance rendering is already suspend-aware, so widget callers resolve the
 * persisted settings before entering provideContent rather than using
 * runBlocking inside composition.
 */
object WidgetSkinResolver {
    @Volatile
    private var cachedArtworkAccentUri: String? = null
    @Volatile
    private var cachedArtworkAccentColor: Color? = null

    suspend fun resolveActiveSkin(context: Context): OniSkinTokens {
        return try {
            val prefs = context.oniSettingsDataStore.data.first()
            val themeOption = prefs[THEME_OPTION_KEY] ?: "Dark"
            val accentHex = prefs[ACCENT_COLOR_KEY] ?: "#3B73E3"
            val materialYou = prefs[MATERIAL_YOU_KEY] ?: false
            val useArtworkAccent = prefs[USE_ARTWORK_ACCENT_KEY] ?: false
            val glassEnabled = prefs[GLASS_EFFECT_KEY] ?: true
            val cornerRadiusDp = (prefs[CORNER_RADIUS_KEY] ?: 16f).coerceIn(8f, 32f)
            val transparency = (prefs[BACKGROUND_TRANSPARENCY_KEY] ?: 50f).coerceIn(0f, 100f) / 100f

            val artworkAccent = if (useArtworkAccent) {
                resolveArtworkAccent(context)
            } else null

            val parsedAccent = when {
                artworkAccent != null -> artworkAccent
                materialYou && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                    runCatching {
                        Color(context.getColor(android.R.color.system_accent1_500))
                    }.getOrElse { parseAccent(accentHex) }
                }
                else -> parseAccent(accentHex)
            }

            val isAmoled = themeOption == "AMOLED"
            val isDark = when (themeOption) {
                "Light" -> false
                "Dark", "AMOLED" -> true
                else -> {
                    val flags = context.resources.configuration.uiMode and
                        android.content.res.Configuration.UI_MODE_NIGHT_MASK
                    flags == android.content.res.Configuration.UI_MODE_NIGHT_YES
                }
            }

            val base = DefaultSkin.createSkin(
                isDark = isDark,
                accentColor = parsedAccent,
                backgroundOverride = if (isAmoled) Color.Black else null,
                surfaceOverride = if (isAmoled) Color(0xFF0A0A0D) else null,
                surfaceElevatedOverride = if (isAmoled) Color(0xFF141419) else null,
                dividerOverride = if (isAmoled) Color(0xFF1E1E26) else null
            )

            // Presentation modifiers derived from active user settings.
            val baseAlpha = if (glassEnabled) {
                (0.96f - transparency * 0.14f).coerceIn(0.80f, 0.96f)
            } else {
                1f
            }
            val colors = base.colors.copy(
                surface = base.colors.surface.copy(alpha = if (isAmoled) baseAlpha.coerceAtLeast(0.94f) else baseAlpha),
                surfaceVariant = base.colors.surfaceVariant.copy(alpha = (baseAlpha - 0.10f).coerceIn(0.72f, 0.94f)),
                surfaceElevated = base.colors.surfaceElevated.copy(alpha = (baseAlpha + 0.02f).coerceIn(0.84f, 0.98f)),
                primaryContainer = base.colors.primaryContainer.copy(alpha = if (isDark) 0.78f else 0.86f),
                outline = base.colors.outline.copy(alpha = if (isDark) 0.82f else 0.88f),
                outlineVariant = base.colors.outlineVariant.copy(alpha = if (isDark) 0.72f else 0.80f),
                accentGlow = base.colors.accentGlow.copy(alpha = if (isDark) 0.32f else 0.20f)
            )
            val widgets = base.widgets.copy(
                cornerRadius = cornerRadiusDp.dp,
                innerCornerRadius = (cornerRadiusDp * 0.65f).coerceAtLeast(8f).dp
            )

            base.copy(colors = colors, widgets = widgets)
        } catch (_: Exception) {
            DefaultSkin.createSkin(isDark = true)
        }
    }

    private fun resolveArtworkAccent(context: Context): Color? {
        val uri = runCatching {
            OniAudioEngine.getInstance(context).state.value.currentSong?.albumArtUri
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        if (uri == cachedArtworkAccentUri) return cachedArtworkAccentColor
        val bitmap = WidgetPlaybackStateAdapter.loadArtworkBitmap(context, uri) ?: return null
        val extracted = runCatching {
            val palette = Palette.from(bitmap).generate()
            val argb = palette.getVibrantColor(
                palette.getLightVibrantColor(
                    palette.getDominantColor(0)
                )
            )
            if (argb != 0) Color(argb) else null
        }.getOrNull()
        cachedArtworkAccentUri = uri
        cachedArtworkAccentColor = extracted
        return extracted
    }

    private fun parseAccent(hex: String): Color = try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        DefaultSkin.DefaultPrimaryBlue
    }
}
