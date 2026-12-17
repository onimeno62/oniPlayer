package com.example.ui.search

import com.example.data.entity.ArtistSummaryEntity
import com.example.data.entity.PlaylistEntity
import com.example.data.entity.SongEntity
import com.example.ui.library.model.toAlbumUiModels
import com.example.ui.library.model.toArtistUiModels
import com.example.ui.library.model.toFolderUiModels
import com.example.ui.library.model.toGenreUiModels
import com.example.ui.library.model.toPlaylistUiModels
import com.example.ui.lyrics.LyricsHelper
import java.io.File

object SearchEngine {
    private val LOSSLESS_FORMATS = setOf("FLAC", "WAV", "ALAC", "AIFF", "APE", "WV", "DSD")
    private const val ONE_MINUTE_MS = 60_000L
    private const val THREE_MINUTES_MS = 180_000L
    private const val FIVE_MINUTES_MS = 300_000L
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun normalizeEpochMs(value: Long): Long =
        if (value in 1 until 100_000_000_000L) value * 1000L else value

    fun normalizedFormat(song: SongEntity): String {
        val raw = song.format.trim().uppercase()
        if (raw.isNotEmpty() && raw != "UNKNOWN") return raw
        val ext = song.filePath.substringAfterLast('.', "").trim().uppercase()
        return if (ext.isNotEmpty() && ext.length <= 6) ext else "AUDIO"
    }

    fun isLossless(song: SongEntity): Boolean =
        normalizedFormat(song) in LOSSLESS_FORMATS || song.bitrate > 320

    fun canonicalFolderPath(filePath: String): String = try {
        File(filePath).parentFile?.absolutePath ?: "Internal"
    } catch (_: Exception) {
        "Internal"
    }

    fun tokenize(query: String): List<String> =
        query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }

    fun matchesFilters(
        song: SongEntity,
        filters: SearchFilters,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!filters.format.equals("ALL", ignoreCase = true)) {
            if (!normalizedFormat(song).equals(filters.format, ignoreCase = true)) return false
        }

        when (filters.qualityTier) {
            QualityTier.ALL -> Unit
            QualityTier.LOSSLESS -> if (!isLossless(song)) return false
            QualityTier.HIGH -> if (!isLossless(song) && song.bitrate < 256) return false
            QualityTier.STANDARD -> if (isLossless(song) || song.bitrate <= 0 || song.bitrate >= 256) return false
        }

        when (filters.durationRange) {
            DurationRange.ALL -> Unit
            DurationRange.UNDER_1M -> if (song.duration >= ONE_MINUTE_MS) return false
            DurationRange.ONE_TO_3M -> if (song.duration < ONE_MINUTE_MS || song.duration > THREE_MINUTES_MS) return false
            DurationRange.THREE_TO_5M -> if (song.duration <= THREE_MINUTES_MS || song.duration > FIVE_MINUTES_MS) return false
            DurationRange.OVER_5M -> if (song.duration <= FIVE_MINUTES_MS) return false
        }

        if (filters.dateAddedRange != DateAddedRange.ALL) {
            val ageMs = (nowMs - normalizeEpochMs(song.dateAdded)).coerceAtLeast(0L)
            val maxAgeMs = when (filters.dateAddedRange) {
                DateAddedRange.TODAY -> DAY_MS
                DateAddedRange.THIS_WEEK -> 7L * DAY_MS
                DateAddedRange.THIS_MONTH -> 30L * DAY_MS
                DateAddedRange.THIS_YEAR -> 365L * DAY_MS
                DateAddedRange.ALL -> Long.MAX_VALUE
            }
            if (ageMs > maxAgeMs) return false
        }

        if (filters.minRating > 0 && song.rating < filters.minRating) return false
        if (filters.favoritesOnly && !song.isFavorite) return false
        if (filters.unplayedOnly && song.playCount > 0) return false

        when (filters.lyricsStatus) {
            LyricsStatus.ALL -> Unit
            LyricsStatus.HAS_LYRICS -> if (song.lyrics.isNullOrBlank()) return false
            LyricsStatus.MISSING_LYRICS -> if (!song.lyrics.isNullOrBlank()) return false
        }

        if (!filters.genreFilter.isNullOrBlank()) {
            val songGenre = song.displayGenre.ifBlank { "General" }
            if (!songGenre.equals(filters.genreFilter, ignoreCase = true)) return false
        }

        if (!filters.yearFilter.isNullOrBlank()) {
            val songYear = song.displayYear.trim()
            if (!songYear.equals(filters.yearFilter.trim(), ignoreCase = true)) return false
        }

        return true
    }

    fun scoreTrack(
        song: SongEntity,
        normalizedQuery: String,
        tokens: List<String>
    ): TrackSearchHit? {
        if (tokens.isEmpty()) {
            return TrackSearchHit(song = song, score = 0, matchedIn = emptySet())
        }

        val title = song.displayTitle.lowercase()
        val artist = song.displayArtist.lowercase()
        val album = song.displayAlbum.lowercase()
        val albumArtist = song.displayAlbumArtist.lowercase()
        val genre = song.displayGenre.lowercase()
        val composer = song.displayComposer.lowercase()
        val year = song.displayYear.lowercase()
        val comment = song.displayComment.lowercase()
        val path = song.filePath.lowercase()
        val format = normalizedFormat(song).lowercase()
        val lyrics = song.lyrics?.lowercase().orEmpty()

        var score = 0
        val matchedIn = linkedSetOf<String>()

        if (title == normalizedQuery) {
            score += 500
            matchedIn.add("Title")
        }

        for (token in tokens) {
            var tokenMatched = false

            if (title.startsWith(token)) {
                score += 180
                matchedIn.add("Title")
                tokenMatched = true
            } else if (title.contains(token)) {
                score += 100
                matchedIn.add("Title")
                tokenMatched = true
            }

            if (artist.startsWith(token)) {
                score += 110
                matchedIn.add("Artist")
                tokenMatched = true
            } else if (artist.contains(token)) {
                score += 75
                matchedIn.add("Artist")
                tokenMatched = true
            }

            if (albumArtist.contains(token)) {
                score += 65
                matchedIn.add("Album Artist")
                tokenMatched = true
            }

            if (album.startsWith(token)) {
                score += 80
                matchedIn.add("Album")
                tokenMatched = true
            } else if (album.contains(token)) {
                score += 60
                matchedIn.add("Album")
                tokenMatched = true
            }

            if (genre.contains(token)) {
                score += 40
                matchedIn.add("Genre")
                tokenMatched = true
            }

            if (composer.contains(token)) {
                score += 40
                matchedIn.add("Composer")
                tokenMatched = true
            }

            if (year.contains(token)) {
                score += 35
                matchedIn.add("Year")
                tokenMatched = true
            }

            if (path.contains(token) || format.contains(token) || comment.contains(token)) {
                score += 25
                matchedIn.add(if (format.contains(token)) "Format" else "File")
                tokenMatched = true
            }

            if (lyrics.isNotEmpty() && lyrics.contains(token)) {
                score += 15
                matchedIn.add("Lyrics")
                tokenMatched = true
            }

            if (!tokenMatched) return null
        }

        if (song.isFavorite) score += 4
        if (song.rating >= 4) score += 3

        return TrackSearchHit(song = song, score = score, matchedIn = matchedIn)
    }

    fun extractLyricMatch(
        song: SongEntity,
        tokens: List<String>,
        filters: SearchFilters
    ): LyricMatchHit? {
        val rawLyrics = song.lyrics?.takeIf { it.isNotBlank() } ?: return null

        val syncedLines = if (LyricsHelper.isSynced(rawLyrics)) {
            LyricsHelper.parseLrc(rawLyrics).filter { it.text.isNotBlank() }
        } else {
            emptyList()
        }

        if (tokens.isEmpty()) {
            if (filters.lyricsStatus == LyricsStatus.HAS_LYRICS) {
                val firstSynced = syncedLines.firstOrNull()
                if (firstSynced != null) {
                    return LyricMatchHit(song, firstSynced.text, firstSynced.timestampMs, 10)
                }
                val firstPlain = LyricsHelper.stripLrcTags(rawLyrics)
                    .lines()
                    .map { it.trim() }
                    .firstOrNull { it.isNotEmpty() }
                    ?: return null
                return LyricMatchHit(song, firstPlain, null, 10)
            }
            return null
        }

        val lowerLyrics = rawLyrics.lowercase()
        if (!tokens.all { lowerLyrics.contains(it) }) return null

        if (syncedLines.isNotEmpty()) {
            val exactLine = syncedLines.firstOrNull { line ->
                val lower = line.text.lowercase()
                tokens.all { lower.contains(it) }
            }
            if (exactLine != null) {
                return LyricMatchHit(song, exactLine.text, exactLine.timestampMs, 100)
            }
            val partialLine = syncedLines.firstOrNull { line ->
                val lower = line.text.lowercase()
                tokens.any { lower.contains(it) }
            }
            if (partialLine != null) {
                return LyricMatchHit(song, partialLine.text, partialLine.timestampMs, 60)
            }
        }

        val plainLines = LyricsHelper.stripLrcTags(rawLyrics)
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val exactPlain = plainLines.firstOrNull { line ->
            val lower = line.lowercase()
            tokens.all { lower.contains(it) }
        }
        if (exactPlain != null) {
            return LyricMatchHit(song, exactPlain, null, 90)
        }
        val partialPlain = plainLines.firstOrNull { line ->
            val lower = line.lowercase()
            tokens.any { lower.contains(it) }
        }
        return partialPlain?.let { LyricMatchHit(song, it, null, 50) }
    }

    fun sortTracks(
        hits: List<TrackSearchHit>,
        sortField: SearchSortField,
        ascending: Boolean
    ): List<TrackSearchHit> {
        val comparator: Comparator<TrackSearchHit> = when (sortField) {
            SearchSortField.RELEVANCE -> compareByDescending<TrackSearchHit> { it.score }
                .thenBy { it.song.displayTitle.lowercase() }
            SearchSortField.TITLE -> compareBy { it.song.displayTitle.lowercase() }
            SearchSortField.ARTIST -> compareBy<TrackSearchHit> { it.song.displayArtist.lowercase() }
                .thenBy { it.song.displayTitle.lowercase() }
            SearchSortField.ALBUM -> compareBy<TrackSearchHit> { it.song.displayAlbum.lowercase() }
                .thenBy { it.song.displayTitle.lowercase() }
            SearchSortField.PLAY_COUNT -> compareBy<TrackSearchHit> { it.song.playCount }
                .thenBy { it.song.displayTitle.lowercase() }
            SearchSortField.DURATION -> compareBy<TrackSearchHit> { it.song.duration }
                .thenBy { it.song.displayTitle.lowercase() }
            SearchSortField.DATE_ADDED -> compareBy<TrackSearchHit> { normalizeEpochMs(it.song.dateAdded) }
                .thenBy { it.song.displayTitle.lowercase() }
            SearchSortField.RATING -> compareBy<TrackSearchHit> { it.song.rating }
                .thenBy { it.song.displayTitle.lowercase() }
        }

        val sorted = hits.sortedWith(comparator)
        return if (sortField == SearchSortField.RELEVANCE) {
            if (ascending) sorted else sorted.reversed()
        } else {
            if (ascending) sorted else sorted.reversed()
        }
    }

    fun buildFacets(songs: List<SongEntity>): LibraryFacets {
        val formats = songs
            .groupingBy { normalizedFormat(it) }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }

        val topGenres = songs
            .map { it.displayGenre.ifBlank { "General" } }
            .filter { !it.equals("Unknown Genre", ignoreCase = true) && !it.equals("Local Audio", ignoreCase = true) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(8)
            .map { it.key to it.value }

        val topYears = songs
            .map { it.displayYear.trim() }
            .filter { it.isNotEmpty() && it != "0" }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.key }
            .take(8)
            .map { it.key to it.value }

        return LibraryFacets(
            totalSongs = songs.size,
            formats = formats,
            topGenres = topGenres,
            topYears = topYears,
            losslessCount = songs.count(::isLossless),
            withLyricsCount = songs.count { !it.lyrics.isNullOrBlank() }
        )
    }

    fun search(
        songs: List<SongEntity>,
        playlists: List<PlaylistEntity>,
        artistSummaries: List<ArtistSummaryEntity>,
        query: String,
        filters: SearchFilters,
        sortField: SearchSortField = SearchSortField.RELEVANCE,
        sortAscending: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): SearchResults {
        val normalizedQuery = query.trim().lowercase()
        val tokens = tokenize(query)
        val hasFilters = filters.hasActiveFilters()

        if (tokens.isEmpty() && !hasFilters) {
            return SearchResults()
        }

        val filteredSongs = if (hasFilters) {
            songs.filter { matchesFilters(it, filters, nowMs) }
        } else {
            songs
        }

        val trackHits = filteredSongs.mapNotNull { song ->
            scoreTrack(song, normalizedQuery, tokens)
        }
        val sortedTracks = sortTracks(trackHits, sortField, sortAscending)

        val lyricMatches = filteredSongs
            .mapNotNull { song -> extractLyricMatch(song, tokens, filters) }
            .sortedWith(compareByDescending<LyricMatchHit> { it.score }.thenBy { it.song.displayTitle.lowercase() })

        // Derive group categories from the filtered songs (if filters are active) so filters compose consistently,
        // and filter group labels by tokens when query is provided.
        val sourceForGroups = if (hasFilters) filteredSongs else songs

        val albums = sourceForGroups.toAlbumUiModels().filter { album ->
            tokens.isEmpty() || tokens.all { t ->
                album.title.lowercase().contains(t) || album.artist.lowercase().contains(t)
            }
        }

        val artists = sourceForGroups.toArtistUiModels(artistSummaries).filter { artist ->
            tokens.isEmpty() || tokens.all { t -> artist.name.lowercase().contains(t) }
        }

        val albumArtists = sourceForGroups
            .filter { it.displayAlbumArtist.isNotBlank() }
            .groupBy { it.displayAlbumArtist.trim() }
            .map { (name, groupSongs) ->
                val duration = groupSongs.sumOf { it.duration }
                val art = groupSongs.firstNotNullOfOrNull { it.albumArtUri?.takeIf { uri -> uri.isNotBlank() } }
                FacetGroupHit(
                    key = name,
                    title = name,
                    subtitle = "${groupSongs.size} ${if (groupSongs.size == 1) "track" else "tracks"}",
                    songCount = groupSongs.size,
                    totalDurationMs = duration,
                    artworkUri = art,
                    songs = groupSongs
                )
            }
            .filter { group -> tokens.isEmpty() || tokens.all { t -> group.title.lowercase().contains(t) } }
            .sortedBy { it.title.lowercase() }

        val folders = sourceForGroups.toFolderUiModels().filter { folder ->
            tokens.isEmpty() || tokens.all { t ->
                folder.displayName.lowercase().contains(t) || folder.folderPath.lowercase().contains(t)
            }
        }

        val genres = sourceForGroups.toGenreUiModels().filter { genre ->
            tokens.isEmpty() || tokens.all { t -> genre.genre.lowercase().contains(t) }
        }

        val composers = sourceForGroups
            .filter { it.displayComposer.isNotBlank() }
            .groupBy { it.displayComposer.trim() }
            .map { (composer, groupSongs) ->
                val duration = groupSongs.sumOf { it.duration }
                val art = groupSongs.firstNotNullOfOrNull { it.albumArtUri?.takeIf { uri -> uri.isNotBlank() } }
                FacetGroupHit(
                    key = composer,
                    title = composer,
                    subtitle = "${groupSongs.size} ${if (groupSongs.size == 1) "track" else "tracks"}",
                    songCount = groupSongs.size,
                    totalDurationMs = duration,
                    artworkUri = art,
                    songs = groupSongs
                )
            }
            .filter { group -> tokens.isEmpty() || tokens.all { t -> group.title.lowercase().contains(t) } }
            .sortedBy { it.title.lowercase() }

        val years = sourceForGroups
            .filter { it.displayYear.isNotBlank() && it.displayYear.trim() != "0" }
            .groupBy { it.displayYear.trim() }
            .map { (year, groupSongs) ->
                val duration = groupSongs.sumOf { it.duration }
                val art = groupSongs.firstNotNullOfOrNull { it.albumArtUri?.takeIf { uri -> uri.isNotBlank() } }
                FacetGroupHit(
                    key = year,
                    title = year,
                    subtitle = "${groupSongs.size} ${if (groupSongs.size == 1) "track" else "tracks"}",
                    songCount = groupSongs.size,
                    totalDurationMs = duration,
                    artworkUri = art,
                    songs = groupSongs
                )
            }
            .filter { group -> tokens.isEmpty() || tokens.all { t -> group.title.lowercase().contains(t) } }
            .sortedByDescending { it.title }

        val filteredPlaylistModels = playlists.toPlaylistUiModels(songs).filter { playlist ->
            val allowedByFilter = if (hasFilters) {
                val filteredIds = filteredSongs.mapTo(HashSet()) { it.id }
                playlist.songIds.any { it in filteredIds }
            } else {
                true
            }
            allowedByFilter && (tokens.isEmpty() || tokens.all { t -> playlist.name.lowercase().contains(t) })
        }

        return SearchResults(
            tracks = sortedTracks,
            albums = albums,
            artists = artists,
            albumArtists = albumArtists,
            folders = folders,
            genres = genres,
            composers = composers,
            years = years,
            playlists = filteredPlaylistModels,
            lyricMatches = lyricMatches
        )
    }
}
