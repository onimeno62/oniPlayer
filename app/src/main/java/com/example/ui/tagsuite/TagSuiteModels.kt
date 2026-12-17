package com.example.ui.tagsuite

import com.example.data.entity.SongEntity
import com.example.ui.screens.TagSearchResult
import java.io.File
import java.util.Locale

enum class TagSuiteTab(val label: String) {
    EDIT("Edit"),
    LOOKUP("Lookup"),
    SCAN("Scan"),
    RENAME("Rename")
}

enum class TagField(val label: String) {
    TITLE("Title"),
    ARTIST("Artist"),
    ALBUM("Album"),
    ALBUM_ARTIST("Album Artist"),
    GENRE("Genre"),
    YEAR("Year"),
    TRACK("Track No."),
    DISC("Disc No."),
    BPM("BPM"),
    COMPOSER("Composer"),
    COMMENT("Comment"),
    COVER_ART("Cover Art")
}

data class TagDraft(
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val composer: String,
    val disc: String,
    val track: String,
    val year: String,
    val comment: String,
    val bpm: String,
    val albumArtUri: String?
) {
    fun dirtyFields(initial: TagDraft): Set<TagField> = buildSet {
        if (title != initial.title) add(TagField.TITLE)
        if (artist != initial.artist) add(TagField.ARTIST)
        if (album != initial.album) add(TagField.ALBUM)
        if (albumArtist != initial.albumArtist) add(TagField.ALBUM_ARTIST)
        if (genre != initial.genre) add(TagField.GENRE)
        if (year != initial.year) add(TagField.YEAR)
        if (track != initial.track) add(TagField.TRACK)
        if (disc != initial.disc) add(TagField.DISC)
        if (bpm != initial.bpm) add(TagField.BPM)
        if (composer != initial.composer) add(TagField.COMPOSER)
        if (comment != initial.comment) add(TagField.COMMENT)
        if (albumArtUri != initial.albumArtUri) add(TagField.COVER_ART)
    }

    fun isDirty(initial: TagDraft): Boolean = this != initial

    fun resetField(field: TagField, initial: TagDraft): TagDraft = when (field) {
        TagField.TITLE -> copy(title = initial.title)
        TagField.ARTIST -> copy(artist = initial.artist)
        TagField.ALBUM -> copy(album = initial.album)
        TagField.ALBUM_ARTIST -> copy(albumArtist = initial.albumArtist)
        TagField.GENRE -> copy(genre = initial.genre)
        TagField.YEAR -> copy(year = initial.year)
        TagField.TRACK -> copy(track = initial.track)
        TagField.DISC -> copy(disc = initial.disc)
        TagField.BPM -> copy(bpm = initial.bpm)
        TagField.COMPOSER -> copy(composer = initial.composer)
        TagField.COMMENT -> copy(comment = initial.comment)
        TagField.COVER_ART -> copy(albumArtUri = initial.albumArtUri)
    }

    fun applyOnlineResult(
        result: TagSearchResult,
        applyText: Boolean = true,
        applyArt: Boolean = true
    ): TagDraft {
        var next = this
        if (applyText) {
            next = next.copy(
                title = result.title.ifBlank { title },
                artist = result.artist.ifBlank { artist },
                album = result.album.ifBlank { album },
                albumArtist = result.albumArtist.ifBlank { albumArtist },
                genre = result.genre.ifBlank { genre },
                composer = result.composer.ifBlank { composer },
                disc = result.disc.ifBlank { disc },
                track = result.track.ifBlank { track },
                year = result.year.ifBlank { year },
                comment = result.comment.ifBlank { comment },
                bpm = result.bpm.ifBlank { bpm }
            )
        }
        if (applyArt && !result.albumArtUri.isNullOrBlank()) {
            next = next.copy(albumArtUri = result.albumArtUri)
        }
        return next
    }

    companion object {
        fun fromSong(song: SongEntity): TagDraft = TagDraft(
            title = song.displayTitle,
            artist = song.displayArtist,
            album = song.displayAlbum,
            albumArtist = song.displayAlbumArtist,
            genre = song.displayGenre,
            composer = song.displayComposer,
            disc = song.displayDisc,
            track = song.displayTrack,
            year = song.displayYear,
            comment = song.displayComment,
            bpm = song.displayBpm,
            albumArtUri = song.albumArtUri
        )
    }
}

data class TagFieldDiff(
    val label: String,
    val before: String,
    val after: String
)

fun computeResultDiffs(draft: TagDraft, result: TagSearchResult): List<TagFieldDiff> {
    val candidates = listOf(
        Triple("Title", draft.title, result.title),
        Triple("Artist", draft.artist, result.artist),
        Triple("Album", draft.album, result.album),
        Triple("Album Artist", draft.albumArtist, result.albumArtist),
        Triple("Genre", draft.genre, result.genre),
        Triple("Year", draft.year, result.year),
        Triple("Track", draft.track, result.track),
        Triple("Disc", draft.disc, result.disc),
        Triple("BPM", draft.bpm, result.bpm)
    )
    return candidates.mapNotNull { (label, before, after) ->
        val cleanAfter = after.trim()
        if (cleanAfter.isNotEmpty() && cleanAfter != before.trim()) {
            TagFieldDiff(label = label, before = before.ifBlank { "Empty" }, after = cleanAfter)
        } else {
            null
        }
    }
}

enum class RenamePattern(
    val label: String,
    val pattern: String,
    val example: String
) {
    ARTIST_TITLE("Artist - Title", "%artist% - %title%", "Artist - Song.mp3"),
    TRACK_TITLE("Track - Title", "%track% - %title%", "01 - Song.mp3"),
    TRACK_ARTIST_TITLE("Track - Artist - Title", "%track% - %artist% - %title%", "01 - Artist - Song.mp3"),
    ALBUM_TRACK_TITLE("Album - Track - Title", "%album% - %track% - %title%", "Album - 01 - Song.mp3"),
    TITLE_ONLY("Title Only", "%title%", "Song.mp3"),
    CUSTOM("Custom Pattern", "%artist% - %title%", "Use tokens below")
}

fun sanitizeFilename(raw: String): String {
    return raw
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .replace(Regex("\\s+"), " ")
        .trim()
        .trim('.')
        .trim()
}

fun formatTrackNumber(raw: String, zeroPad: Boolean): String {
    val trimmed = raw.trim()
    val leadingDigits = trimmed.substringBefore('/').filter { it.isDigit() }
    val num = leadingDigits.toIntOrNull()
    return when {
        num == null -> if (zeroPad) "00" else ""
        zeroPad -> String.format(Locale.US, "%02d", num)
        else -> num.toString()
    }
}

fun formatRenameFilename(
    pattern: String,
    draft: TagDraft,
    currentFilePath: String,
    zeroPadTrack: Boolean = true
): String {
    val safePattern = pattern.ifBlank { "%artist% - %title%" }
    val trackFormatted = formatTrackNumber(draft.track, zeroPadTrack)
    val rawName = safePattern
        .replace("%artist%", draft.artist.ifBlank { "Unknown Artist" })
        .replace("%title%", draft.title.ifBlank { "Untitled" })
        .replace("%track%", trackFormatted)
        .replace("%album%", draft.album.ifBlank { "Unknown Album" })
        .replace("%year%", draft.year.ifBlank { "0000" })

    val extension = File(currentFilePath).extension.ifBlank { "mp3" }
    val sanitizedStem = sanitizeFilename(rawName).ifBlank { "Untitled" }
    return "$sanitizedStem.$extension"
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "Unknown"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(Locale.US, "%.2f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}

fun formatTrackDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "0:00"
    val totalSeconds = durationMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
