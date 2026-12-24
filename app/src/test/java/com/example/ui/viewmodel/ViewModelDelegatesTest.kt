package com.example.ui.viewmodel

import com.example.ui.theme.OniTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ViewModelDelegatesTest {

    @Test
    fun resolveTheme_mapsAllOptionsAndFallback() {
        assertEquals(OniTheme.AERO_LIGHT, AppearancePreferencesDelegate.resolveTheme("Light", isSystemDark = true))
        assertEquals(OniTheme.CLASSIC_DARK, AppearancePreferencesDelegate.resolveTheme("Dark", isSystemDark = false))
        assertEquals(OniTheme.COSMIC_OBSIDIAN, AppearancePreferencesDelegate.resolveTheme("AMOLED", isSystemDark = false))
        assertEquals(
            OniTheme.CLASSIC_DARK,
            AppearancePreferencesDelegate.resolveTheme("Follow System", isSystemDark = true)
        )
        assertEquals(
            OniTheme.AERO_LIGHT,
            AppearancePreferencesDelegate.resolveTheme("Follow System", isSystemDark = false)
        )
        assertEquals(
            OniTheme.CLASSIC_DARK,
            AppearancePreferencesDelegate.resolveTheme("UnknownOption", isSystemDark = false)
        )
    }

    @Test
    fun parsePlaylistIds_handlesValidBlankAndMalformedJson() {
        assertEquals(
            listOf("song_1", "song_2", "song_3"),
            PlaylistAndEqDelegate.parsePlaylistIds("""["song_1","song_2","song_3"]""")
        )
        assertTrue(PlaylistAndEqDelegate.parsePlaylistIds(null).isEmpty())
        assertTrue(PlaylistAndEqDelegate.parsePlaylistIds("").isEmpty())
        assertTrue(PlaylistAndEqDelegate.parsePlaylistIds("   ").isEmpty())
        assertTrue(PlaylistAndEqDelegate.parsePlaylistIds("not valid json").isEmpty())
        assertTrue(PlaylistAndEqDelegate.parsePlaylistIds("""{"id":"not_an_array"}""").isEmpty())
    }
}
