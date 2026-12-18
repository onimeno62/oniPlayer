package com.example.ui.tagsuite

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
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
    COVER_ART("Cover Art"),
    RATING("Rating")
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
    val albumArtUri: String?,
    val rating: Int = 0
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
        if (rating != initial.rating) add(TagField.RATING)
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
        TagField.RATING -> copy(rating = initial.rating)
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
            albumArtUri = song.albumArtUri,
            rating = song.rating.coerceIn(0, 5)
        )
    }
}

val TagDraftSaver: Saver<TagDraft, Any> = listSaver(
    save = { d ->
        listOf(
            d.title,
            d.artist,
            d.album,
            d.albumArtist,
            d.genre,
            d.composer,
            d.disc,
            d.track,
            d.year,
            d.comment,
            d.bpm,
            d.albumArtUri,
            d.rating
        )
    },
    restore = { items ->
        TagDraft(
            title = items[0] as String,
            artist = items[1] as String,
            album = items[2] as String,
            albumArtist = items[3] as String,
            genre = items[4] as String,
            composer = items[5] as String,
            disc = items[6] as String,
            track = items[7] as String,
            year = items[8] as String,
            comment = items[9] as String,
            bpm = items[10] as String,
            albumArtUri = items[11] as String?,
            rating = (items.getOrNull(12) as? Int) ?: 0
        )
    }
)

data class ParsedFilenameTags(
    val track: String? = null,
    val artist: String? = null,
    val title: String
)

fun parseTagsFromFilename(filePath: String): ParsedFilenameTags {
    val rawStem = File(filePath).nameWithoutExtension.trim()
    if (rawStem.isBlank()) return ParsedFilenameTags(title = "")

    var working = if (!rawStem.contains(' ') && rawStem.contains('_')) {
        rawStem.replace('_', ' ')
    } else {
        rawStem
    }.replace(Regex("\\s+"), " ").trim()

    var track: String? = null
    val leadingTrackMatch = Regex("^(\\d{1,3})\\s*(?:[._-]+|\\))\\s*(.+)$").find(working)
    if (leadingTrackMatch != null) {
        val parsedTrack = leadingTrackMatch.groupValues[1].toIntOrNull()
        val remainder = leadingTrackMatch.groupValues[2].trim()
        if (parsedTrack != null && remainder.isNotEmpty()) {
            track = parsedTrack.toString()
            working = remainder
        }
    }

    val dashParts = working.split(Regex("\\s+[\\-–—]\\s+"), limit = 2)
    return if (dashParts.size == 2 && dashParts[0].isNotBlank() && dashParts[1].isNotBlank()) {
        ParsedFilenameTags(
            track = track,
            artist = dashParts[0].trim(),
            title = dashParts[1].trim()
        )
    } else {
        ParsedFilenameTags(
            track = track,
            artist = null,
            title = working
        )
    }
}

fun persistPickedArtworkToAppStorage(context: Context, uri: Uri, songId: String): String {
    val safeSongKey = songId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "track" }
    runCatching {
        val artDir = File(context.filesDir, "custom_art").apply { mkdirs() }
        artDir.listFiles()?.forEach { existing ->
            if (existing.name.startsWith("${safeSongKey}_")) {
                existing.delete()
            }
        }
        val destFile = File(artDir, "${safeSongKey}_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        if (destFile.exists() && destFile.length() > 0L) {
            return Uri.fromFile(destFile).toString()
        }
    }
    runCatching {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
    }
    return uri.toString()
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
