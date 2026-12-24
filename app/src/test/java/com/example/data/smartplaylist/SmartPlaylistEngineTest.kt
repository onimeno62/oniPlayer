package com.example.data.smartplaylist

import com.example.data.entity.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartPlaylistEngineTest {

    private fun song(
        id: String,
        title: String,
        genre: String = "Rock",
        rating: Int = 3,
        playCount: Int = 5,
        format: String = "MP3",
        bitrate: Int = 320,
        year: String = "2023",
        isFavorite: Boolean = false,
        durationMs: Long = 180_000L
    ) = SongEntity(
        id = id,
        title = title,
        artist = "Artist",
        album = "Album",
        genre = genre,
        duration = durationMs,
        filePath = "/music/$id.mp3",
        albumArtUri = null,
        playCount = playCount,
        isFavorite = isFavorite,
        rating = rating,
        format = format,
        bitrate = bitrate,
        year = year
    )

    @Test
    fun evaluate_matchAllFiltersSortAndLimit() {
        val library = listOf(
            song("1", "Alpha", genre = "Synthwave", rating = 5, playCount = 10, format = "FLAC", bitrate = 1411),
            song("2", "Beta", genre = "Synthwave", rating = 4, playCount = 25, format = "FLAC", bitrate = 980),
            song("3", "Gamma", genre = "Synthwave", rating = 2, playCount = 40, format = "FLAC", bitrate = 1000),
            song("4", "Delta", genre = "Jazz", rating = 5, playCount = 50, format = "FLAC", bitrate = 1200)
        )
        val def = SmartPlaylistDefinition(
            id = "sp1",
            name = "Top Synth",
            matchMode = SmartMatchMode.ALL,
            rules = listOf(
                SmartPlaylistRule(SmartRuleField.GENRE, SmartRuleOperator.CONTAINS, "synth"),
                SmartPlaylistRule(SmartRuleField.RATING, SmartRuleOperator.AT_LEAST, "4")
            ),
            sortBy = SmartSortBy.PLAY_COUNT,
            limit = 1
        )

        val result = SmartPlaylistEngine.evaluate(def, library)
        assertEquals(listOf("2"), result.map { it.id })
    }

    @Test
    fun evaluate_matchAnySupportsBooleanAndYearRules() {
        val library = listOf(
            song("1", "Old Classic", year = "1998", isFavorite = false),
            song("2", "New Fav", year = "2024", isFavorite = true),
            song("3", "Other", year = "2018", isFavorite = false)
        )
        val def = SmartPlaylistDefinition(
            id = "sp2",
            name = "Fav or Classic",
            matchMode = SmartMatchMode.ANY,
            rules = listOf(
                SmartPlaylistRule(SmartRuleField.FAVORITE, SmartRuleOperator.IS_TRUE),
                SmartPlaylistRule(SmartRuleField.YEAR, SmartRuleOperator.AT_MOST, "2000")
            ),
            sortBy = SmartSortBy.TITLE
        )

        assertEquals(listOf("2", "1"), SmartPlaylistEngine.evaluate(def, library).map { it.id })
    }

    @Test
    fun codec_roundTripsDefinitionsAndSurvivesMalformedJson() {
        val original = listOf(
            SmartPlaylistDefinition(
                id = "sp_a",
                name = "Lossless Drive",
                matchMode = SmartMatchMode.ALL,
                rules = listOf(
                    SmartPlaylistRule(SmartRuleField.FORMAT, SmartRuleOperator.EQUALS, "FLAC"),
                    SmartPlaylistRule(SmartRuleField.BITRATE, SmartRuleOperator.AT_LEAST, "700")
                ),
                sortBy = SmartSortBy.RATING,
                limit = 25
            )
        )
        val encoded = SmartPlaylistCodec.encode(original)
        val decoded = SmartPlaylistCodec.decode(encoded)
        assertEquals(original, decoded)
        assertTrue(SmartPlaylistCodec.decode("not json").isEmpty())
        assertTrue(SmartPlaylistCodec.decode(null).isEmpty())
    }
}
