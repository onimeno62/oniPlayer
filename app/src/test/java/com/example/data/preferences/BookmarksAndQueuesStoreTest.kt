package com.example.data.preferences

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BookmarksAndQueuesStoreTest {

    private lateinit var store: PlaybackLibraryExtrasStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        store = PlaybackLibraryExtrasStore(context)
        store.clearAll()
    }

    @Test
    fun bookmarksPersistAndFilterBySong() {
        store.addBookmark(PlaybackBookmark("b1", "10", "Track A", 45_000L, "Drop"))
        store.addBookmark(PlaybackBookmark("b2", "20", "Track B", 120_000L, "Solo"))

        assertEquals(2, store.getBookmarks().size)
        assertEquals(listOf("b1"), store.getBookmarks("10").map { it.id })

        store.removeBookmark("b1")
        assertTrue(store.getBookmarks("10").isEmpty())
        assertEquals(1, store.getBookmarks().size)
    }

    @Test
    fun savedQueuesPersistAcrossInstances() {
        val snapshot = SavedQueueSnapshot(
            id = "q1",
            name = "Late Night",
            songIds = listOf("1", "2", "3"),
            currentSongId = "2",
            positionMs = 62_000L
        )
        store.saveQueue(snapshot)

        val reloaded = PlaybackLibraryExtrasStore(ApplicationProvider.getApplicationContext())
        val queues = reloaded.getSavedQueues()
        assertEquals(1, queues.size)
        assertEquals("Late Night", queues.first().name)
        assertEquals(listOf("1", "2", "3"), queues.first().songIds)
        assertEquals("2", queues.first().currentSongId)
        assertEquals(62_000L, queues.first().positionMs)

        reloaded.deleteQueue("q1")
        assertTrue(store.getSavedQueues().isEmpty())
    }
}
