package com.example.ui.search

import com.example.data.entity.PlaylistEntity
import com.example.data.entity.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SearchEngineTest {

    private fun song(
        id: String,
        title: String,
        artist: String = "Default Artist",
        album: String = "Default Album",
        genre: String = "Rock",
        duration: Long = 180_000L,
        filePath: String = "/storage/Music/$id.mp3",
        lyrics: String? = null,
        playCount: Int = 0,
        isFavorite: Boolean = false,
        albumArtist: String = "",
        composer: String = "",
        year: String = "",
        rating: Int = 0,
        dateAdded: Long = 1_700_000_000_000L,
        bitrate: Int = 320,
        format: String = "MP3",
        customTitle: String? = null
    ) = SongEntity(
        id = id,
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        duration = duration,
        filePath = filePath,
        albumArtUri = null,
        lyrics = lyrics,
        playCount = playCount,
        isFavorite = isFavorite,
        albumArtist = albumArtist,
        composer = composer,
        year = year,
        rating = rating,
        dateAdded = dateAdded,
        bitrate = bitrate,
        format = format,
        customTitle = customTitle
    )

    @Test
    fun scoreTrack_ranksTitleAboveArtistAboveLyricsAndRespectsTokens() {
        val nowMs = 1_700_000_000_000L
        val titleHit = song(id = "1", title = "Neon Skyline", artist = "Aurora", dateAdded = nowMs)
        val artistHit = song(id = "2", title = "Midnight Drive", artist = "Neon Pulse", dateAdded = nowMs)
        val lyricHit = song(
            id = "3",
            title = "Quiet Harbor",
            artist = "Seafoam",
            lyrics = "[00:12.50] Walking under neon rain\n[00:16.00] Skyline glowing bright",
            dateAdded = nowMs
        )
        val customTitleHit = song(
            id = "4",
            title = "track_04_final",
            customTitle = "Neon",
            artist = "Indie Wave",
            dateAdded = nowMs
        )
        val nonMatch = song(id = "5", title = "Acoustic Breeze", artist = "Folk Trio", dateAdded = nowMs)

        val results = SearchEngine.search(
            songs = listOf(lyricHit, artistHit, titleHit, customTitleHit, nonMatch),
            playlists = emptyList(),
            artistSummaries = emptyList(),
            query = "neon",
            filters = SearchFilters(),
            sortField = SearchSortField.RELEVANCE,
            sortAscending = true,
            nowMs = nowMs
        )

        val rankedIds = results.tracks.map { it.song.id }
        assertEquals(listOf("4", "1", "2", "3"), rankedIds)
        assertTrue(results.tracks.first().matchedIn.contains("Title"))
        assertFalse(rankedIds.contains("5"))
    }

    @Test
    fun search_disambiguatesDuplicateLeafFolderNamesByCanonicalPath() {
        val rockA = song(id = "1", title = "Track A", filePath = "/storage/Music/Rock/a.mp3")
        val rockB = song(id = "2", title = "Track B", filePath = "/storage/Downloads/Rock/b.mp3")

        val results = SearchEngine.search(
            songs = listOf(rockA, rockB),
            playlists = emptyList(),
            artistSummaries = emptyList(),
            query = "rock",
            filters = SearchFilters()
        )

        assertEquals(2, results.folders.size)
        assertEquals(setOf("Rock"), results.folders.map { it.displayName }.toSet())
        assertNotEquals(results.folders[0].folderPath, results.folders[1].folderPath)
    }

    @Test
    fun matchesFilters_enforcesLosslessQualityDurationDateRatingFavoriteLyricsGenreAndYear() {
        val nowMs = 1_700_000_000_000L
        val flacFavorite = song(
            id = "flac",
            title = "Audiophile Master",
            genre = "Jazz",
            year = "2024",
            duration = 240_000L, // 4 min -> THREE_TO_5M
            filePath = "/storage/Music/master.flac",
            format = "FLAC",
            bitrate = 1411,
            rating = 5,
            isFavorite = true,
            playCount = 0,
            lyrics = "[00:05.00] Brass and twilight",
            dateAdded = nowMs - 2 * 24 * 60 * 60 * 1000L // 2 days ago
        )
        val mp3Standard = song(
            id = "mp3",
            title = "Radio Cut",
            genre = "Jazz",
            year = "2024",
            duration = 240_000L,
            format = "MP3",
            bitrate = 192,
            rating = 5,
            isFavorite = true,
            playCount = 0,
            lyrics = "Some text",
            dateAdded = nowMs - 2 * 24 * 60 * 60 * 1000L
        )
        val oldFlac = flacFavorite.copy(
            id = "old",
            dateAdded = nowMs - 90L * 24 * 60 * 60 * 1000L
        )
        val playedFlac = flacFavorite.copy(id = "played", playCount = 3)

        val filters = SearchFilters(
            format = "FLAC",
            qualityTier = QualityTier.LOSSLESS,
            durationRange = DurationRange.THREE_TO_5M,
            dateAddedRange = DateAddedRange.THIS_WEEK,
            minRating = 4,
            favoritesOnly = true,
            lyricsStatus = LyricsStatus.HAS_LYRICS,
            unplayedOnly = true,
            genreFilter = "Jazz",
            yearFilter = "2024"
        )

        val songs = listOf(flacFavorite, mp3Standard, oldFlac, playedFlac)
        val matched = songs.filter { SearchEngine.matchesFilters(it, filters, nowMs) }
        assertEquals(listOf("flac"), matched.map { it.id })

        // Standard bitrate check (< 256 kbps non-lossless)
        val standardOnly = SearchFilters(qualityTier = QualityTier.STANDARD)
        assertTrue(SearchEngine.matchesFilters(mp3Standard, standardOnly, nowMs))
        assertFalse(SearchEngine.matchesFilters(flacFavorite, standardOnly, nowMs))
    }

    @Test
    fun extractLyricMatch_returnsSyncedTimestampAndPlainLineSnippets() {
        val synced = song(
            id = "s1",
            title = "Synced Tune",
            lyrics = "[00:05.00] Intro verse\n[00:42.50] Chasing the golden horizon"
        )
        val plain = song(
            id = "s2",
            title = "Plain Tune",
            lyrics = "Morning mist\nChasing the golden sun"
        )

        val results = SearchEngine.search(
            songs = listOf(synced, plain),
            playlists = emptyList(),
            artistSummaries = emptyList(),
            query = "golden horizon",
            filters = SearchFilters()
        )

        assertEquals(1, results.lyricMatches.size)
        val hit = results.lyricMatches.first()
        assertEquals("s1", hit.song.id)
        assertEquals("Chasing the golden horizon", hit.snippet)
        assertEquals(42_500L, hit.timestampMs)

        // Filter-only HAS_LYRICS preview also surfaces first lyric line without query tokens
        val filterResults = SearchEngine.search(
            songs = listOf(synced, plain),
            playlists = emptyList(),
            artistSummaries = emptyList(),
            query = "",
            filters = SearchFilters(lyricsStatus = LyricsStatus.HAS_LYRICS)
        )
        assertEquals(2, filterResults.lyricMatches.size)
        assertNotNull(filterResults.lyricMatches.first { it.song.id == "s1" }.timestampMs)
    }

    @Test
    fun sortTracks_andFacets_computeExpectedOrderingAndCounts() {
        val s1 = song(
            id = "1",
            title = "Bravo",
            genre = "Synthwave",
            year = "2022",
            duration = 120_000L,
            playCount = 12,
            rating = 3,
            format = "MP3",
            bitrate = 320,
            lyrics = "Line 1"
        )
        val s2 = song(
            id = "2",
            title = "Alpha",
            genre = "Synthwave",
            year = "2024",
            duration = 300_000L,
            playCount = 2,
            rating = 5,
            format = "FLAC",
            bitrate = 1411,
            lyrics = null
        )
        val s3 = song(
            id = "3",
            title = "Charlie",
            genre = "Jazz",
            year = "2024",
            duration = 210_000L,
            playCount = 8,
            rating = 4,
            format = "WAV",
            bitrate = 1411,
            lyrics = "[00:01.00] Hello"
        )

        val playlist = PlaylistEntity(
            id = "p1",
            name = "Night Synth Mix",
            songIdsJson = """["1","2"]"""
        )

        val titleAsc = SearchEngine.search(
            songs = listOf(s1, s2, s3),
            playlists = listOf(playlist),
            artistSummaries = emptyList(),
            query = "",
            filters = SearchFilters(genreFilter = "Synthwave"),
            sortField = SearchSortField.TITLE,
            sortAscending = true
        )
        assertEquals(listOf("2", "1"), titleAsc.tracks.map { it.song.id })
        assertEquals(listOf("p1"), titleAsc.playlists.map { it.id })

        val playCountDesc = SearchEngine.search(
            songs = listOf(s1, s2, s3),
            playlists = emptyList(),
            artistSummaries = emptyList(),
            query = "a",
            filters = SearchFilters(),
            sortField = SearchSortField.PLAY_COUNT,
            sortAscending = false
        )
        assertEquals(listOf("1", "3", "2"), playCountDesc.tracks.map { it.song.id })

        val ratingDesc = SearchEngine.search(
            songs = listOf(s1, s2, s3),
            playlists = emptyList(),
            artistSummaries = emptyList(),
            query = "a",
            filters = SearchFilters(),
            sortField = SearchSortField.RATING,
            sortAscending = false
        )
        assertEquals(listOf("2", "3", "1"), ratingDesc.tracks.map { it.song.id })

        val durationAsc = SearchEngine.search(
            songs = listOf(s1, s2, s3),
            playlists = emptyList(),
            artistSummaries = emptyList(),
            query = "a",
            filters = SearchFilters(),
            sortField = SearchSortField.DURATION,
            sortAscending = true
        )
        assertEquals(listOf("1", "3", "2"), durationAsc.tracks.map { it.song.id })

        val facets = SearchEngine.buildFacets(listOf(s1, s2, s3))
        assertEquals(3, facets.totalSongs)
        assertEquals(2, facets.losslessCount)
        assertEquals(2, facets.withLyricsCount)
        assertEquals("Synthwave" to 2, facets.topGenres.first())
        assertEquals("2024" to 2, facets.topYears.first())
    }
}
