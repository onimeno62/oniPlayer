package com.example.data.preferences

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class PlaybackBookmark(
    val id: String,
    val songId: String,
    val songTitle: String,
    val positionMs: Long,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class SavedQueueSnapshot(
    val id: String,
    val name: String,
    val songIds: List<String>,
    val currentSongId: String? = null,
    val positionMs: Long = 0L,
    val savedAt: Long = System.currentTimeMillis()
)

/**
 * Durable local-only store for playback bookmarks and multiple saved playback queues.
 * Stored in private SharedPreferences to avoid unnecessary Room schema churn.
 */
class PlaybackLibraryExtrasStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun getBookmarks(songId: String? = null): List<PlaybackBookmark> = synchronized(lock) {
        val all = readBookmarksLocked()
        return if (songId == null) all else all.filter { it.songId == songId }
    }

    fun addBookmark(bookmark: PlaybackBookmark) = synchronized(lock) {
        val list = readBookmarksLocked().toMutableList()
        list.removeAll { it.id == bookmark.id }
        list.add(0, bookmark)
        writeBookmarksLocked(list.take(MAX_BOOKMARKS))
    }

    fun removeBookmark(id: String) = synchronized(lock) {
        val list = readBookmarksLocked().filterNot { it.id == id }
        writeBookmarksLocked(list)
    }

    fun getSavedQueues(): List<SavedQueueSnapshot> = synchronized(lock) {
        readQueuesLocked()
    }

    fun saveQueue(snapshot: SavedQueueSnapshot) = synchronized(lock) {
        val list = readQueuesLocked().toMutableList()
        list.removeAll { it.id == snapshot.id }
        list.add(0, snapshot)
        writeQueuesLocked(list.take(MAX_QUEUES))
    }

    fun deleteQueue(id: String) = synchronized(lock) {
        val list = readQueuesLocked().filterNot { it.id == id }
        writeQueuesLocked(list)
    }

    fun clearAll() = synchronized(lock) {
        prefs.edit().clear().apply()
    }

    private fun readBookmarksLocked(): List<PlaybackBookmark> {
        val raw = prefs.getString(KEY_BOOKMARKS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val songId = obj.optString("songId")
                    if (id.isNotBlank() && songId.isNotBlank()) {
                        add(
                            PlaybackBookmark(
                                id = id,
                                songId = songId,
                                songTitle = obj.optString("songTitle"),
                                positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
                                note = obj.optString("note"),
                                createdAt = obj.optLong("createdAt", 0L)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeBookmarksLocked(list: List<PlaybackBookmark>) {
        val arr = JSONArray()
        list.forEach { b ->
            arr.put(
                JSONObject()
                    .put("id", b.id)
                    .put("songId", b.songId)
                    .put("songTitle", b.songTitle)
                    .put("positionMs", b.positionMs)
                    .put("note", b.note)
                    .put("createdAt", b.createdAt)
            )
        }
        prefs.edit().putString(KEY_BOOKMARKS, arr.toString()).apply()
    }

    private fun readQueuesLocked(): List<SavedQueueSnapshot> {
        val raw = prefs.getString(KEY_QUEUES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    if (id.isNotBlank() && name.isNotBlank()) {
                        val idsArr = obj.optJSONArray("songIds") ?: JSONArray()
                        val ids = buildList(idsArr.length()) {
                            for (j in 0 until idsArr.length()) {
                                val s = idsArr.optString(j)
                                if (s.isNotBlank()) add(s)
                            }
                        }
                        add(
                            SavedQueueSnapshot(
                                id = id,
                                name = name,
                                songIds = ids,
                                currentSongId = obj.optString("currentSongId").takeIf { it.isNotBlank() },
                                positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
                                savedAt = obj.optLong("savedAt", 0L)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeQueuesLocked(list: List<SavedQueueSnapshot>) {
        val arr = JSONArray()
        list.forEach { q ->
            val ids = JSONArray()
            q.songIds.forEach { ids.put(it) }
            arr.put(
                JSONObject()
                    .put("id", q.id)
                    .put("name", q.name)
                    .put("songIds", ids)
                    .put("currentSongId", q.currentSongId.orEmpty())
                    .put("positionMs", q.positionMs)
                    .put("savedAt", q.savedAt)
            )
        }
        prefs.edit().putString(KEY_QUEUES, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "oni_library_extras"
        private const val KEY_BOOKMARKS = "playback_bookmarks"
        private const val KEY_QUEUES = "saved_queues"
        private const val MAX_BOOKMARKS = 200
        private const val MAX_QUEUES = 25
    }
}
