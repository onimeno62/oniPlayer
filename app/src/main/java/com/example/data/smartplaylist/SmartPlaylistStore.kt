package com.example.data.smartplaylist

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.data.preferences.oniSettingsDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Local DataStore persistence for user-defined Smart Playlists (no Room schema migration needed).
 */
object SmartPlaylistStore {
    const val CUSTOM_PREFIX = "custom_smart:"
    private val KEY_CUSTOM_SMART_PLAYLISTS = stringPreferencesKey("custom_smart_playlists_json")

    fun observe(context: Context): Flow<List<SmartPlaylistDefinition>> =
        context.oniSettingsDataStore.data.map { prefs ->
            SmartPlaylistCodec.decode(prefs[KEY_CUSTOM_SMART_PLAYLISTS])
        }

    suspend fun save(context: Context, definition: SmartPlaylistDefinition) {
        context.oniSettingsDataStore.edit { prefs ->
            val current = SmartPlaylistCodec.decode(prefs[KEY_CUSTOM_SMART_PLAYLISTS]).toMutableList()
            val idx = current.indexOfFirst { it.id == definition.id }
            if (idx >= 0) current[idx] = definition else current.add(definition)
            prefs[KEY_CUSTOM_SMART_PLAYLISTS] = SmartPlaylistCodec.encode(current)
        }
    }

    suspend fun delete(context: Context, id: String) {
        context.oniSettingsDataStore.edit { prefs ->
            val remaining = SmartPlaylistCodec.decode(prefs[KEY_CUSTOM_SMART_PLAYLISTS])
                .filterNot { it.id == id }
            prefs[KEY_CUSTOM_SMART_PLAYLISTS] = SmartPlaylistCodec.encode(remaining)
        }
    }
}
