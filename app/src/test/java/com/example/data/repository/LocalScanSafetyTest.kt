package com.example.data.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalScanSafetyTest {

    @Test
    fun isExcludedByFolderMatchesPathBoundariesNotSubstrings() {
        val rules = listOf("ring", "call", "/storage/emulated/0/music/podcasts")

        // Must NOT match substrings inside unrelated folder or file names
        assertFalse(MusicRepository.isExcludedByFolder("/storage/emulated/0/Music/String Quartet/01.flac", rules))
        assertFalse(MusicRepository.isExcludedByFolder("/storage/emulated/0/Music/Recall/song.mp3", rules))
        assertFalse(MusicRepository.isExcludedByFolder("/storage/emulated/0/Music/ringtone_song.mp3", rules))
        assertFalse(MusicRepository.isExcludedByFolder("/storage/emulated/0/Music/podcasts_extra/track.mp3", rules))

        // MUST match exact segment rules and directory prefix rules (and nested subfolders)
        assertTrue(MusicRepository.isExcludedByFolder("/storage/emulated/0/ring/alert.ogg", rules))
        assertTrue(MusicRepository.isExcludedByFolder("/storage/emulated/0/audio/call/rec_01.m4a", rules))
        assertTrue(MusicRepository.isExcludedByFolder("/storage/emulated/0/Music/Podcasts/ep1.mp3", rules))
        assertTrue(MusicRepository.isExcludedByFolder("/storage/emulated/0/Music/Podcasts/2026/ep2.mp3", rules))
    }

    @Test
    fun isExcludedByFolderMatchesRelativeMultiSegmentRule() {
        val rules = listOf("whatsapp/audio")
        assertTrue(MusicRepository.isExcludedByFolder("/storage/emulated/0/Android/media/com.wa/WhatsApp/Audio/clip.opus", rules))
        assertTrue(MusicRepository.isExcludedByFolder("/storage/emulated/0/WhatsApp/Audio/2026/clip.opus", rules))
        assertFalse(MusicRepository.isExcludedByFolder("/storage/emulated/0/Music/WhatsAppAudio/clip.opus", rules))
    }

    @Test
    fun isRemovableVolumeUnavailableProtectsUnmountedSdCardOnly() {
        val mountedVolumes = setOf("/storage/AAAA-1111")
        val checker: (String) -> Boolean = { it in mountedVolumes }

        // Unmounted SD card -> protected (do NOT delete Room metadata)
        assertTrue(
            MusicRepository.isRemovableVolumeUnavailable(
                "/storage/1234-5678/Music/Album/track.flac",
                checker
            )
        )
        // Mounted SD card -> not unavailable (normal missing-file cleanup applies)
        assertFalse(
            MusicRepository.isRemovableVolumeUnavailable(
                "/storage/AAAA-1111/Music/Album/track.flac",
                checker
            )
        )
        // Primary emulated storage -> never treated as unmounted removable media
        assertFalse(
            MusicRepository.isRemovableVolumeUnavailable(
                "/storage/emulated/0/Music/track.mp3",
                checker
            )
        )
        assertFalse(
            MusicRepository.isRemovableVolumeUnavailable(
                "/storage/self/primary/Music/track.mp3",
                checker
            )
        )
    }
}
