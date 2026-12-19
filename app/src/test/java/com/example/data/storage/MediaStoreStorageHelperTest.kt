package com.example.data.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MediaStoreStorageHelperTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PendingCleanupStore(context).clear()
    }

    @Test
    fun pendingCleanupStorePersistsAcrossInstances() {
        val storeA = PendingCleanupStore(context)
        storeA.add("/storage/emulated/0/Music/old_track.mp3")
        storeA.add("/storage/emulated/0/Music/second.flac")

        // New instance simulates process restart reading back from SharedPreferences.
        val storeB = PendingCleanupStore(context)
        assertTrue(storeB.contains("/storage/emulated/0/Music/old_track.mp3"))
        assertEquals(2, storeB.all().size)

        storeB.remove("/storage/emulated/0/Music/old_track.mp3")
        val storeC = PendingCleanupStore(context)
        assertFalse(storeC.contains("/storage/emulated/0/Music/old_track.mp3"))
        assertTrue(storeC.contains("/storage/emulated/0/Music/second.flac"))
    }

    @Test
    fun sanitizeFileNameBlocksTraversalAndAppendsExtension() {
        assertEquals("Artist_-_Title.mp3", MediaStoreStorageHelper.sanitizeFileName("Artist_-_Title", "mp3"))
        assertEquals("My_Track.flac", MediaStoreStorageHelper.sanitizeFileName("My/Track.flac", "flac"))
        val sanitizedTraversal = MediaStoreStorageHelper.sanitizeFileName("../etc/passwd", "mp3")
        assertFalse(sanitizedTraversal.contains(".."))
        assertFalse(sanitizedTraversal.contains("/"))
        assertEquals("__etc_passwd.mp3", sanitizedTraversal)
        assertEquals("", MediaStoreStorageHelper.sanitizeFileName("   ", "mp3"))
    }

    @Test
    fun inferAudioFormatPrefersExtensionThenMime() {
        assertEquals("FLAC", MediaStoreStorageHelper.inferAudioFormat("/music/song.flac", "audio/mpeg"))
        assertEquals("OPUS", MediaStoreStorageHelper.inferAudioFormat("/music/song.unknown", "audio/opus"))
        assertEquals("M4A", MediaStoreStorageHelper.inferAudioFormat("/music/song", "audio/mp4"))
        assertEquals("MP3", MediaStoreStorageHelper.inferAudioFormat("/music/song", null))
    }

    @Test
    fun buildAudioUriHandlesNumericAndNonNumericIds() {
        assertNotNull(MediaStoreStorageHelper.buildAudioUri("42"))
        assertNull(MediaStoreStorageHelper.buildAudioUri("preview_1"))
    }
}
