package com.example.data.playlist

import com.example.data.entity.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistCodecTest {

    private val library = listOf(
        SongEntity("1", "Aurora", "Lumen", "Sky", "Ambient", 240_000L, "/storage/emulated/0/Music/01_Aurora.flac", null),
        SongEntity("2", "Neon Drift", "Kairo", "Night", "Synth", 195_000L, "/storage/emulated/0/Music/Neon Drift.mp3", null),
        SongEntity("3", "Echoes", "Vela", "Tides", "Indie", 300_000L, "/sdcard/Music/Echoes.opus", null)
    )

    @Test
    fun m3u8RoundTripPreservesOrderAndMatchesLibrary() {
        val exported = PlaylistCodec.exportM3u8(library)
        assertTrue(exported.startsWith("#EXTM3U"))
        val parsed = PlaylistCodec.parsePlaylist(exported)
        assertEquals(3, parsed.size)
        val matched = PlaylistCodec.matchSongs(parsed, library)
        assertEquals(listOf("1", "2", "3"), matched.map { it.id })
    }

    @Test
    fun plsRoundTripPreservesOrderAndMatchesLibrary() {
        val exported = PlaylistCodec.exportPls(library)
        assertTrue(exported.startsWith("[playlist]"))
        assertTrue(exported.contains("NumberOfEntries=3"))
        val parsed = PlaylistCodec.parsePlaylist(exported)
        val matched = PlaylistCodec.matchSongs(parsed, library)
        assertEquals(listOf("1", "2", "3"), matched.map { it.id })
    }

    @Test
    fun m3uFallbackMatchesByFilenameOrTitleArtist() {
        val externalM3u = """
            #EXTM3U
            #EXTINF:195,Kairo - Neon Drift
            C:\Users\Me\Music\different_name.mp3
            #EXTINF:240,Lumen - Aurora
            /other/drive/01_Aurora.flac
        """.trimIndent()
        val parsed = PlaylistCodec.parseM3u(externalM3u)
        val matched = PlaylistCodec.matchSongs(parsed, library)
        assertEquals(listOf("2", "1"), matched.map { it.id })
    }
}
