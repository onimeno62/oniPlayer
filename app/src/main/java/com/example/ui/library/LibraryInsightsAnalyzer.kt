package com.example.ui.library

import com.example.data.entity.SongEntity
import java.util.Locale

data class DuplicateGroup(
    val key: String,
    val title: String,
    val artist: String,
    val songs: List<SongEntity>
)

data class LibraryInsightsReport(
    val totalTracks: Int,
    val totalDurationMs: Long,
    val albumCount: Int,
    val artistCount: Int,
    val losslessCount: Int,
    val lossyCount: Int,
    val codecBreakdown: List<Pair<String, Int>>,
    val missingArtworkSongs: List<SongEntity>,
    val missingLyricsCount: Int,
    val missingTagsSongs: List<SongEntity>,
    val duplicateGroups: List<DuplicateGroup>
)

object LibraryInsightsAnalyzer {
    private val losslessExtensions = setOf("FLAC", "WAV", "ALAC", "AIFF", "DSF", "DFF", "APE")

    fun analyze(songs: List<SongEntity>): LibraryInsightsReport {
        val totalDurationMs = songs.sumOf { it.duration.coerceAtLeast(0L) }
        val albums = songs.map { it.displayAlbum.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() && it != "unknown album" }.toSet()
        val artists = songs.map { it.displayArtist.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() && it != "unknown artist" }.toSet()

        val codecMap = mutableMapOf<String, Int>()
        var losslessCount = 0
        var lossyCount = 0
        val missingArt = mutableListOf<SongEntity>()
        var missingLyrics = 0
        val missingTags = mutableListOf<SongEntity>()

        for (song in songs) {
            val fmt = normalizedFormat(song)
            codecMap[fmt] = (codecMap[fmt] ?: 0) + 1
            if (fmt in losslessExtensions) losslessCount++ else lossyCount++

            if (song.albumArtUri.isNullOrBlank()) missingArt.add(song)
            if (song.lyrics.isNullOrBlank()) missingLyrics++
            if (isMissingCoreTags(song)) missingTags.add(song)
        }

        val codecBreakdown = codecMap.entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }

        return LibraryInsightsReport(
            totalTracks = songs.size,
            totalDurationMs = totalDurationMs,
            albumCount = albums.size,
            artistCount = artists.size,
            losslessCount = losslessCount,
            lossyCount = lossyCount,
            codecBreakdown = codecBreakdown,
            missingArtworkSongs = missingArt,
            missingLyricsCount = missingLyrics,
            missingTagsSongs = missingTags,
            duplicateGroups = findDuplicates(songs)
        )
    }

    /**
     * Read-only duplicate detector grouping tracks with matching normalized title + artist
     * and durations within ±3 seconds. Never deletes or modifies files automatically.
     */
    fun findDuplicates(songs: List<SongEntity>): List<DuplicateGroup> {
        val byTitleArtist = songs.groupBy { song ->
            val t = song.displayTitle.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
            val a = song.displayArtist.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
            "$t||$a"
        }

        val groups = mutableListOf<DuplicateGroup>()
        for ((key, candidates) in byTitleArtist) {
            if (candidates.size < 2) continue
            val sorted = candidates.sortedBy { it.duration }
            val cluster = mutableListOf<SongEntity>()
            for (song in sorted) {
                if (cluster.isEmpty() || kotlin.math.abs(song.duration - cluster.last().duration) <= 3_000L) {
                    cluster.add(song)
                } else {
                    if (cluster.size >= 2) {
                        val first = cluster.first()
                        groups.add(DuplicateGroup(key + "_" + first.duration, first.displayTitle, first.displayArtist, cluster.toList()))
                    }
                    cluster.clear()
                    cluster.add(song)
                }
            }
            if (cluster.size >= 2) {
                val first = cluster.first()
                groups.add(DuplicateGroup(key + "_" + first.duration, first.displayTitle, first.displayArtist, cluster.toList()))
            }
        }
        return groups.sortedByDescending { it.songs.size }
    }

    fun normalizedFormat(song: SongEntity): String {
        val fmt = song.format.trim().uppercase(Locale.US)
        if (fmt.isNotEmpty() && fmt != "LOCAL") return fmt
        val ext = song.filePath.substringAfterLast('.', "").trim().uppercase(Locale.US)
        return ext.ifEmpty { "AUDIO" }
    }

    private fun isMissingCoreTags(song: SongEntity): Boolean {
        val artist = song.displayArtist.trim().lowercase(Locale.ROOT)
        val album = song.displayAlbum.trim().lowercase(Locale.ROOT)
        return song.displayTitle.isBlank() ||
            artist.isEmpty() || artist == "unknown artist" || artist == "<unknown>" ||
            album.isEmpty() || album == "unknown album" || album == "<unknown>"
    }
}
