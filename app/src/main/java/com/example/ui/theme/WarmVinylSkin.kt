package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Analog-inspired "Warm Vinyl" skin for oniPlayer.
 *
 * Identity: Tactile, editorial, warm studio hardware inspired by classic hi-fi decks and
 * linen record sleeves. Differs sharply from [DefaultSkin] in palette warmth, editorial
 * serif display typography, crisp architectural corners, and squircle/hardware playback keys.
 */
object WarmVinylSkin {
    const val ID = "warm_vinyl"
    const val NAME = "Warm Vinyl"
    const val TAGLINE = "Analog studio warmth • Editorial serif • Tactile keys"

    // Signature terracotta / amber accents
    val DarkPrimaryAmber = Color(0xFFE07A38)
    val DarkSecondaryGold = Color(0xFFF2B466)
    val DarkSoftAmber = Color(0xFF3A2416)

    val LightPrimarySienna = Color(0xFFC85F24)
    val LightSecondaryCopper = Color(0xFF9E4416)
    val LightSoftApricot = Color(0xFFF7E2D2)
    val LightWarmWash = Color(0xFFF4EAE0)

    // Dark studio neutrals (warm espresso / walnut)
    val DarkBackground = Color(0xFF16120F)
    val DarkSurface = Color(0xFF211B16)
    val DarkElevatedSurface = Color(0xFF2D251F)
    val DarkPrimaryText = Color(0xFFF4ECE2)
    val DarkSecondaryText = Color(0xFFB5A594)
    val DarkTertiaryText = Color(0xFF817162)
    val DarkDivider = Color(0xFF3B3027)
    val DarkOutlineVariant = Color(0xFF2E251E)
    val DarkDisabled = Color(0xFF5A4E44)

    // Light linen sleeve neutrals (cream paper / sepia ink)
    val LightBackground = Color(0xFFF5EFE6)
    val LightSurface = Color(0xFFFAF6F0)
    val LightElevatedSurface = Color(0xFFFFFDF9)
    val LightPrimaryText = Color(0xFF231C16)
    val LightSecondaryText = Color(0xFF6E6155)
    val LightTertiaryText = Color(0xFFA09284)
    val LightDivider = Color(0xFFDFD3C3)
    val LightOutlineVariant = Color(0xFFECE2D4)
    val LightDisabled = Color(0xFFC9BEB1)

    fun defaultAccentFor(isDark: Boolean): Color =
        if (isDark) DarkPrimaryAmber else LightPrimarySienna

    fun defaultSecondaryFor(isDark: Boolean): Color =
        if (isDark) DarkSecondaryGold else LightSecondaryCopper

    fun createSkin(
        isDark: Boolean,
        accentColor: Color = defaultAccentFor(isDark),
        accentSecondary: Color = defaultSecondaryFor(isDark),
        accentGlow: Color? = null,
        backgroundOverride: Color? = null,
        surfaceOverride: Color? = null,
        surfaceElevatedOverride: Color? = null,
        dividerOverride: Color? = null
    ): OniSkinTokens {
        val defaultAccent = defaultAccentFor(isDark)
        val glow = accentGlow ?: accentColor.copy(alpha = if (isDark) 0.45f else 0.24f)

        val colors = if (isDark) {
            val bg = backgroundOverride ?: DarkBackground
            val surf = surfaceOverride ?: DarkSurface
            val elev = surfaceElevatedOverride ?: DarkElevatedSurface
            val div = dividerOverride ?: DarkDivider
            OniColorTokens(
                primary = accentColor,
                onPrimary = Color(0xFF1A1009),
                primaryContainer = if (accentColor == defaultAccent) DarkSoftAmber else accentColor.copy(alpha = 0.24f),
                onPrimaryContainer = accentSecondary,
                background = bg,
                onBackground = DarkPrimaryText,
                surface = surf,
                onSurface = DarkPrimaryText,
                surfaceVariant = surf,
                onSurfaceVariant = DarkSecondaryText,
                surfaceElevated = elev,
                outline = div,
                outlineVariant = DarkOutlineVariant,
                error = Color(0xFFE56B55),
                onError = Color(0xFF1A0E0B),
                textPrimary = DarkPrimaryText,
                textSecondary = DarkSecondaryText,
                textTertiary = DarkTertiaryText,
                divider = div,
                disabled = DarkDisabled,
                accent = accentColor,
                accentSecondary = accentSecondary,
                accentGlow = glow,
                isDark = true
            )
        } else {
            val bg = backgroundOverride ?: LightBackground
            val surf = surfaceOverride ?: LightSurface
            val elev = surfaceElevatedOverride ?: LightElevatedSurface
            val div = dividerOverride ?: LightDivider
            OniColorTokens(
                primary = accentColor,
                onPrimary = Color(0xFFFFFBF7),
                primaryContainer = if (accentColor == defaultAccent) LightSoftApricot else accentColor.copy(alpha = 0.16f),
                onPrimaryContainer = if (accentColor == defaultAccent) Color(0xFF6E2C0B) else accentSecondary,
                background = bg,
                onBackground = LightPrimaryText,
                surface = surf,
                onSurface = LightPrimaryText,
                surfaceVariant = LightWarmWash,
                onSurfaceVariant = LightSecondaryText,
                surfaceElevated = elev,
                outline = div,
                outlineVariant = LightOutlineVariant,
                error = Color(0xFFB83E2B),
                onError = Color(0xFFFFFBF7),
                textPrimary = LightPrimaryText,
                textSecondary = LightSecondaryText,
                textTertiary = LightTertiaryText,
                divider = div,
                disabled = LightDisabled,
                accent = accentColor,
                accentSecondary = accentSecondary,
                accentGlow = glow,
                isDark = false
            )
        }

        // Crisp architectural hardware corners — visibly distinct from DefaultSkin's soft curves
        val shapes = OniShapeTokens(
            xs = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(6.dp),
            medium = RoundedCornerShape(8.dp),
            large = RoundedCornerShape(12.dp),
            xl = RoundedCornerShape(16.dp),
            xxl = RoundedCornerShape(22.dp),
            full = RoundedCornerShape(999.dp),
            button = RoundedCornerShape(8.dp),
            card = RoundedCornerShape(12.dp),
            listItem = RoundedCornerShape(8.dp),
            dialog = RoundedCornerShape(16.dp),
            bottomSheet = RoundedCornerShape(18.dp),
            artwork = RoundedCornerShape(10.dp),
            chip = RoundedCornerShape(6.dp),
            pill = RoundedCornerShape(999.dp)
        )

        // Editorial Serif headings paired with clean SansSerif body & crisp tracked labels.
        // lyricActive / lyricInactive keep identical 24sp/32sp metrics so auto-scroll never jumps.
        val typography = OniTypographyTokens(
            displayLarge = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                lineHeight = 36.sp,
                letterSpacing = (-0.6).sp
            ),
            displayMedium = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                letterSpacing = (-0.35).sp
            ),
            titleLarge = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                letterSpacing = (-0.15).sp
            ),
            titleMedium = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium,
                fontSize = 18.sp,
                lineHeight = 24.sp
            ),
            titleSmall = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                lineHeight = 22.sp
            ),
            bodyLarge = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                letterSpacing = 0.1.sp
            ),
            bodyMedium = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.15.sp
            ),
            bodySmall = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.2.sp
            ),
            labelLarge = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.4.sp
            ),
            labelMedium = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.7.sp
            ),
            caption = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.5.sp
            ),
            lyricActive = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                letterSpacing = (-0.25).sp
            ),
            lyricInactive = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                letterSpacing = (-0.25).sp
            )
        )

        val spacing = OniSpacingTokens.defaultSpacing()
        val elevation = OniElevationTokens(
            flat = 0.dp,
            subtle = 2.dp,
            raised = 3.dp,
            floating = 8.dp,
            shadowAlpha = 0.14f,
            ambientAlpha = 0.06f
        )

        val surfaces = OniSurfaceTokens(
            flat = OniSurfaceStyle(
                containerColor = colors.background,
                contentColor = colors.textPrimary,
                elevation = elevation.flat
            ),
            soft = OniSurfaceStyle(
                containerColor = colors.surface,
                contentColor = colors.textPrimary,
                borderStroke = BorderStroke(1.dp, colors.outline.copy(alpha = 0.85f)),
                elevation = elevation.flat
            ),
            elevated = OniSurfaceStyle(
                containerColor = colors.surfaceElevated,
                contentColor = colors.textPrimary,
                borderStroke = BorderStroke(1.dp, colors.outline.copy(alpha = 0.55f)),
                elevation = elevation.raised
            ),
            frosted = OniSurfaceStyle(
                containerColor = colors.surfaceElevated.copy(alpha = if (colors.isDark) 0.82f else 0.88f),
                contentColor = colors.textPrimary,
                borderStroke = BorderStroke(1.dp, colors.outline.copy(alpha = if (colors.isDark) 0.65f else 0.72f)),
                elevation = elevation.raised,
                alpha = if (colors.isDark) 0.82f else 0.88f
            )
        )

        val motion = OniMotionTokens.defaultMotion()

        val artwork = OniArtworkTokens(
            cornerRadius = 10.dp,
            shape = shapes.artwork,
            shadowElevation = 8.dp,
            glowAlpha = 0.26f,
            blurStrength = 16f,
            haloRadiusFactor = 0.88f,
            reflectionEnabled = false
        )

        // Tactile hardware deck transport controls (squircle Play/Pause + rounded-square keys)
        val playbackControls = OniPlaybackControlTokens(
            primaryControlSize = 68.dp,
            compactPrimaryControlSize = 54.dp,
            secondaryControlSize = 48.dp,
            tertiaryControlSize = 40.dp,
            primaryShape = RoundedCornerShape(18.dp),
            secondaryShape = RoundedCornerShape(12.dp),
            tertiaryShape = RoundedCornerShape(10.dp),
            primaryElevation = 6.dp,
            secondaryElevation = 0.dp,
            primaryActiveTint = colors.primary,
            primaryInactiveTint = colors.surfaceElevated,
            secondaryTint = colors.onSurface,
            tertiaryActiveTint = colors.primary,
            tertiaryInactiveTint = colors.onSurfaceVariant
        )

        val navigation = OniNavigationTokens(
            barHeight = 62.dp,
            shape = RoundedCornerShape(14.dp),
            elevation = 2.dp,
            marginHorizontal = 20.dp,
            marginBottom = 12.dp,
            indicatorShape = RoundedCornerShape(10.dp),
            selectedItemColor = colors.primary,
            unselectedItemColor = colors.onSurfaceVariant,
            indicatorColor = colors.primary.copy(alpha = if (colors.isDark) 0.20f else 0.14f)
        )

        val widgets = OniWidgetTokens(
            cornerRadius = 16.dp,
            innerCornerRadius = 10.dp,
            artworkAtmosphere = true,
            atmosphereStrength = if (isDark) 0.36f else 0.22f,
            heroScrimStrength = if (isDark) 0.92f else 0.86f,
            progressThickness = 3.dp,
            progressKnob = true,
            minTouchTarget = 40.dp
        )

        return OniSkinTokens(
            id = ID,
            name = NAME,
            colors = colors,
            typography = typography,
            shapes = shapes,
            spacing = spacing,
            elevation = elevation,
            surfaces = surfaces,
            motion = motion,
            artwork = artwork,
            playbackControls = playbackControls,
            navigation = navigation,
            widgets = widgets
        )
    }
}
