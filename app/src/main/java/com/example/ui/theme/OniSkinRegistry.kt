package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lightweight descriptor used by the Skin picker UI to preview every built-in skin.
 */
data class OniSkinMetadata(
    val id: String,
    val name: String,
    val tagline: String,
    val darkPreviewBackground: Color,
    val darkPreviewSurface: Color,
    val darkPreviewAccent: Color,
    val lightPreviewBackground: Color,
    val lightPreviewSurface: Color,
    val lightPreviewAccent: Color,
    val previewCornerRadius: Dp,
    val usesSerifHeadings: Boolean
)

/**
 * Central registry for all built-in oniPlayer skins.
 * [Theme.kt] resolves the active [OniSkinTokens] through this registry so adding or
 * switching skins keeps every screen, control, and widget driven by a single token pipeline.
 */
object OniSkinRegistry {
    val all: List<OniSkinMetadata> = listOf(
        OniSkinMetadata(
            id = DefaultSkin.ID,
            name = DefaultSkin.NAME,
            tagline = "Soft glass surfaces • Modern sans • Rounded controls",
            darkPreviewBackground = DefaultSkin.DarkBackground,
            darkPreviewSurface = DefaultSkin.DarkSurface,
            darkPreviewAccent = DefaultSkin.DefaultPrimaryBlue,
            lightPreviewBackground = DefaultSkin.LightBackground,
            lightPreviewSurface = DefaultSkin.LightSurface,
            lightPreviewAccent = DefaultSkin.DefaultPrimaryBlue,
            previewCornerRadius = 18.dp,
            usesSerifHeadings = false
        ),
        OniSkinMetadata(
            id = WarmVinylSkin.ID,
            name = WarmVinylSkin.NAME,
            tagline = WarmVinylSkin.TAGLINE,
            darkPreviewBackground = WarmVinylSkin.DarkBackground,
            darkPreviewSurface = WarmVinylSkin.DarkSurface,
            darkPreviewAccent = WarmVinylSkin.DarkPrimaryAmber,
            lightPreviewBackground = WarmVinylSkin.LightBackground,
            lightPreviewSurface = WarmVinylSkin.LightSurface,
            lightPreviewAccent = WarmVinylSkin.LightPrimarySienna,
            previewCornerRadius = 8.dp,
            usesSerifHeadings = true
        )
    )

    fun normalizeId(skinId: String?): String =
        if (all.any { it.id == skinId }) skinId!! else DefaultSkin.ID

    fun metadataFor(skinId: String?): OniSkinMetadata =
        all.firstOrNull { it.id == skinId } ?: all.first()

    fun defaultAccentFor(skinId: String?, isDark: Boolean): Color = when (normalizeId(skinId)) {
        WarmVinylSkin.ID -> WarmVinylSkin.defaultAccentFor(isDark)
        else -> DefaultSkin.DefaultPrimaryBlue
    }

    fun defaultSecondaryFor(skinId: String?, isDark: Boolean): Color = when (normalizeId(skinId)) {
        WarmVinylSkin.ID -> WarmVinylSkin.defaultSecondaryFor(isDark)
        else -> DefaultSkin.DefaultBrightBlue
    }

    fun createSkin(
        skinId: String?,
        isDark: Boolean,
        accentColor: Color? = null,
        accentSecondary: Color? = null,
        accentGlow: Color? = null,
        backgroundOverride: Color? = null,
        surfaceOverride: Color? = null,
        surfaceElevatedOverride: Color? = null,
        dividerOverride: Color? = null
    ): OniSkinTokens = when (normalizeId(skinId)) {
        WarmVinylSkin.ID -> WarmVinylSkin.createSkin(
            isDark = isDark,
            accentColor = accentColor ?: WarmVinylSkin.defaultAccentFor(isDark),
            accentSecondary = accentSecondary ?: WarmVinylSkin.defaultSecondaryFor(isDark),
            accentGlow = accentGlow,
            backgroundOverride = backgroundOverride,
            surfaceOverride = surfaceOverride,
            surfaceElevatedOverride = surfaceElevatedOverride,
            dividerOverride = dividerOverride
        )
        else -> DefaultSkin.createSkin(
            isDark = isDark,
            accentColor = accentColor ?: DefaultSkin.DefaultPrimaryBlue,
            accentSecondary = accentSecondary ?: DefaultSkin.DefaultBrightBlue,
            accentGlow = accentGlow,
            backgroundOverride = backgroundOverride,
            surfaceOverride = surfaceOverride,
            surfaceElevatedOverride = surfaceElevatedOverride,
            dividerOverride = dividerOverride
        )
    }
}
