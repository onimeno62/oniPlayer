package com.example.data.playlist

import com.example.data.entity.SongEntity
import java.io.File
import java.util.Locale

data class PlaylistEntry(
    val location: String,
    val titleHint: String? = null,
    val artistHint: String? = null,
    val durationSeconds: Int? = null
)

/**
 * Offline-first serializer and parser for M3U, M3U8, and PLS playlist files.
 */
object PlaylistCodec {

    fun exportM3u8(songs: List<SongEntity>): String = buildString {
        appendLine("#EXTM3U")
        songs.forEach { song ->
            val durationSec = (song.duration / 1000L).coerceAtLeast(0L)
            appendLine("#EXTINF:$durationSec,${sanitizeLine(song.displayArtist)} - ${sanitizeLine(song.displayTitle)}")
            appendLine(sanitizeLine(song.filePath))
        }
    }

    fun exportPls(songs: List<SongEntity>): String = buildString {
        appendLine("[playlist]")
        songs.forEachIndexed { index, song ->
            val n = index + 1
            val durationSec = (song.duration / 1000L).coerceAtLeast(0L)
            appendLine("File$n=${sanitizeLine(song.filePath)}")
            appendLine("Title$n=${sanitizeLine(song.displayArtist)} - ${sanitizeLine(song.displayTitle)}")
            appendLine("Length$n=$durationSec")
        }
        appendLine("NumberOfEntries=${songs.size}")
        appendLine("Version=2")
    }

    fun parsePlaylist(rawContent: String): List<PlaylistEntry> {
        val trimmed = rawContent.trimStart('\uFEFF').trim()
        if (trimmed.isEmpty()) return emptyList()
        return if (trimmed.lineSequence().any { it.trim().equals("[playlist]", ignoreCase = true) }) {
            parsePls(trimmed)
        } else {
            parseM3u(trimmed)
        }
    }

    fun parseM3u(rawContent: String): List<PlaylistEntry> {
        val entries = mutableListOf<PlaylistEntry>()
        var pendingTitle: String? = null
        var pendingArtist: String? = null
        var pendingDuration: Int? = null

        rawContent.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val payload = line.substringAfter(':').trim()
                val durationPart = payload.substringBefore(',').trim().toIntOrNull()
                val metaPart = payload.substringAfter(',', "").trim()
                pendingDuration = durationPart
                val splitDash = metaPart.split(" - ", limit = 2)
                if (splitDash.size == 2) {
                    pendingArtist = splitDash[0].trim().ifBlank { null }
                    pendingTitle = splitDash[1].trim().ifBlank { null }
                } else {
                    pendingArtist = null
                    pendingTitle = metaPart.ifBlank { null }
                }
            } else if (!line.startsWith('#')) {
                entries.add(
                    PlaylistEntry(
                        location = line,
                        titleHint = pendingTitle,
                        artistHint = pendingArtist,
                        durationSeconds = pendingDuration
                    )
                )
                pendingTitle = null
                pendingArtist = null
                pendingDuration = null
            }
        }
        return entries
    }

    fun parsePls(rawContent: String): List<PlaylistEntry> {
        val files = linkedMapOf<Int, String>()
        val titles = mutableMapOf<Int, String>()
        val lengths = mutableMapOf<Int, Int>()

        rawContent.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) return@forEach
            val key = line.substring(0, eqIdx).trim()
            val value = line.substring(eqIdx + 1).trim()
            when {
                key.startsWith("File", ignoreCase = true) -> {
                    key.substring(4).toIntOrNull()?.let { files[it] = value }
                }
                key.startsWith("Title", ignoreCase = true) -> {
                    key.substring(5).toIntOrNull()?.let { titles[it] = value }
                }
                key.startsWith("Length", ignoreCase = true) -> {
                    key.substring(6).toIntOrNull()?.let { idx -> value.toIntOrNull()?.let { lengths[idx] = it } }
                }
            }
        }

        return files.toSortedMap().map { (idx, path) ->
            val rawTitle = titles[idx].orEmpty().trim()
            val splitDash = rawTitle.split(" - ", limit = 2)
            PlaylistEntry(
                location = path,
                artistHint = if (splitDash.size == 2) splitDash[0].trim().ifBlank { null } else null,
                titleHint = when {
                    splitDash.size == 2 -> splitDash[1].trim().ifBlank { null }
                    rawTitle.isNotBlank() -> rawTitle
                    else -> null
                },
                durationSeconds = lengths[idx]
            )
        }
    }

    /**
     * Matches parsed playlist entries against local library songs without destructive merges:
     * 1) Exact path match
     * 2) Case-insensitive path match
     * 3) Normalized filename stem match
     * 4) Exact normalized title + artist hint match (when both exist)
     */
    fun matchSongs(entries: List<PlaylistEntry>, library: List<SongEntity>): List<SongEntity> {
        if (entries.isEmpty() || library.isEmpty()) return emptyList()
        val byExactPath = library.associateBy { it.filePath }
        val byLowerPath = library.groupBy { it.filePath.lowercase(Locale.ROOT) }
        val byFileName = library.groupBy { File(it.filePath).name.lowercase(Locale.ROOT) }
        val byTitleArtist = library.groupBy {
            normalize(it.displayTitle) + "|" + normalize(it.displayArtist)
        }

        val matched = mutableListOf<SongEntity>()
        val seenIds = mutableSetOf<String>()

        entries.forEach { entry ->
            val loc = decodeFileLocation(entry.location)
            val candidate = byExactPath[loc]
                ?: byLowerPath[loc.lowercase(Locale.ROOT)]?.singleOrNull()
                ?: byFileName[File(loc.replace('\\', '/')).name.lowercase(Locale.ROOT)]?.singleOrNull()
                ?: if (!entry.titleHint.isNullOrBlank() && !entry.artistHint.isNullOrBlank()) {
                    byTitleArtist[normalize(entry.titleHint) + "|" + normalize(entry.artistHint)]?.singleOrNull()
                } else {
                    null
                }
            if (candidate != null && seenIds.add(candidate.id)) {
                matched.add(candidate)
            }
        }
        return matched
    }

    private fun decodeFileLocation(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("file://", ignoreCase = true)) return trimmed
        val pathPart = trimmed.substringAfter("://")
        val withoutHost = if (pathPart.startsWith("localhost/", ignoreCase = true)) {
            pathPart.substring("localhost".length)
        } else {
            pathPart
        }
        return runCatching {
            java.net.URLDecoder.decode(withoutHost, Charsets.UTF_8.name())
        }.getOrDefault(withoutHost)
    }

    private fun sanitizeLine(value: String): String =
        value.replace("\r", " ").replace("\n", " ").trim()

    private fun normalize(value: String): String =
        value.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
}
