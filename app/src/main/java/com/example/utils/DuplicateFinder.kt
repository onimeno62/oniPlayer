package com.example.utils

import com.example.data.entity.SongEntity
import kotlin.math.abs

data class DuplicateGroup(
    val key: String,
    val title: String,
    val artist: String,
    val songs: List<SongEntity>,
    val suggestedKeepId: String
) {
    val extraSongs: List<SongEntity>
        get() = songs.filter { it.id != suggestedKeepId }
}

/**
 * Non-destructive duplicate detector. Groups tracks sharing a normalized title & artist
 * within a small duration tolerance and marks the highest-quality copy as suggested to keep.
 * Never modifies or deletes files on its own.
 */
object DuplicateFinder {
    private const val DURATION_TOLERANCE_MS = 3_000L
    private val LOSSLESS_FORMATS = setOf("FLAC", "WAV", "ALAC", "APE", "DSD", "DSF", "DFF", "AIFF")

    fun findDuplicates(songs: List<SongEntity>): List<DuplicateGroup> {
        val byIdentity = songs
            .filter { it.displayTitle.isNotBlank() }
            .groupBy { normalize(it.displayTitle) to normalize(it.displayArtist) }

        val groups = ArrayList<DuplicateGroup>()
        for ((identity, candidates) in byIdentity) {
            if (candidates.size < 2) continue
            val clusters = clusterByDuration(candidates)
            clusters.forEachIndexed { idx, cluster ->
                if (cluster.size < 2) return@forEachIndexed
                val ranked = cluster.sortedWith(
                    compareByDescending<SongEntity> { qualityScore(it) }
                        .thenByDescending { it.playCount }
                        .thenBy { it.dateAdded }
                )
                val first = ranked.first()
                groups.add(
                    DuplicateGroup(
                        key = "${identity.first}|${identity.second}|$idx",
                        title = first.displayTitle,
                        artist = first.displayArtist.ifBlank { "Unknown Artist" },
                        songs = ranked,
                        suggestedKeepId = first.id
                    )
                )
            }
        }
        return groups.sortedWith(compareByDescending<DuplicateGroup> { it.songs.size }.thenBy { it.title.lowercase() })
    }

    internal fun normalize(raw: String): String =
        raw.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9\\p{L}\\p{N}]+"), " ")
            .trim()

    internal fun qualityScore(song: SongEntity): Int {
        val isLossless = song.format.trim().uppercase() in LOSSLESS_FORMATS
        return (if (isLossless) 10_000 else 0) + song.bitrate.coerceAtLeast(0)
    }

    private fun clusterByDuration(songs: List<SongEntity>): List<List<SongEntity>> {
        val sorted = songs.sortedBy { it.duration }
        val clusters = ArrayList<MutableList<SongEntity>>()
        for (song in sorted) {
            val match = clusters.firstOrNull { cluster ->
                abs(cluster.first().duration - song.duration) <= DURATION_TOLERANCE_MS
            }
            if (match != null) match.add(song) else clusters.add(mutableListOf(song))
        }
        return clusters
    }
}
