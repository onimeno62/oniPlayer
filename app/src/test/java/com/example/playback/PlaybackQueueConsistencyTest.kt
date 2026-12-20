package com.example.playback

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.OniDatabase
import com.example.data.entity.SongEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaybackQueueConsistencyTest {

    private lateinit var service: MusicPlaybackService
    private lateinit var controller: PlaybackController
    private lateinit var database: OniDatabase
    private lateinit var persistence: PlaybackPersistence

    private val sampleSongs = listOf(
        SongEntity(
            id = "song_1",
            title = "Track One",
            artist = "Artist A",
            album = "Album 1",
            genre = "Rock",
            duration = 180000L,
            filePath = "/storage/emulated/0/Music/track1.mp3",
            albumArtUri = null,
            playCount = 5,
            isFavorite = false
        ),
        SongEntity(
            id = "song_2",
            title = "Track Two",
            artist = "Artist B",
            album = "Album 2",
            genre = "Pop",
            duration = 240000L,
            filePath = "/storage/emulated/0/Music/track2.mp3",
            albumArtUri = null,
            playCount = 10,
            isFavorite = true
        ),
        SongEntity(
            id = "song_3",
            title = "Track Three",
            artist = "Artist C",
            album = "Album 3",
            genre = "Jazz",
            duration = 200000L,
            filePath = "/storage/emulated/0/Music/track3.mp3",
            albumArtUri = null,
            playCount = 2,
            isFavorite = false
        ),
        SongEntity(
            id = "song_4",
            title = "Track Four",
            artist = "Artist D",
            album = "Album 4",
            genre = "Classical",
            duration = 210000L,
            filePath = "/storage/emulated/0/Music/track4.mp3",
            albumArtUri = null,
            playCount = 1,
            isFavorite = false
        )
    )

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = OniDatabase.getDatabase(context)
        persistence = PlaybackPersistence(context)
        persistence.clear()

        runBlocking {
            database.songDao().insertSongs(sampleSongs)
        }

        val serviceController = Robolectric.buildService(MusicPlaybackService::class.java)
        service = serviceController.get()
        controller = PlaybackController(service)
    }

    @After
    fun tearDown() {
        if (::controller.isInitialized) {
            controller.release()
        }
        persistence.clear()
    }

    private suspend fun awaitPersistedQueue(expectedIds: List<String>, timeoutMs: Long = 1000): PersistedPlaybackState? {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            val state = persistence.load()
            if (state?.queueIds == expectedIds) return state
            kotlinx.coroutines.delay(20)
        }
        return persistence.load()
    }

    @Test
    fun removeFromQueue_currentTrack_advancesToNextAndKeepsQueueConsistent() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2", "song_3"), 0, false)

        controller.removeFromQueue("song_1")

        assertEquals(listOf("song_2", "song_3"), controller.state.value.queue.map { it.id })
        assertEquals("song_2", controller.state.value.currentSong?.id)
        assertEquals(
            listOf("song_2", "song_3"),
            (0 until controller.player.mediaItemCount).map { controller.player.getMediaItemAt(it).mediaId }
        )
        assertEquals(
            listOf("song_2", "song_3"),
            awaitPersistedQueue(listOf("song_2", "song_3"))?.queueIds
        )
    }

    @Test
    fun removeFromQueue_lastTrack_stopsAndClearsQueue() = runBlocking {
        controller.setQueue(listOf("song_1"), 0, false)

        controller.removeFromQueue("song_1")

        assertTrue(controller.state.value.queue.isEmpty())
        assertNull(controller.state.value.currentSong)
        assertEquals(0, controller.player.mediaItemCount)
        assertEquals(false, controller.player.isPlaying)
    }

    @Test
    fun setQueue_updatesQueueAndPersistsState() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2"), 0, false)

        val state = controller.state.value
        assertEquals(2, state.queue.size)
        assertEquals(listOf("song_1", "song_2"), state.queue.map { it.id })
        assertEquals("song_1", state.currentSong?.id)

        val persisted = awaitPersistedQueue(listOf("song_1", "song_2"))
        assertNotNull(persisted)
        assertEquals(listOf("song_1", "song_2"), persisted?.queueIds)
        assertEquals("song_1", persisted?.currentSongId)
    }

    @Test
    fun addToQueue_includesNewItemInPlaybackStateQueueAndPersistedIds() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2"), 0, false)
        controller.addToQueue("song_3")

        val state = controller.state.value
        assertEquals(3, state.queue.size)
        assertEquals(listOf("song_1", "song_2", "song_3"), state.queue.map { it.id })

        val persisted = awaitPersistedQueue(listOf("song_1", "song_2", "song_3"))
        assertNotNull(persisted)
        assertEquals(listOf("song_1", "song_2", "song_3"), persisted?.queueIds)
    }

    @Test
    fun addToQueue_duplicateIsRejected() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2"), 0, false)
        controller.addToQueue("song_1")

        val state = controller.state.value
        assertEquals(2, state.queue.size)
        assertEquals(listOf("song_1", "song_2"), state.queue.map { it.id })
    }

    @Test
    fun playSong_whenNotInQueue_insertsInConsistentOrderAndPersists() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2"), 0, false)
        controller.playSong("song_3")

        val state = controller.state.value
        assertEquals(3, state.queue.size)
        assertEquals("song_3", state.currentSong?.id)
        // song_3 was inserted after song_1 (the current item at index 0)
        assertEquals(listOf("song_1", "song_3", "song_2"), state.queue.map { it.id })

        val persisted = awaitPersistedQueue(listOf("song_1", "song_3", "song_2"))
        assertNotNull(persisted)
        assertEquals(listOf("song_1", "song_3", "song_2"), persisted?.queueIds)
        assertEquals("song_3", persisted?.currentSongId)
    }

    @Test
    fun playSong_whenAlreadyInQueue_seeksAndPreservesQueue() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2"), 0, false)
        controller.playSong("song_2")

        val state = controller.state.value
        assertEquals(2, state.queue.size)
        assertEquals("song_2", state.currentSong?.id)
        assertEquals(listOf("song_1", "song_2"), state.queue.map { it.id })
    }

    @Test
    fun playNext_movesExistingSongImmediatelyAfterCurrent() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2", "song_3"), 0, false)
        controller.playNext("song_3")

        val state = controller.state.value
        assertEquals(3, state.queue.size)
        assertEquals("song_1", state.currentSong?.id)
        assertEquals(listOf("song_1", "song_3", "song_2"), state.queue.map { it.id })

        val persisted = awaitPersistedQueue(listOf("song_1", "song_3", "song_2"))
        assertNotNull(persisted)
        assertEquals(listOf("song_1", "song_3", "song_2"), persisted?.queueIds)
    }

    @Test
    fun restorePlaybackState_whenCurrentSongDeleted_fallsBackWithZeroPosition() = runBlocking {
        persistence.save(
            PersistedPlaybackState(
                currentSongId = "deleted_song",
                positionMs = 60000L,
                isPlaying = false,
                shuffleEnabled = false,
                shuffleMode = ShuffleMode.RANDOM,
                repeatMode = RepeatMode.ALL,
                queueIds = listOf("deleted_song", "song_1", "song_2")
            )
        )

        val newController = PlaybackController(service)
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < 2000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            if (newController.state.value.queue.isNotEmpty()) break
            kotlinx.coroutines.delay(20)
        }

        val state = newController.state.value
        assertEquals(2, state.queue.size)
        assertEquals(listOf("song_1", "song_2"), state.queue.map { it.id })
        assertEquals("song_1", state.currentSong?.id)
        assertEquals(0L, state.positionMs)

        newController.release()
    }

    @Test
    fun setShuffle_togglePreservesQueueMembershipAndLogicalOrdering() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2", "song_3"), 0, false)

        controller.setShuffle(true, ShuffleMode.RANDOM)
        assertTrue(controller.state.value.shuffleEnabled)
        assertEquals(listOf("song_1", "song_2", "song_3"), controller.state.value.queue.map { it.id })

        controller.setShuffle(false, ShuffleMode.RANDOM)
        org.junit.Assert.assertFalse(controller.state.value.shuffleEnabled)
        assertEquals(listOf("song_1", "song_2", "song_3"), controller.state.value.queue.map { it.id })
    }

    @Test
    fun setShuffle_withInvalidSuppliedOrder_fallsBackSafelyWithoutCrashing() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2", "song_3"), 0, false)

        // Pass invalid order with incorrect size (e.g. from stale client state)
        controller.setShuffle(true, ShuffleMode.RANDOM, suppliedOrder = intArrayOf(0, 1))
        assertTrue(controller.state.value.shuffleEnabled)
        assertEquals(3, controller.state.value.queue.size)
    }

    @Test
    fun initialQueueEmpty_hasNullCurrentSong() {
        val state = controller.state.value
        assertEquals(0, state.queue.size)
        assertNull(state.currentSong)
    }

    private fun getShuffleTraversalIndices(player: androidx.media3.common.Player): List<Int> {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return emptyList()
        val result = mutableListOf<Int>()
        var windowIndex = timeline.getFirstWindowIndex(player.shuffleModeEnabled)
        while (windowIndex != androidx.media3.common.C.INDEX_UNSET) {
            result.add(windowIndex)
            windowIndex = timeline.getNextWindowIndex(
                windowIndex,
                androidx.media3.common.Player.REPEAT_MODE_OFF,
                player.shuffleModeEnabled
            )
        }
        return result
    }

    @Test
    fun scenario1_addToQueue_whileShuffleEnabled() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2", "song_3"), 0, false)
        controller.setShuffle(true, ShuffleMode.RANDOM)

        assertEquals("song_1", controller.state.value.currentSong?.id)
        assertTrue(controller.state.value.shuffleEnabled)

        controller.addToQueue("song_4")

        val playerMediaIds = (0 until controller.player.mediaItemCount).map {
            controller.player.getMediaItemAt(it).mediaId
        }
        assertEquals(listOf("song_1", "song_2", "song_3", "song_4"), playerMediaIds)
        assertEquals(4, playerMediaIds.distinct().size)

        val stateIds = controller.state.value.queue.map { it.id }
        assertEquals(listOf("song_1", "song_2", "song_3", "song_4"), stateIds)
        assertEquals(4, stateIds.distinct().size)

        assertTrue(controller.state.value.shuffleEnabled)
        assertTrue(controller.player.shuffleModeEnabled)

        val traversalIndices = getShuffleTraversalIndices(controller.player)
        assertEquals(4, traversalIndices.size)
        assertEquals((0 until 4).toSet(), traversalIndices.toSet())
        assertEquals(4, traversalIndices.distinct().size)

        assertEquals("song_1", controller.state.value.currentSong?.id)
        assertEquals("song_1", controller.player.currentMediaItem?.mediaId)
    }

    @Test
    fun scenario2_playNext_whileShuffleEnabled() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2", "song_3", "song_4"), 1, false)
        controller.setShuffle(true, ShuffleMode.RANDOM)

        assertEquals("song_2", controller.state.value.currentSong?.id)
        assertEquals("song_2", controller.player.currentMediaItem?.mediaId)
        assertTrue(controller.state.value.shuffleEnabled)

        controller.playNext("song_4")

        val playerMediaIds = (0 until controller.player.mediaItemCount).map {
            controller.player.getMediaItemAt(it).mediaId
        }
        assertEquals(1, playerMediaIds.count { it == "song_4" })

        val expectedSet = setOf("song_1", "song_2", "song_3", "song_4")
        assertEquals(expectedSet, playerMediaIds.toSet())
        assertEquals(4, playerMediaIds.distinct().size)

        assertEquals(listOf("song_1", "song_2", "song_4", "song_3"), playerMediaIds)
        assertEquals(listOf("song_1", "song_2", "song_4", "song_3"), controller.state.value.queue.map { it.id })

        val traversalIndices = getShuffleTraversalIndices(controller.player)
        assertEquals(4, traversalIndices.size)
        assertEquals((0 until 4).toSet(), traversalIndices.toSet())
        assertEquals(4, traversalIndices.distinct().size)

        assertEquals("song_2", controller.state.value.currentSong?.id)
        assertEquals("song_2", controller.player.currentMediaItem?.mediaId)

        val traversedMediaIds = traversalIndices.map { controller.player.getMediaItemAt(it).mediaId }
        assertEquals(expectedSet, traversedMediaIds.toSet())
        assertEquals(4, traversedMediaIds.distinct().size)
    }

    @Test
    fun scenario3_playSong_outsideQueue_whileShuffleEnabled() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2", "song_3"), 0, false)
        controller.setShuffle(true, ShuffleMode.RANDOM)

        assertEquals("song_1", controller.state.value.currentSong?.id)
        assertTrue(controller.state.value.shuffleEnabled)

        controller.playSong("song_4")

        val playerMediaIds = (0 until controller.player.mediaItemCount).map {
            controller.player.getMediaItemAt(it).mediaId
        }
        assertEquals(1, playerMediaIds.count { it == "song_4" })
        assertEquals(4, playerMediaIds.size)
        assertEquals(4, playerMediaIds.distinct().size)

        assertEquals("song_4", controller.state.value.currentSong?.id)
        assertEquals("song_4", controller.player.currentMediaItem?.mediaId)

        val expectedSet = setOf("song_1", "song_2", "song_3", "song_4")
        assertEquals(expectedSet, playerMediaIds.toSet())

        assertTrue(controller.state.value.shuffleEnabled)
        assertTrue(controller.player.shuffleModeEnabled)

        val traversalIndices = getShuffleTraversalIndices(controller.player)
        assertEquals(4, traversalIndices.size)
        assertEquals((0 until 4).toSet(), traversalIndices.toSet())
        assertEquals(4, traversalIndices.distinct().size)

        val stateIds = controller.state.value.queue.map { it.id }
        assertEquals(expectedSet, stateIds.toSet())
        assertEquals(4, stateIds.distinct().size)

        val persisted = awaitPersistedQueue(playerMediaIds)
        assertNotNull(persisted)
        assertEquals(expectedSet, persisted?.queueIds?.toSet())
        assertEquals("song_4", persisted?.currentSongId)
    }

    @Test
    fun scenario4_shuffleToggle_afterQueueMutation() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2", "song_3"), 0, false)
        org.junit.Assert.assertFalse(controller.state.value.shuffleEnabled)

        controller.addToQueue("song_4")
        assertEquals(listOf("song_1", "song_2", "song_3", "song_4"), controller.state.value.queue.map { it.id })

        controller.setShuffle(true, ShuffleMode.RANDOM)
        assertTrue(controller.state.value.shuffleEnabled)

        controller.playNext("song_3")

        controller.setShuffle(false, ShuffleMode.RANDOM)
        org.junit.Assert.assertFalse(controller.state.value.shuffleEnabled)

        val expectedOrder = listOf("song_1", "song_3", "song_2", "song_4")
        val stateQueue = controller.state.value.queue.map { it.id }
        val playerQueue = (0 until controller.player.mediaItemCount).map {
            controller.player.getMediaItemAt(it).mediaId
        }

        assertEquals(expectedOrder, stateQueue)
        assertEquals(expectedOrder, playerQueue)
        assertEquals(4, stateQueue.distinct().size)
        assertEquals(setOf("song_1", "song_2", "song_3", "song_4"), stateQueue.toSet())
    }

    @Test
    fun restorePlaybackState_restoresMultiTrackQueueMiddleTrackPositionShuffleAndRepeatPaused() = runBlocking {
        persistence.save(
            PersistedPlaybackState(
                currentSongId = "song_3",
                positionMs = 54_321L,
                isPlaying = true,
                shuffleEnabled = true,
                shuffleMode = ShuffleMode.FAVORITES_BOOST,
                repeatMode = RepeatMode.ONE,
                queueIds = listOf("song_1", "song_2", "song_3", "song_4"),
                shuffleType = ShuffleType.SONGS,
                currentIndex = 2
            )
        )

        val restoredController = PlaybackController(service)
        try {
            val start = System.currentTimeMillis()
            while (System.currentTimeMillis() - start < 2000) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                if (restoredController.state.value.queue.size == 4) break
                kotlinx.coroutines.delay(20)
            }

            val state = restoredController.state.value
            assertEquals(listOf("song_1", "song_2", "song_3", "song_4"), state.queue.map { it.id })
            assertEquals("song_3", state.currentSong?.id)
            assertEquals(2, restoredController.player.currentMediaItemIndex)
            assertEquals(54_321L, state.positionMs)
            assertEquals(false, state.isPlaying)
            assertEquals(false, restoredController.player.playWhenReady)
            assertTrue(state.shuffleEnabled)
            assertTrue(restoredController.player.shuffleModeEnabled)
            assertEquals(ShuffleMode.FAVORITES_BOOST, state.shuffleMode)
            assertEquals(ShuffleType.SONGS, state.shuffleType)
            assertEquals(RepeatMode.ONE, state.repeatMode)
            assertEquals(200_000L, state.durationMs)
        } finally {
            restoredController.release()
        }
    }

    @Test
    fun restorePlaybackState_whenAllSongsDeleted_staysEmptyWithoutCrashing() = runBlocking {
        persistence.save(
            PersistedPlaybackState(
                currentSongId = "missing_1",
                positionMs = 12_000L,
                isPlaying = false,
                shuffleEnabled = false,
                shuffleMode = ShuffleMode.RANDOM,
                repeatMode = RepeatMode.ALL,
                queueIds = listOf("missing_1", "missing_2"),
                currentIndex = 0
            )
        )

        val restoredController = PlaybackController(service)
        try {
            kotlinx.coroutines.delay(150)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            assertTrue(restoredController.state.value.queue.isEmpty())
            assertNull(restoredController.state.value.currentSong)
        } finally {
            restoredController.release()
        }
    }

    @Test
    fun setQueue_withShuffleOverride_enablesShuffleDeduplicatesAndPreservesOriginalOrder() = runBlocking {
        val originalOrder = listOf("song_1", "song_2", "song_3", "song_4")
        controller.setQueue(
            ids = listOf("song_1", "song_2", "song_2", "song_3", "song_4"),
            startIndex = 2,
            playImmediately = false,
            shuffleOverride = true,
            shuffleTypeOverride = ShuffleType.SONGS
        )

        val shuffledState = controller.state.value
        assertTrue(shuffledState.shuffleEnabled)
        assertTrue(controller.player.shuffleModeEnabled)
        assertEquals(ShuffleType.SONGS, shuffledState.shuffleType)
        assertEquals("song_3", shuffledState.currentSong?.id)
        assertEquals(originalOrder, shuffledState.queue.map { it.id })

        controller.setShuffle(false, ShuffleMode.RANDOM)

        val unshuffledState = controller.state.value
        org.junit.Assert.assertFalse(unshuffledState.shuffleEnabled)
        assertEquals("song_3", unshuffledState.currentSong?.id)
        assertEquals(originalOrder, unshuffledState.queue.map { it.id })
    }

    @Test
    fun setQueue_withShuffleSongsOverride_doesNotExpandFromPreviousShuffleAllType() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2", "song_3", "song_4"), 0, false)
        controller.setShuffle(true, ShuffleMode.RANDOM, type = ShuffleType.ALL)

        controller.setQueue(
            ids = listOf("song_2", "song_3"),
            startIndex = 0,
            playImmediately = false,
            shuffleOverride = true,
            shuffleTypeOverride = ShuffleType.SONGS
        )

        val state = controller.state.value
        assertTrue(state.shuffleEnabled)
        assertEquals(ShuffleType.SONGS, state.shuffleType)
        assertEquals(listOf("song_2", "song_3"), state.queue.map { it.id })
        assertEquals("song_2", state.currentSong?.id)
    }

    @Test
    fun persistStateNow_synchronouslyWritesQueueAndPosition() = runBlocking {
        controller.setQueue(listOf("song_1", "song_2", "song_3"), 1, false)
        controller.seek(42_000L)
        controller.setShuffle(true, ShuffleMode.RANDOM, type = ShuffleType.SONGS)
        controller.persistStateNow()

        val saved = persistence.load()
        assertNotNull(saved)
        assertEquals(listOf("song_1", "song_2", "song_3"), saved?.queueIds)
        assertEquals("song_2", saved?.currentSongId)
        assertEquals(1, saved?.currentIndex)
        assertEquals(42_000L, saved?.positionMs)
        assertTrue(saved?.shuffleEnabled == true)
    }

    @Test
    fun earlyMutation_addToQueueAndRepeat_preventsRestoreFromOverwriting() = runBlocking {
        persistence.save(
            PersistedPlaybackState(
                currentSongId = "song_1",
                positionMs = 15_000L,
                isPlaying = false,
                shuffleEnabled = false,
                shuffleMode = ShuffleMode.RANDOM,
                repeatMode = RepeatMode.ALL,
                queueIds = listOf("song_1", "song_2"),
                currentIndex = 0
            )
        )

        val freshController = PlaybackController(service)
        try {
            // Mutate immediately before asynchronous restorePlaybackState finishes
            freshController.setRepeatMode(RepeatMode.ONE)
            freshController.addToQueue("song_4")
            kotlinx.coroutines.delay(200)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            assertEquals(listOf("song_4"), freshController.state.value.queue.map { it.id })
            assertEquals(RepeatMode.ONE, freshController.state.value.repeatMode)
            val persisted = persistence.load()
            assertEquals(listOf("song_4"), persisted?.queueIds)
            assertEquals(RepeatMode.ONE, persisted?.repeatMode)
        } finally {
            freshController.release()
        }
    }

    @Test
    fun forceStopSimulation_persistsQueueWithoutLifecycleDestroyOrPersistStateNow() = runBlocking {
        // Mutate queue and modes via suspend APIs; do NOT invoke persistStateNow(), onTaskRemoved(), or onDestroy().
        controller.setQueue(listOf("song_1", "song_2", "song_3"), 1, false)
        controller.addToQueue("song_4")
        controller.moveInQueue(3, 0)
        controller.setShuffle(true, ShuffleMode.RANDOM, type = ShuffleType.SONGS)

        // Immediately inspect raw SharedPreferences persistence as if process was SIGKILLed / force-stopped.
        val persistedAfterForceStop = persistence.load()
        assertNotNull(persistedAfterForceStop)
        assertEquals(listOf("song_4", "song_1", "song_2", "song_3"), persistedAfterForceStop?.queueIds)
        assertEquals("song_2", persistedAfterForceStop?.currentSongId)
        assertEquals(2, persistedAfterForceStop?.currentIndex)
        assertTrue(persistedAfterForceStop?.shuffleEnabled == true)

        // Relaunch a brand-new controller instance and verify paused restoration.
        val relaunched = PlaybackController(service)
        try {
            val start = System.currentTimeMillis()
            while (System.currentTimeMillis() - start < 2000) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                if (relaunched.state.value.queue.size == 4) break
                kotlinx.coroutines.delay(20)
            }
            val restoredState = relaunched.state.value
            assertEquals(listOf("song_4", "song_1", "song_2", "song_3"), restoredState.queue.map { it.id })
            assertEquals("song_2", restoredState.currentSong?.id)
            assertEquals(2, relaunched.player.currentMediaItemIndex)
            assertTrue(restoredState.shuffleEnabled)
            assertEquals(false, restoredState.isPlaying)
            assertEquals(false, relaunched.player.playWhenReady)
        } finally {
            relaunched.release()
        }
    }
}
