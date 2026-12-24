package com.example.data.backup

import com.example.data.entity.SongEntity
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class SongMetadataBackupEntry(
    val id: String,
    val filePath: String,
    val isFavorite: Boolean,
    val rating: Int,
    val playCount: Int,
    val lastPlayedTimestamp: Long,
    val lyrics: String?
)

data class SongMetadataRestorePlan(
    val updates: List<SongEntity>,
    val unmatchedCount: Int
)

/**
 * Offline-first v3 backup codec for user-authored per-song metadata:
 * favorites, star ratings, play counts, last-played timestamps, and cached lyrics.
 *
 * Matching is strictly non-destructive:
 * 1) Exact MediaStore/Room ID
 * 2) Exact filePath
 * 3) Unique case-insensitive filePath
 */
object SongMetadataBackupCodec {

    const val KEY_SONG_METADATA = "songMetadata"
    const val BACKUP_VERSION_V3 = 3

    fun hasUserMetadata(song: SongEntity): Boolean =
        song.isFavorite ||
            song.rating > 0 ||
            song.playCount > 0 ||
            song.lastPlayedTimestamp > 0L ||
            !song.lyrics.isNullOrBlank()

    fun exportJson(songs: List<SongEntity>): JSONArray {
        val array = JSONArray()
        songs.asSequence()
            .filter(::hasUserMetadata)
            .forEach { song ->
                val obj = JSONObject()
                    .put("id", song.id)
                    .put("filePath", song.filePath)
                    .put("isFavorite", song.isFavorite)
                    .put("rating", song.rating.coerceIn(0, 5))
                    .put("playCount", song.playCount.coerceAtLeast(0))
                    .put("lastPlayedTimestamp", song.lastPlayedTimestamp.coerceAtLeast(0L))
                if (!song.lyrics.isNullOrBlank()) {
                    obj.put("lyrics", song.lyrics)
                }
                array.put(obj)
            }
        return array
    }

    fun parseEntries(array: JSONArray?): List<SongMetadataBackupEntry> {
        if (array == null || array.length() == 0) return emptyList()
        val entries = mutableListOf<SongMetadataBackupEntry>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            val filePath = obj.optString("filePath", "").trim()
            if (id.isEmpty() && filePath.isEmpty()) continue
            val lyrics = if (obj.has("lyrics") && !obj.isNull("lyrics")) {
                obj.optString("lyrics", "").takeIf { it.isNotBlank() }
            } else {
                null
            }
            entries.add(
                SongMetadataBackupEntry(
                    id = id,
                    filePath = filePath,
                    isFavorite = obj.optBoolean("isFavorite", false),
                    rating = obj.optInt("rating", 0).coerceIn(0, 5),
                    playCount = obj.optInt("playCount", 0).coerceAtLeast(0),
                    lastPlayedTimestamp = obj.optLong("lastPlayedTimestamp", 0L).coerceAtLeast(0L),
                    lyrics = lyrics
                )
            )
        }
        return entries
    }

    /**
     * Computes non-destructive merged [SongEntity] updates against the current local library.
     * Existing local lyrics and higher play counts/timestamps are always preserved.
     */
    fun planRestore(
        entries: List<SongMetadataBackupEntry>,
        library: List<SongEntity>
    ): SongMetadataRestorePlan {
        if (entries.isEmpty()) return SongMetadataRestorePlan(emptyList(), 0)
        if (library.isEmpty()) return SongMetadataRestorePlan(emptyList(), entries.size)

        val byId = library.associateBy { it.id }
        val byExactPath = library.associateBy { it.filePath }
        val byLowerPath = library.groupBy { it.filePath.lowercase(Locale.ROOT) }

        val updates = mutableListOf<SongEntity>()
        val updatedIds = mutableSetOf<String>()
        var unmatched = 0

        for (entry in entries) {
            val target = entry.id.takeIf { it.isNotEmpty() }?.let { byId[it] }
                ?: entry.filePath.takeIf { it.isNotEmpty() }?.let { byExactPath[it] }
                ?: entry.filePath.takeIf { it.isNotEmpty() }?.let {
                    byLowerPath[it.lowercase(Locale.ROOT)]?.singleOrNull()
                }
            if (target == null) {
                unmatched++
                continue
            }
            if (!updatedIds.add(target.id)) continue

            val mergedFavorite = target.isFavorite || entry.isFavorite
            val mergedRating = if (entry.rating > 0) entry.rating else target.rating
            val mergedPlayCount = maxOf(target.playCount, entry.playCount)
            val mergedLastPlayed = maxOf(target.lastPlayedTimestamp, entry.lastPlayedTimestamp)
            val mergedLyrics = if (!target.lyrics.isNullOrBlank()) target.lyrics else entry.lyrics

            val changed = mergedFavorite != target.isFavorite ||
                mergedRating != target.rating ||
                mergedPlayCount != target.playCount ||
                mergedLastPlayed != target.lastPlayedTimestamp ||
                mergedLyrics != target.lyrics

            if (changed) {
                updates.add(
                    target.copy(
                        isFavorite = mergedFavorite,
                        rating = mergedRating,
                        playCount = mergedPlayCount,
                        lastPlayedTimestamp = mergedLastPlayed,
                        lyrics = mergedLyrics
                    )
                )
            }
        }

        return SongMetadataRestorePlan(updates = updates, unmatchedCount = unmatched)
    }
}
