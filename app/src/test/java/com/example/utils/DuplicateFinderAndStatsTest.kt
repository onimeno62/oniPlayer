package com.example.utils

import com.example.data.entity.SongEntity
import com.example.ui.library.components.computeListeningStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DuplicateFinderAndStatsTest {

    private val dayMs = 24L * 60 * 60 * 1000

    private fun song(
        id: String,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        genre: String = "Rock",
        durationMs: Long = 200_000L,
        format: String = "MP3",
        bitrate: Int = 320,
        playCount: Int = 0,
        lastPlayed: Long = 0L
    ) = SongEntity(
        id = id,
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        duration = durationMs,
        filePath = "/music/$id.${format.lowercase()}",
        albumArtUri = null,
        format = format,
        bitrate = bitrate,
        playCount = playCount,
        lastPlayedTimestamp = lastPlayed
    )

    @Test
    fun duplicateFinder_groupsWithinToleranceAndSuggestsLosslessCopy() {
        val songs = listOf(
            song("mp3_copy", "Midnight City", "M83", durationMs = 243_000L, format = "MP3", bitrate = 320),
            song("flac_copy", "midnight city!", "M83", durationMs = 244_500L, format = "FLAC", bitrate = 1100),
            song("live_ver", "Midnight City", "M83", durationMs = 310_000L, format = "MP3", bitrate = 320)
        )

        val groups = DuplicateFinder.findDuplicates(songs)
        assertEquals(1, groups.size)
        val group = groups.first()
        assertEquals("flac_copy", group.suggestedKeepId)
        assertEquals(listOf("mp3_copy"), group.extraSongs.map { it.id })
    }

    @Test
    fun computeListeningStats_computesExtendedMetricsAndStreak() {
        val now = 100L * dayMs + 3_600_000L
        val songs = listOf(
            song("1", "Track A", artist = "Band 1", album = "LP 1", genre = "Indie", durationMs = 180_000L, playCount = 10, lastPlayed = now),
            song("2", "Track B", artist = "Band 1", album = "LP 1", genre = "Indie", durationMs = 180_000L, playCount = 5, lastPlayed = now - dayMs),
            song("3", "Track C", artist = "Band 2", album = "LP 2", genre = "Jazz", durationMs = 240_000L, playCount = 2, lastPlayed = now - 2 * dayMs),
            song("4", "Unplayed", artist = "Band 3", playCount = 0)
        )

        val stats = computeListeningStats(songs, now)
        assertNotNull(stats)
        assertEquals("Band 1", stats!!.topArtist)
        assertEquals("LP 1", stats.topAlbum)
        assertEquals("Indie", stats.topGenre)
        assertEquals(17, stats.totalPlays)
        assertEquals(3, stats.uniqueTracksPlayed)
        assertEquals("Track A (10)", stats.mostPlayedTrack)
        assertEquals(3, stats.tracksThisWeek)
        assertEquals(3, stats.currentStreakDays)
    }

    @Test
    fun computeListeningStats_returnsNullWhenNothingPlayed() {
        assertNull(computeListeningStats(listOf(song("1", "Fresh", playCount = 0))))
    }
}
