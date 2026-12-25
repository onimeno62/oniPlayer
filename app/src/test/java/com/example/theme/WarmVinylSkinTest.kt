package com.example.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DefaultSkin
import com.example.ui.theme.OniSkinDefinition
import com.example.ui.theme.OniSkinRegistry
import com.example.ui.theme.WarmVinylSkin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WarmVinylSkinTest {

    @Test
    fun registry_exposesDefaultAndWarmVinylAndNormalizesUnknown() {
        val ids = OniSkinRegistry.all.map { it.id }
        assertTrue(ids.contains(DefaultSkin.ID))
        assertTrue(ids.contains(WarmVinylSkin.ID))

        assertEquals(WarmVinylSkin.ID, OniSkinRegistry.normalizeId(WarmVinylSkin.ID))
        assertEquals(DefaultSkin.ID, OniSkinRegistry.normalizeId("non_existent_skin"))
        assertEquals(DefaultSkin.ID, OniSkinRegistry.normalizeId(null))

        val resolved: OniSkinDefinition = OniSkinRegistry.createSkin(WarmVinylSkin.ID, isDark = true)
        assertEquals(WarmVinylSkin.ID, resolved.id)
        assertEquals(WarmVinylSkin.NAME, resolved.name)
    }

    @Test
    fun warmVinyl_tokensDifferFromDefaultSkinInDarkAndLightModes() {
        val defaultDark = DefaultSkin.createSkin(isDark = true)
        val vinylDark = WarmVinylSkin.createSkin(isDark = true)

        assertNotEquals(defaultDark.colors.background, vinylDark.colors.background)
        assertNotEquals(defaultDark.colors.primary, vinylDark.colors.primary)
        assertEquals(WarmVinylSkin.DarkBackground, vinylDark.colors.background)
        assertEquals(WarmVinylSkin.DarkPrimaryAmber, vinylDark.colors.primary)
        assertEquals(FontFamily.Serif, vinylDark.typography.titleLarge.fontFamily)
        assertNotEquals(defaultDark.playbackControls.primaryShape, vinylDark.playbackControls.primaryShape)
        assertEquals(10.dp, vinylDark.artwork.cornerRadius)
        assertTrue(vinylDark.colors.isDark)

        val defaultLight = DefaultSkin.createSkin(isDark = false)
        val vinylLight = WarmVinylSkin.createSkin(isDark = false)

        assertNotEquals(defaultLight.colors.background, vinylLight.colors.background)
        assertNotEquals(defaultLight.colors.primary, vinylLight.colors.primary)
        assertEquals(WarmVinylSkin.LightBackground, vinylLight.colors.background)
        assertEquals(WarmVinylSkin.LightPrimarySienna, vinylLight.colors.primary)
        assertEquals(false, vinylLight.colors.isDark)
    }

    @Test
    fun warmVinyl_lyricRolesKeepIdenticalMetricsForStableScroll() {
        val skin = WarmVinylSkin.createSkin(isDark = true)
        assertEquals(skin.typography.lyricActive.fontSize, skin.typography.lyricInactive.fontSize)
        assertEquals(skin.typography.lyricActive.lineHeight, skin.typography.lyricInactive.lineHeight)
        assertEquals(FontFamily.Serif, skin.typography.lyricActive.fontFamily)
        assertEquals(FontFamily.Serif, skin.typography.lyricInactive.fontFamily)
    }
}
