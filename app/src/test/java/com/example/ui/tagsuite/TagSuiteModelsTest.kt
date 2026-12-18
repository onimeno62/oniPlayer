package com.example.ui.tagsuite

import com.example.data.entity.SongEntity
import com.example.ui.screens.TagSearchResult
import org.junit.Assert.*
import org.junit.Test

class TagSuiteModelsTest {

    private fun sampleSong() = SongEntity(
        id = "song-1",
        title = "Midnight City",
        artist = "M83",
        album = "Hurry Up, We're Dreaming",
        genre = "Synthpop",
        duration = 243_000L,
        filePath = "/storage/emulated/0/Music/M83 - Midnight City.flac",
        albumArtUri = "content://media/external/audio/media/1/albumart",
        track = "2",
        year = "2011",
        bpm = "105"
    )

    @Test
    fun `TagDraft tracks dirty fields and resets individual fields`() {
        val song = sampleSong()
        val initial = TagDraft.fromSong(song)
        assertFalse(initial.isDirty(initial))
        assertTrue(initial.dirtyFields(initial).isEmpty())

        val edited = initial.copy(title = "Midnight City (Live)", year = "2012")
        val dirty = edited.dirtyFields(initial)
        assertEquals(setOf(TagField.TITLE, TagField.YEAR), dirty)

        val revertedTitle = edited.resetField(TagField.TITLE, initial)
        assertEquals(setOf(TagField.YEAR), revertedTitle.dirtyFields(initial))
        assertEquals("Midnight City", revertedTitle.title)
    }

    @Test
    fun `applyOnlineResult preserves existing non-empty fields when remote result omits them`() {
        val initial = TagDraft.fromSong(sampleSong())
        val remote = TagSearchResult(
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up, We're Dreaming (Deluxe)",
            albumArtist = "M83",
            genre = "",
            composer = "",
            disc = "",
            track = "",
            year = "",
            comment = "Retrieved from Deezer Live Database",
            bpm = "",
            albumArtUri = "https://example.com/cover.jpg",
            matchDescription = "Deezer Release #1",
            confidence = 4.9
        )

        val textOnly = initial.applyOnlineResult(remote, applyText = true, applyArt = false)
        assertEquals("Hurry Up, We're Dreaming (Deluxe)", textOnly.album)
        assertEquals("Synthpop", textOnly.genre)
        assertEquals("2011", textOnly.year)
        assertEquals(initial.albumArtUri, textOnly.albumArtUri)

        val artOnly = initial.applyOnlineResult(remote, applyText = false, applyArt = true)
        assertEquals(initial.album, artOnly.album)
        assertEquals("https://example.com/cover.jpg", artOnly.albumArtUri)
    }

    @Test
    fun `computeResultDiffs lists only changed non-empty fields`() {
        val initial = TagDraft.fromSong(sampleSong())
        val remote = TagSearchResult(
            title = "Midnight City",
            artist = "M83",
            album = "Deluxe Edition",
            albumArtist = "",
            genre = "Electronic",
            composer = "",
            disc = "",
            track = "2",
            year = "",
            comment = "",
            bpm = "",
            albumArtUri = null,
            matchDescription = "Match",
            confidence = 4.5
        )
        val diffs = computeResultDiffs(initial, remote)
        assertEquals(listOf("Album", "Genre"), diffs.map { it.label })
        assertEquals("Hurry Up, We're Dreaming", diffs[0].before)
        assertEquals("Deluxe Edition", diffs[0].after)
    }

    @Test
    fun `formatRenameFilename sanitizes illegal characters and pads tracks`() {
        val draft = TagDraft.fromSong(sampleSong()).copy(
            title = "Wait: What? / Live*",
            track = "3/12"
        )
        val padded = formatRenameFilename(
            pattern = "%track% - %artist% - %title%",
            draft = draft,
            currentFilePath = "/music/old.flac",
            zeroPadTrack = true
        )
        assertEquals("03 - M83 - Wait_ What_ _ Live_.flac", padded)

        val unpadded = formatRenameFilename(
            pattern = "%track% - %title%",
            draft = draft,
            currentFilePath = "/music/old.mp3",
            zeroPadTrack = false
        )
        assertEquals("3 - Wait_ What_ _ Live_.mp3", unpadded)
    }

    @Test
    fun `formatFileSize and formatTrackDuration format boundaries cleanly`() {
        assertEquals("Unknown", formatFileSize(0L))
        assertEquals("512 KB", formatFileSize(512 * 1024L))
        assertEquals("4.50 MB", formatFileSize((4.5 * 1024 * 1024).toLong()))

        assertEquals("0:00", formatTrackDuration(0L))
        assertEquals("4:03", formatTrackDuration(243_000L))
        assertEquals("1:01:05", formatTrackDuration(3_665_000L))
    }

    @Test
    fun `TagDraft tracks and resets rating changes`() {
        val song = sampleSong().copy(rating = 3)
        val initial = TagDraft.fromSong(song)
        assertEquals(3, initial.rating)

        val rated = initial.copy(rating = 5)
        assertEquals(setOf(TagField.RATING), rated.dirtyFields(initial))

        val reset = rated.resetField(TagField.RATING, initial)
        assertEquals(3, reset.rating)
        assertFalse(reset.isDirty(initial))
    }

    @Test
    fun `parseTagsFromFilename extracts track, artist, and title from common naming patterns`() {
        val full = parseTagsFromFilename("/storage/Music/04 - Daft Punk - Instant Crush.flac")
        assertEquals("4", full.track)
        assertEquals("Daft Punk", full.artist)
        assertEquals("Instant Crush", full.title)

        val artistTitle = parseTagsFromFilename("/storage/Music/M83 - Midnight City.mp3")
        assertNull(artistTitle.track)
        assertEquals("M83", artistTitle.artist)
        assertEquals("Midnight City", artistTitle.title)

        val underscoreTitle = parseTagsFromFilename("/storage/Music/02.solar_power.wav")
        assertEquals("2", underscoreTitle.track)
        assertNull(underscoreTitle.artist)
        assertEquals("solar power", underscoreTitle.title)
    }
}
