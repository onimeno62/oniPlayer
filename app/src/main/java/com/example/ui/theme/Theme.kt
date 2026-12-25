package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.example.data.entity.SongEntity
import kotlin.math.absoluteValue

// Composition locals for the dynamic accent and visual tokens
val LocalAccentColor = compositionLocalOf { Color(0xFF3B73E3) }
val LocalSecondaryColor = compositionLocalOf { Color(0xFF4D8DFF) }
val LocalAccentGlowColor = compositionLocalOf { Color(0xFF3B73E3).copy(alpha = 0.5f) }

// Composition locals for Visual Effects Settings
val LocalGlassEffectEnabled = compositionLocalOf { true }
val LocalBlurStrength = compositionLocalOf { 20f }
val LocalCornerRadius = compositionLocalOf { 16f }
val LocalBackgroundTransparency = compositionLocalOf { 50f }
val LocalReduceMotion = compositionLocalOf { false }
val LocalUiFontScale = compositionLocalOf { 1f }

fun getSongPalette(song: SongEntity?): Triple<Color, Color, Color> {
    if (song == null) {
        return Triple(
            Color(0xFF3B73E3),
            Color(0xFF4D8DFF),
            Color(0xFF3B73E3).copy(alpha = 0.5f)
        )
    }
    val title = song.customTitle ?: song.title
    val artist = song.customArtist ?: song.artist ?: ""
    val seed = (title + artist).hashCode().absoluteValue
    val hue = (seed % 360).toFloat()

    val primary = Color.hsl(hue = hue, saturation = 0.85f, lightness = 0.58f)
    val secondary = Color.hsl(hue = (hue + 38f) % 360f, saturation = 0.82f, lightness = 0.54f)
    val accent = Color.hsl(hue = (hue + 115f) % 360f, saturation = 0.88f, lightness = 0.64f)

    return Triple(primary, secondary, accent)
}

private fun TextStyle.scaled(factor: Float): TextStyle =
    if (factor == 1f) this else copy(
        fontSize = fontSize * factor,
        lineHeight = lineHeight * factor
    )

@Composable
fun OniPlayerTheme(
    theme: OniTheme = OniTheme.CLASSIC_DARK,
    skinId: String = DefaultSkin.ID,
    currentSong: SongEntity? = null,
    customAccentColor: String = "#3B73E3",
    materialYouEnabled: Boolean = false,
    useArtworkAccent: Boolean = false,
    glassEffectEnabled: Boolean = true,
    blurStrength: Float = 20f,
    cornerRadius: Float = 16f,
    backgroundTransparency: Float = 50f,
    uiFontScale: Float = 1f,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val resolvedSkinId = OniSkinRegistry.normalizeId(skinId)
    val themeColors = ThemeProvider.getThemeColors(theme)
    val isAmoled = theme == OniTheme.COSMIC_OBSIDIAN

    // Use the active skin's signature accent when the user hasn't picked a custom color override
    val usingDefaultAccentHex = customAccentColor.equals("#3B73E3", ignoreCase = true)
    val parsedCustomAccent = remember(customAccentColor, resolvedSkinId, themeColors.isDark) {
        if (usingDefaultAccentHex) {
            OniSkinRegistry.defaultAccentFor(resolvedSkinId, themeColors.isDark)
        } else {
            try {
                Color(android.graphics.Color.parseColor(customAccentColor))
            } catch (_: Exception) {
                OniSkinRegistry.defaultAccentFor(resolvedSkinId, themeColors.isDark)
            }
        }
    }

    val (basePrimary, baseSecondary) = remember(parsedCustomAccent, materialYouEnabled, themeColors.isDark, resolvedSkinId, usingDefaultAccentHex) {
        if (materialYouEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val scheme = if (themeColors.isDark) {
                    dynamicDarkColorScheme(context)
                } else {
                    dynamicLightColorScheme(context)
                }
                scheme.primary to scheme.tertiary
            } catch (_: Exception) {
                parsedCustomAccent to lerp(parsedCustomAccent, Color.White, 0.25f)
            }
        } else if (usingDefaultAccentHex) {
            OniSkinRegistry.defaultAccentFor(resolvedSkinId, themeColors.isDark) to
                OniSkinRegistry.defaultSecondaryFor(resolvedSkinId, themeColors.isDark)
        } else {
            val secondary = if (themeColors.isDark) {
                lerp(parsedCustomAccent, Color(0xFF8AB4FF), 0.28f)
            } else {
                lerp(parsedCustomAccent, Color.Black, 0.14f)
            }
            parsedCustomAccent to secondary
        }
    }

    val (accent, secondary, glow) = remember(useArtworkAccent, currentSong?.id, basePrimary, baseSecondary, themeColors.isDark) {
        if (useArtworkAccent && currentSong != null) {
            getSongPalette(currentSong)
        } else {
            Triple(
                basePrimary,
                baseSecondary,
                basePrimary.copy(alpha = if (themeColors.isDark) 0.55f else 0.28f)
            )
        }
    }

    val clampedFontScale = uiFontScale.coerceIn(0.85f, 1.25f)
    val transparencyNorm = (backgroundTransparency / 100f).coerceIn(0f, 1f)
    val blurNorm = (blurStrength / 50f).coerceIn(0f, 1f)

    // Build the active OniSkinTokens applying AMOLED, glass, blur, transparency, radius, motion & font scale
    val activeSkin = remember(
        resolvedSkinId,
        themeColors.isDark,
        isAmoled,
        accent,
        secondary,
        glow,
        glassEffectEnabled,
        blurNorm,
        transparencyNorm,
        cornerRadius,
        clampedFontScale,
        reduceMotion
    ) {
        val baseSkin = OniSkinRegistry.createSkin(
            skinId = resolvedSkinId,
            isDark = themeColors.isDark,
            accentColor = accent,
            accentSecondary = secondary,
            accentGlow = glow,
            backgroundOverride = if (isAmoled) Color.Black else null,
            surfaceOverride = if (isAmoled) Color(0xFF0A0A0E) else null,
            surfaceElevatedOverride = if (isAmoled) Color(0xFF14141B) else null,
            dividerOverride = if (isAmoled) Color(0xFF1F2028) else null
        )

        val skinWithMotion = if (reduceMotion) {
            baseSkin.copy(
                motion = baseSkin.motion.copy(
                    quickDurationMs = 0,
                    buttonPressDurationMs = 0,
                    componentStateDurationMs = 0,
                    screenTransitionDurationMs = 0,
                    artworkTransitionDurationMs = 0,
                    ambientLoopDurationMs = 0
                )
            )
        } else {
            baseSkin
        }

        // Apply surface glass, blur intensity, and background transparency so sliders work across the entire app
        val frostedAlpha = if (glassEffectEnabled) {
            (if (themeColors.isDark) 0.08f else 0.58f) +
                (1f - transparencyNorm) * (if (themeColors.isDark) 0.62f else 0.36f)
        } else {
            1f
        }.coerceIn(0.10f, 1f)

        val softAlpha = if (glassEffectEnabled) {
            1f - transparencyNorm * (if (themeColors.isDark) 0.36f else 0.22f)
        } else {
            1f
        }.coerceIn(0.55f, 1f)

        val borderAlpha = if (glassEffectEnabled) {
            0.12f + blurNorm * 0.24f
        } else {
            if (themeColors.isDark) 0.45f else 0.55f
        }

        val tunedSurfaces = skinWithMotion.surfaces.copy(
            soft = skinWithMotion.surfaces.soft.copy(
                containerColor = skinWithMotion.colors.surface.copy(alpha = softAlpha),
                borderStroke = BorderStroke(
                    width = if (glassEffectEnabled) (0.75f + blurNorm * 0.75f).dp else 1.dp,
                    color = if (glassEffectEnabled) {
                        lerp(skinWithMotion.colors.outline, skinWithMotion.colors.onSurface, blurNorm * 0.22f)
                            .copy(alpha = (borderAlpha + 0.18f).coerceAtMost(0.75f))
                    } else {
                        skinWithMotion.colors.outline.copy(alpha = borderAlpha)
                    }
                )
            ),
            frosted = skinWithMotion.surfaces.frosted.copy(
                containerColor = if (glassEffectEnabled) {
                    val baseTint = if (themeColors.isDark) {
                        lerp(skinWithMotion.colors.surfaceElevated, accent, blurNorm * 0.08f)
                    } else {
                        lerp(Color.White, accent, blurNorm * 0.05f)
                    }
                    baseTint.copy(alpha = frostedAlpha)
                } else {
                    skinWithMotion.colors.surfaceElevated
                },
                borderStroke = BorderStroke(
                    width = if (glassEffectEnabled) (0.75f + blurNorm * 0.75f).dp else 1.dp,
                    color = if (glassEffectEnabled) {
                        skinWithMotion.colors.onSurface.copy(alpha = borderAlpha)
                    } else {
                        skinWithMotion.colors.outline.copy(alpha = 0.5f)
                    }
                ),
                elevation = if (glassEffectEnabled) (2f + blurNorm * 6f).dp else 0.dp,
                alpha = frostedAlpha
            )
        )

        val tunedShapes = if (cornerRadius != 16f) {
            val ratio = (cornerRadius / 16f).coerceIn(0.25f, 2.0f)
            skinWithMotion.shapes.copy(
                xs = RoundedCornerShape((6f * ratio).dp),
                small = RoundedCornerShape((10f * ratio).dp),
                medium = RoundedCornerShape((14f * ratio).dp),
                large = RoundedCornerShape((18f * ratio).dp),
                xl = RoundedCornerShape((24f * ratio).dp),
                xxl = RoundedCornerShape((32f * ratio).dp),
                button = RoundedCornerShape((14f * ratio).dp),
                card = RoundedCornerShape((18f * ratio).dp),
                listItem = RoundedCornerShape((14f * ratio).dp),
                dialog = RoundedCornerShape((24f * ratio).dp),
                bottomSheet = RoundedCornerShape((24f * ratio).dp),
                artwork = RoundedCornerShape((18f * ratio).dp),
                chip = RoundedCornerShape((10f * ratio).dp)
            )
        } else {
            skinWithMotion.shapes
        }

        val tunedTypography = if (clampedFontScale != 1f) {
            val t = skinWithMotion.typography
            t.copy(
                displayLarge = t.displayLarge.scaled(clampedFontScale),
                displayMedium = t.displayMedium.scaled(clampedFontScale),
                titleLarge = t.titleLarge.scaled(clampedFontScale),
                titleMedium = t.titleMedium.scaled(clampedFontScale),
                titleSmall = t.titleSmall.scaled(clampedFontScale),
                bodyLarge = t.bodyLarge.scaled(clampedFontScale),
                bodyMedium = t.bodyMedium.scaled(clampedFontScale),
                bodySmall = t.bodySmall.scaled(clampedFontScale),
                labelLarge = t.labelLarge.scaled(clampedFontScale),
                labelMedium = t.labelMedium.scaled(clampedFontScale),
                caption = t.caption.scaled(clampedFontScale)
            )
        } else {
            skinWithMotion.typography
        }

        skinWithMotion.copy(
            surfaces = tunedSurfaces,
            shapes = tunedShapes,
            typography = tunedTypography
        )
    }

    CompositionLocalProvider(
        LocalOniSkin provides activeSkin,
        LocalAccentColor provides accent,
        LocalSecondaryColor provides secondary,
        LocalAccentGlowColor provides glow,
        LocalGlassEffectEnabled provides glassEffectEnabled,
        LocalBlurStrength provides blurStrength,
        LocalCornerRadius provides cornerRadius,
        LocalBackgroundTransparency provides backgroundTransparency,
        LocalReduceMotion provides reduceMotion,
        LocalUiFontScale provides clampedFontScale
    ) {
        MaterialTheme(
            colorScheme = activeSkin.colors.toMaterialColorScheme(),
            typography = activeSkin.typography.toMaterialTypography(),
            shapes = activeSkin.shapes.toMaterialShapes()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(activeSkin.colors.background)
            ) {
                content()
            }
        }
    }
}
