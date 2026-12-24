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

    @Test
    fun sanitizeFileNameStripsControlCharsAndCapsUtf8Bytes() {
        assertEquals(
            "CleanTitle.mp3",
            MediaStoreStorageHelper.sanitizeFileName("Clean\n\r\t\u0000Title . ", "mp3")
        )
        val longBase = "あ".repeat(120) // 360 UTF-8 bytes
        val capped = MediaStoreStorageHelper.sanitizeFileName(longBase, "flac")
        assertTrue(capped.endsWith(".flac"))
        assertTrue(capped.toByteArray(Charsets.UTF_8).size <= 255)
    }

    @Test
    fun renameAudioRejectsSeparatorsAndDotNames() {
        val badNames = listOf("../escape.mp3", "sub/track.mp3", "sub\\track.mp3", ".", "..", "bad\u0000.mp3")
        badNames.forEach { name ->
            val result = MediaStoreStorageHelper.renameAudio(
                context = context,
                songId = "10",
                oldPath = "${context.cacheDir.absolutePath}/orig.mp3",
                sanitizedName = name,
                sdkInt = 28
            )
            assertTrue("Expected Failed for '$name' but got $result", result is StorageRenameResult.Failed)
        }
    }

    @Test
    fun renameAudioAllowsCaseOnlyRenameOnLegacyApi() {
        val dir = context.cacheDir.resolve("rename_case_test").apply { mkdirs() }
        val original = dir.resolve("song.mp3").apply { writeText("audio") }
        try {
            val result = MediaStoreStorageHelper.renameAudio(
                context = context,
                songId = "non_numeric",
                oldPath = original.absolutePath,
                sanitizedName = "Song.mp3",
                sdkInt = 28
            )
            assertTrue("Expected Renamed but got $result", result is StorageRenameResult.Renamed)
            assertEquals("Song.mp3", (result as StorageRenameResult.Renamed).newDisplayName)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun deleteAudioReturnsNotFoundForMissingFileOnLegacyApi() {
        val missing = context.cacheDir.resolve("does_not_exist_${System.nanoTime()}.mp3")
        val result = MediaStoreStorageHelper.deleteAudio(
            context = context,
            songId = "non_numeric",
            filePath = missing.absolutePath,
            sdkInt = 28
        )
        assertEquals(StorageDeleteResult.NotFound, result)
    }
}
