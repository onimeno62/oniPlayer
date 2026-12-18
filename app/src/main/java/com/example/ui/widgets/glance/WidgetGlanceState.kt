package com.example.ui.widgets.glance

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.playback.RepeatMode
import com.example.ui.widgets.core.OniWidgetPlaybackState
import com.example.ui.widgets.core.OniWidgetQueueItem
import org.json.JSONArray
import org.json.JSONObject

/**
 * Durable, per-GlanceId playback snapshot.
 *
 * Glance Preferences state is scoped to an individual widget instance, so
 * multiple launcher instances cannot overwrite one another.
 */
object WidgetGlanceState {
    private val songIdKey = stringPreferencesKey("song_id")
    private val titleKey = stringPreferencesKey("title")
    private val artistKey = stringPreferencesKey("artist")
    private val albumKey = stringPreferencesKey("album")
    private val artworkUriKey = stringPreferencesKey("artwork_uri")
    private val isPlayingKey = booleanPreferencesKey("is_playing")
    private val positionMsKey = longPreferencesKey("position_ms")
    private val durationMsKey = longPreferencesKey("duration_ms")
    private val shuffleKey = booleanPreferencesKey("shuffle")
    private val repeatKey = booleanPreferencesKey("repeat")
    private val repeatModeKey = stringPreferencesKey("repeat_mode")
    private val favoriteKey = booleanPreferencesKey("is_favorite")
    private val delayCountdownKey = intPreferencesKey("delay_countdown_sec")
    private val activeLyricKey = stringPreferencesKey("active_lyric")
    private val previousLyricKey = stringPreferencesKey("previous_lyric")
    private val nextLyricKey = stringPreferencesKey("next_lyric")
    private val hasLyricsKey = booleanPreferencesKey("has_lyrics")
    private val queuePreviewKey = stringPreferencesKey("queue_preview_json")

    fun Preferences.toPlaybackState(): OniWidgetPlaybackState {
        val legacyRepeat = this[repeatKey] ?: false
        val repeatMode = this[repeatModeKey]?.let { name ->
            RepeatMode.entries.firstOrNull { it.name == name }
        } ?: if (legacyRepeat) RepeatMode.ONE else RepeatMode.ALL
        val delay = this[delayCountdownKey]?.takeIf { it > 0 }
        return OniWidgetPlaybackState(
            songId = this[songIdKey],
            title = this[titleKey] ?: "No track playing",
            artist = this[artistKey] ?: "oniPlayer",
            album = this[albumKey] ?: "",
            albumArtworkUri = this[artworkUriKey],
            isPlaying = this[isPlayingKey] ?: false,
            positionMs = (this[positionMsKey] ?: 0L).coerceAtLeast(0L),
            durationMs = (this[durationMsKey] ?: 0L).coerceAtLeast(0L),
            isShuffle = this[shuffleKey] ?: false,
            isRepeat = repeatMode == RepeatMode.ONE,
            repeatMode = repeatMode,
            isFavorite = this[favoriteKey] ?: false,
            delayCountdownSeconds = delay,
            activeLyric = this[activeLyricKey],
            previousLyric = this[previousLyricKey],
            nextLyric = this[nextLyricKey],
            hasLyrics = this[hasLyricsKey] ?: false,
            queuePreview = parseQueue(this[queuePreviewKey])
        )
    }

    fun writeTo(preferences: MutablePreferences, state: OniWidgetPlaybackState) {
        writeNullable(preferences, songIdKey, state.songId)
        writeNullable(preferences, titleKey, state.title)
        writeNullable(preferences, artistKey, state.artist)
        writeNullable(preferences, albumKey, state.album)
        writeNullable(preferences, artworkUriKey, state.albumArtworkUri)
        preferences[isPlayingKey] = state.isPlaying
        preferences[positionMsKey] = state.positionMs
        preferences[durationMsKey] = state.durationMs
        preferences[shuffleKey] = state.isShuffle
        preferences[repeatKey] = state.repeatMode == RepeatMode.ONE
        preferences[repeatModeKey] = state.repeatMode.name
        preferences[favoriteKey] = state.isFavorite
        val delay = state.delayCountdownSeconds
        if (delay == null || delay <= 0) preferences.remove(delayCountdownKey)
        else preferences[delayCountdownKey] = delay
        writeNullable(preferences, activeLyricKey, state.activeLyric)
        writeNullable(preferences, previousLyricKey, state.previousLyric)
        writeNullable(preferences, nextLyricKey, state.nextLyric)
        preferences[hasLyricsKey] = state.hasLyrics
        writeNullable(preferences, queuePreviewKey, encodeQueue(state.queuePreview))
    }

    private fun encodeQueue(items: List<OniWidgetQueueItem>): String? {
        if (items.isEmpty()) return null
        val array = JSONArray()
        items.take(5).forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.songId)
                    .put("t", item.title)
                    .put("a", item.artist)
                    .put("c", item.isCurrent)
            )
        }
        return array.toString()
    }

    private fun parseQueue(raw: String?): List<OniWidgetQueueItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    add(
                        OniWidgetQueueItem(
                            songId = id,
                            title = obj.optString("t", "Unknown"),
                            artist = obj.optString("a", "oniPlayer"),
                            isCurrent = obj.optBoolean("c", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeNullable(
        preferences: MutablePreferences,
        key: Preferences.Key<String>,
        value: String?
    ) {
        if (value == null) {
            preferences.remove(key)
        } else {
            preferences[key] = value
        }
    }
}

fun Preferences.toPlaybackState(): OniWidgetPlaybackState =
    WidgetGlanceState.run { this@toPlaybackState.toPlaybackState() }
