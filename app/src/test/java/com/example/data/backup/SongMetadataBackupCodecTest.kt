package com.example.data.backup

import com.example.data.entity.SongEntity
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SongMetadataBackupCodecTest {

    private fun song(
        id: String,
        path: String,
        isFavorite: Boolean = false,
        rating: Int = 0,
        playCount: Int = 0,
        lastPlayed: Long = 0L,
        lyrics: String? = null
    ) = SongEntity(
        id = id,
        title = "Title $id",
        artist = "Artist $id",
        album = "Album",
        genre = "Pop",
        duration = 200_000L,
        filePath = path,
        albumArtUri = null,
        lyrics = lyrics,
        playCount = playCount,
        isFavorite = isFavorite,
        lastPlayedTimestamp = lastPlayed,
        rating = rating
    )

    @Test
    fun exportJsonIncludesOnlySongsWithUserMetadata() {
        val library = listOf(
            song("1", "/music/plain.mp3"),
            song("2", "/music/fav.mp3", isFavorite = true, rating = 5, playCount = 12, lastPlayed = 1000L, lyrics = "[00:01.00]Hello"),
            song("3", "/music/rated.flac", rating = 4)
        )

        val exported = SongMetadataBackupCodec.exportJson(library)
        assertEquals(2, exported.length())
        assertEquals("2", exported.getJSONObject(0).getString("id"))
        assertEquals("[00:01.00]Hello", exported.getJSONObject(0).getString("lyrics"))
        assertEquals("3", exported.getJSONObject(1).getString("id"))
        assertFalse(exported.getJSONObject(1).has("lyrics"))
    }

    @Test
    fun planRestoreMatchesByIdExactPathAndUniqueCaseInsensitivePath() {
        val source = listOf(
            song("10", "/old/track_a.mp3", isFavorite = true, rating = 4, playCount = 9, lastPlayed = 500L, lyrics = "Lyrics A"),
            song("999", "/music/track_b.flac", rating = 5, playCount = 3),
            song("888", "/MUSIC/Track_C.opus", isFavorite = true),
            song("777", "/missing/ghost.mp3", isFavorite = true)
        )
        val entries = SongMetadataBackupCodec.parseEntries(SongMetadataBackupCodec.exportJson(source))

        val deviceLibrary = listOf(
            song("10", "/new/track_a.mp3"),
            song("20", "/music/track_b.flac"),
            song("30", "/music/track_c.opus")
        )

        val plan = SongMetadataBackupCodec.planRestore(entries, deviceLibrary)
        assertEquals(3, plan.updates.size)
        assertEquals(1, plan.unmatchedCount)

        val a = plan.updates.first { it.id == "10" }
        assertTrue(a.isFavorite)
        assertEquals(4, a.rating)
        assertEquals(9, a.playCount)
        assertEquals(500L, a.lastPlayedTimestamp)
        assertEquals("Lyrics A", a.lyrics)

        val b = plan.updates.first { it.id == "20" }
        assertEquals(5, b.rating)
        assertEquals(3, b.playCount)

        val c = plan.updates.first { it.id == "30" }
        assertTrue(c.isFavorite)
    }

    @Test
    fun planRestoreMergesNonDestructivelyPreservingExistingLyricsAndHigherCounts() {
        val backupEntries = listOf(
            SongMetadataBackupEntry(
                id = "1",
                filePath = "/music/one.mp3",
                isFavorite = false,
                rating = 0,
                playCount = 5,
                lastPlayedTimestamp = 200L,
                lyrics = "Backup Lyrics"
            )
        )
        val deviceLibrary = listOf(
            song(
                id = "1",
                path = "/music/one.mp3",
                isFavorite = true,
                rating = 4,
                playCount = 14,
                lastPlayed = 900L,
                lyrics = "Existing Local Lyrics"
            )
        )

        val plan = SongMetadataBackupCodec.planRestore(backupEntries, deviceLibrary)
        assertEquals(0, plan.updates.size)
        assertEquals(0, plan.unmatchedCount)
    }

    @Test
    fun parseEntriesHandlesV1V2NullAndMalformedRecordsSafely() {
        assertTrue(SongMetadataBackupCodec.parseEntries(null).isEmpty())
        assertTrue(SongMetadataBackupCodec.parseEntries(JSONArray()).isEmpty())

        val mixed = JSONArray()
            .put("not_an_object")
            .put(JSONObject()) // missing id and filePath
            .put(
                JSONObject()
                    .put("id", "42")
                    .put("filePath", "/music/clamped.mp3")
                    .put("rating", 99)
                    .put("playCount", -5)
                    .put("lyrics", "   ")
            )
        val parsed = SongMetadataBackupCodec.parseEntries(mixed)
        assertEquals(1, parsed.size)
        assertEquals("42", parsed[0].id)
        assertEquals(5, parsed[0].rating)
        assertEquals(0, parsed[0].playCount)
        assertNull(parsed[0].lyrics)
    }
}
