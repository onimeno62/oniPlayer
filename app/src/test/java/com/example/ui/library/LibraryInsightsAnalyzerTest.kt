package com.example.ui.library

import com.example.data.entity.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryInsightsAnalyzerTest {
    private fun song(
        id: String,
        title: String = "Track",
        artist: String = "Artist",
        album: String = "Album",
        duration: Long = 180_000L,
        format: String = "MP3",
        art: String? = "content://art/1",
        lyrics: String? = "la la",
        path: String = "/music/$id.mp3"
    ) = SongEntity(
        id = id,
        title = title,
        artist = artist,
        album = album,
        genre = "Pop",
        duration = duration,
        filePath = path,
        albumArtUri = art,
        lyrics = lyrics,
        format = format
    )

    @Test
    fun analyzesLosslessSplitMissingMetadataAndDuplicates() {
        val songs = listOf(
            song("1", title = "Echo", artist = "Luna", duration = 200_000L, format = "FLAC", art = null, lyrics = null),
            song("2", title = "echo  ", artist = "luna", duration = 202_000L, format = "MP3"),
            song("3", title = "Echo", artist = "Luna", duration = 260_000L, format = "MP3"), // different edit, not duplicate
            song("4", title = "Solo", artist = "Unknown Artist", album = "Unknown Album", format = "WAV")
        )
        val report = LibraryInsightsAnalyzer.analyze(songs)

        assertEquals(4, report.totalTracks)
        assertEquals(2, report.losslessCount)
        assertEquals(2, report.lossyCount)
        assertEquals(1, report.missingArtworkSongs.size)
        assertEquals(1, report.missingLyricsCount)
        assertEquals(1, report.missingTagsSongs.size)
        assertEquals(1, report.duplicateGroups.size)
        assertTrue(report.duplicateGroups.first().songs.map { it.id }.containsAll(listOf("1", "2")))
    }
}
