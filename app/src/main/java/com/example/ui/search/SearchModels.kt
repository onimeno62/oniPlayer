package com.example.ui.search

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.entity.SongEntity
import com.example.ui.library.model.AlbumUiModel
import com.example.ui.library.model.ArtistUiModel
import com.example.ui.library.model.FolderUiModel
import com.example.ui.library.model.GenreUiModel
import com.example.ui.library.model.PlaylistUiModel

enum class SearchScope(val label: String, val icon: ImageVector) {
    ALL("All", Icons.Default.AllInclusive),
    TRACKS("Tracks", Icons.Default.MusicNote),
    ALBUMS("Albums", Icons.Default.Album),
    ARTISTS("Artists", Icons.Default.Person),
    ALBUM_ARTISTS("Album Artists", Icons.Default.Groups),
    FOLDERS("Folders", Icons.Default.Folder),
    GENRES("Genres", Icons.Default.Category),
    COMPOSERS("Composers", Icons.Default.EditNote),
    YEARS("Years", Icons.Default.DateRange),
    PLAYLISTS("Playlists", Icons.AutoMirrored.Filled.QueueMusic),
    LYRICS("Lyrics", Icons.Default.Lyrics)
}

enum class QualityTier(val label: String) {
    ALL("Any Quality"),
    LOSSLESS("Lossless"),
    HIGH("High (256+ kbps)"),
    STANDARD("Standard (< 256 kbps)")
}

enum class DurationRange(val label: String) {
    ALL("Any Length"),
    UNDER_1M("< 1 min"),
    ONE_TO_3M("1–3 min"),
    THREE_TO_5M("3–5 min"),
    OVER_5M("> 5 min")
}

enum class DateAddedRange(val label: String) {
    ALL("Any Date"),
    TODAY("Today"),
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month"),
    THIS_YEAR("This Year")
}

enum class LyricsStatus(val label: String) {
    ALL("Any Lyrics"),
    HAS_LYRICS("Has Lyrics"),
    MISSING_LYRICS("Missing Lyrics")
}

enum class SearchSortField(val label: String) {
    RELEVANCE("Relevance"),
    TITLE("Title"),
    ARTIST("Artist"),
    ALBUM("Album"),
    PLAY_COUNT("Play Count"),
    DURATION("Duration"),
    DATE_ADDED("Date Added"),
    RATING("Rating")
}

data class SearchFilters(
    val format: String = "ALL",
    val qualityTier: QualityTier = QualityTier.ALL,
    val durationRange: DurationRange = DurationRange.ALL,
    val dateAddedRange: DateAddedRange = DateAddedRange.ALL,
    val minRating: Int = 0,
    val favoritesOnly: Boolean = false,
    val lyricsStatus: LyricsStatus = LyricsStatus.ALL,
    val unplayedOnly: Boolean = false,
    val genreFilter: String? = null,
    val yearFilter: String? = null
) {
    fun activeCount(): Int {
        var count = 0
        if (!format.equals("ALL", ignoreCase = true)) count++
        if (qualityTier != QualityTier.ALL) count++
        if (durationRange != DurationRange.ALL) count++
        if (dateAddedRange != DateAddedRange.ALL) count++
        if (minRating > 0) count++
        if (favoritesOnly) count++
        if (lyricsStatus != LyricsStatus.ALL) count++
        if (unplayedOnly) count++
        if (!genreFilter.isNullOrBlank()) count++
        if (!yearFilter.isNullOrBlank()) count++
        return count
    }

    fun hasActiveFilters(): Boolean = activeCount() > 0
}

data class TrackSearchHit(
    val song: SongEntity,
    val score: Int,
    val matchedIn: Set<String>
)

data class LyricMatchHit(
    val song: SongEntity,
    val snippet: String,
    val timestampMs: Long?,
    val score: Int
)

data class FacetGroupHit(
    val key: String,
    val title: String,
    val subtitle: String,
    val songCount: Int,
    val totalDurationMs: Long,
    val artworkUri: String?,
    val songs: List<SongEntity>
)

data class LibraryFacets(
    val totalSongs: Int = 0,
    val formats: List<Pair<String, Int>> = emptyList(),
    val topGenres: List<Pair<String, Int>> = emptyList(),
    val topYears: List<Pair<String, Int>> = emptyList(),
    val losslessCount: Int = 0,
    val withLyricsCount: Int = 0
)

data class SearchResults(
    val tracks: List<TrackSearchHit> = emptyList(),
    val albums: List<AlbumUiModel> = emptyList(),
    val artists: List<ArtistUiModel> = emptyList(),
    val albumArtists: List<FacetGroupHit> = emptyList(),
    val folders: List<FolderUiModel> = emptyList(),
    val genres: List<GenreUiModel> = emptyList(),
    val composers: List<FacetGroupHit> = emptyList(),
    val years: List<FacetGroupHit> = emptyList(),
    val playlists: List<PlaylistUiModel> = emptyList(),
    val lyricMatches: List<LyricMatchHit> = emptyList()
) {
    val totalResultCount: Int
        get() = tracks.size + albums.size + artists.size + albumArtists.size +
            folders.size + genres.size + composers.size + years.size +
            playlists.size + lyricMatches.size

    fun countFor(scope: SearchScope): Int = when (scope) {
        SearchScope.ALL -> totalResultCount
        SearchScope.TRACKS -> tracks.size
        SearchScope.ALBUMS -> albums.size
        SearchScope.ARTISTS -> artists.size
        SearchScope.ALBUM_ARTISTS -> albumArtists.size
        SearchScope.FOLDERS -> folders.size
        SearchScope.GENRES -> genres.size
        SearchScope.COMPOSERS -> composers.size
        SearchScope.YEARS -> years.size
        SearchScope.PLAYLISTS -> playlists.size
        SearchScope.LYRICS -> lyricMatches.size
    }
}
