package com.example.playback

import android.media.AudioDeviceInfo
import com.example.data.entity.SongEntity
import com.example.data.preferences.PlayerSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaybackAudioRoutingAndBundleTest {

    @Test
    fun classifyDeviceTypes_prefersBluetoothOverWiredAndSpeaker() {
        assertEquals(
            AudioOutputRoute.BLUETOOTH,
            PlaybackAudioRouting.classifyDeviceTypes(
                listOf(
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                )
            )
        )
        assertEquals(
            AudioOutputRoute.BLUETOOTH,
            PlaybackAudioRouting.classifyDeviceTypes(listOf(AudioDeviceInfo.TYPE_BLE_HEADSET))
        )
        assertEquals(
            AudioOutputRoute.BLUETOOTH,
            PlaybackAudioRouting.classifyDeviceTypes(listOf(AudioDeviceInfo.TYPE_BLE_SPEAKER))
        )
    }

    @Test
    fun classifyDeviceTypes_detectsWiredAndFallsBackToSpeaker() {
        assertEquals(
            AudioOutputRoute.WIRED,
            PlaybackAudioRouting.classifyDeviceTypes(listOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES))
        )
        assertEquals(
            AudioOutputRoute.WIRED,
            PlaybackAudioRouting.classifyDeviceTypes(listOf(AudioDeviceInfo.TYPE_USB_HEADSET))
        )
        assertEquals(
            AudioOutputRoute.WIRED,
            PlaybackAudioRouting.classifyDeviceTypes(listOf(AudioDeviceInfo.TYPE_USB_DEVICE))
        )
        assertEquals(
            AudioOutputRoute.SPEAKER,
            PlaybackAudioRouting.classifyDeviceTypes(emptyList())
        )
        assertEquals(
            AudioOutputRoute.SPEAKER,
            PlaybackAudioRouting.classifyDeviceTypes(listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        )
    }

    @Test
    fun presetNameFor_returnsTrimmedRouteSpecificPreset() {
        val settings = PlayerSettings(
            eqPresetSpeaker = "  Flat  ",
            eqPresetWired = " Rock ",
            eqPresetBluetooth = " Bass Boost "
        )
        assertEquals("Flat", PlaybackAudioRouting.presetNameFor(settings, AudioOutputRoute.SPEAKER))
        assertEquals("Rock", PlaybackAudioRouting.presetNameFor(settings, AudioOutputRoute.WIRED))
        assertEquals("Bass Boost", PlaybackAudioRouting.presetNameFor(settings, AudioOutputRoute.BLUETOOTH))
    }

    @Test
    fun computeMasterVolume_clampsAndAppliesReplayGain() {
        assertEquals(
            1f,
            PlaybackAudioRouting.computeMasterVolume(
                crossfadeGain = 2.0f,
                sleepFadeMultiplier = 1.5f,
                replayGainMode = 0,
                format = "FLAC",
                bitrate = 1411
            ),
            0.0001f
        )
        assertEquals(
            0f,
            PlaybackAudioRouting.computeMasterVolume(
                crossfadeGain = -0.5f,
                sleepFadeMultiplier = 1f,
                replayGainMode = 0,
                format = "MP3",
                bitrate = 320
            ),
            0.0001f
        )
        assertEquals(
            0.4f,
            PlaybackAudioRouting.computeMasterVolume(
                crossfadeGain = 0.8f,
                sleepFadeMultiplier = 0.5f,
                replayGainMode = 0,
                format = "MP3",
                bitrate = 320
            ),
            0.0001f
        )
    }

    @Test
    fun bundleBuilder_serializesSnapshotLoopAndFlags() {
        val song1 = SongEntity(
            id = "s1",
            title = "Track One",
            artist = "Artist",
            album = "Album",
            genre = "Rock",
            duration = 180_000L,
            filePath = "/music/one.mp3",
            albumArtUri = null,
            year = "2024",
            dateAdded = 1L
        )
        val song2 = song1.copy(id = "s2", title = "Track Two", filePath = "/music/two.mp3")
        val snapshot = PlaybackController.PlaybackSnapshot(
            revision = 42L,
            currentSong = song2,
            currentSongId = "s2",
            isPlaying = true,
            positionMs = 12_345L,
            durationMs = 180_000L,
            bufferedPositionMs = 50_000L,
            beatEnergy = 0.75f,
            isPreparing = true,
            autoNextCountdownSeconds = 5,
            shuffleEnabled = true,
            shuffleMode = ShuffleMode.DISCOVER,
            shuffleType = ShuffleType.CATEGORIES,
            repeatMode = RepeatMode.ALL,
            queue = listOf(song1, song2),
            audioSessionId = 7
        )
        val loopState = AbLoopState(startMs = 1_000L, endMs = 9_000L, enabled = true)

        val bundle = PlaybackStateBundleBuilder.build(
            snapshot = snapshot,
            abLoopState = loopState,
            restoreComplete = true,
            explicitlyEmpty = false
        )

        assertEquals(42L, bundle.getLong("state_revision"))
        assertEquals("s2", bundle.getString("current_song_id"))
        assertTrue(bundle.getBoolean("is_playing"))
        assertEquals(12_345L, bundle.getLong("position_ms"))
        assertEquals(180_000L, bundle.getLong("duration_ms"))
        assertEquals(50_000L, bundle.getLong("buffered_position_ms"))
        assertEquals(0.75f, bundle.getFloat("beat_energy"), 0.0001f)
        assertTrue(bundle.getBoolean("is_preparing"))
        assertEquals(5, bundle.getInt("auto_next_countdown"))
        assertTrue(bundle.getBoolean(PlaybackController.SHUFFLE_ENABLED))
        assertEquals(ShuffleMode.DISCOVER.ordinal, bundle.getInt(PlaybackController.SHUFFLE_MODE))
        assertEquals(ShuffleType.CATEGORIES.ordinal, bundle.getInt(PlaybackController.SHUFFLE_TYPE))
        assertEquals(RepeatMode.ALL.ordinal, bundle.getInt(PlaybackController.REPEAT_MODE))
        assertEquals(listOf("s1", "s2"), bundle.getStringArrayList("queue_ids"))
        assertEquals(7, bundle.getInt("audio_session_id"))
        assertEquals(1_000L, bundle.getLong(PlaybackController.LOOP_START_MS))
        assertEquals(9_000L, bundle.getLong(PlaybackController.LOOP_END_MS))
        assertTrue(bundle.getBoolean(PlaybackController.LOOP_ENABLED))
        assertTrue(bundle.getBoolean(PlaybackController.RESTORE_COMPLETE))
        assertFalse(bundle.getBoolean(PlaybackController.EXPLICITLY_EMPTY))
    }

    @Test
    fun bundleBuilder_serializesEmptyQueueAndUnsetLoopSentinels() {
        val snapshot = PlaybackController.PlaybackSnapshot(
            revision = 1L,
            currentSong = null,
            currentSongId = null,
            isPlaying = false,
            positionMs = 0L,
            durationMs = 0L,
            bufferedPositionMs = 0L,
            beatEnergy = 0f,
            isPreparing = false,
            autoNextCountdownSeconds = null,
            shuffleEnabled = false,
            shuffleMode = ShuffleMode.RANDOM,
            shuffleType = ShuffleType.SONGS,
            repeatMode = RepeatMode.OFF,
            queue = emptyList(),
            audioSessionId = 0
        )
        val bundle = PlaybackStateBundleBuilder.build(
            snapshot = snapshot,
            abLoopState = AbLoopState(),
            restoreComplete = false,
            explicitlyEmpty = true
        )

        assertNull(bundle.getString("current_song_id"))
        assertEquals(-1, bundle.getInt("auto_next_countdown"))
        assertEquals(emptyList<String>(), bundle.getStringArrayList("queue_ids"))
        assertEquals(-1L, bundle.getLong(PlaybackController.LOOP_START_MS))
        assertEquals(-1L, bundle.getLong(PlaybackController.LOOP_END_MS))
        assertFalse(bundle.getBoolean(PlaybackController.LOOP_ENABLED))
        assertFalse(bundle.getBoolean(PlaybackController.RESTORE_COMPLETE))
        assertTrue(bundle.getBoolean(PlaybackController.EXPLICITLY_EMPTY))
    }
}
