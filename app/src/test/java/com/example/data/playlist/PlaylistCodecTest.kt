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

    @Test
    fun exportSanitizesEmbeddedNewlinesInMetadata() {
        val messy = listOf(
            SongEntity("10", "Line1\nLine2", "Art\r\nist", "Alb", "Pop", 120_000L, "/storage/emulated/0/Music/messy.mp3", null)
        )
        val m3u = PlaylistCodec.exportM3u8(messy)
        val m3uLines = m3u.lines().filter { it.isNotBlank() }
        assertEquals(3, m3uLines.size)

        val pls = PlaylistCodec.exportPls(messy)
        val plsLines = pls.lines().filter { it.isNotBlank() }
        assertEquals(6, plsLines.size)
    }

    @Test
    fun matchSongsDecodesFileUriAndSkipsAmbiguousTitleArtist() {
        val dupLibrary = library + listOf(
            SongEntity("4", "Echoes", "Vela", "Tides Live", "Indie", 310_000L, "/sdcard/Music/Echoes_Live.opus", null)
        )
        val m3u = """
            #EXTM3U
            #EXTINF:195,Kairo - Neon Drift
            file:///storage/emulated/0/Music/Neon%20Drift.mp3
            #EXTINF:300,Vela - Echoes
            /completely/different/unknown_copy.opus
        """.trimIndent()
        val parsed = PlaylistCodec.parseM3u(m3u)
        val matched = PlaylistCodec.matchSongs(parsed, dupLibrary)
        // file:// URI matches Neon Drift (id 2), ambiguous Echoes is NOT destructively guessed.
        assertEquals(listOf("2"), matched.map { it.id })
    }
}
