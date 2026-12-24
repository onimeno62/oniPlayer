package com.example.ui.viewmodel

import android.util.Log
import com.example.data.database.SongDao
import com.example.data.entity.EqualizerPresetEntity
import com.example.data.entity.PlaylistEntity
import com.example.data.repository.MusicRepository
import com.example.playback.OniAudioEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray

/**
 * Owns equalizer UI state, vocal reduction toggle logic, and local playlist CRUD
 * extracted from [MusicPlayerViewModel].
 */
internal class PlaylistAndEqDelegate(
    private val scope: CoroutineScope,
    private val audioEngine: OniAudioEngine,
    private val repository: MusicRepository,
    private val songDao: SongDao,
    private val activePlaylist: MutableStateFlow<PlaylistEntity?>
) {
    private val _currentPresetName = MutableStateFlow("Flat")
    val currentPresetName: StateFlow<String> = _currentPresetName.asStateFlow()

    private val _eqBand60Hz = MutableStateFlow(0f)
    val eqBand60Hz: StateFlow<Float> = _eqBand60Hz.asStateFlow()

    private val _eqBand230Hz = MutableStateFlow(0f)
    val eqBand230Hz: StateFlow<Float> = _eqBand230Hz.asStateFlow()

    private val _eqBand910Hz = MutableStateFlow(0f)
    val eqBand910Hz: StateFlow<Float> = _eqBand910Hz.asStateFlow()

    private val _eqBand4kHz = MutableStateFlow(0f)
    val eqBand4kHz: StateFlow<Float> = _eqBand4kHz.asStateFlow()

    private val _eqBand14kHz = MutableStateFlow(0f)
    val eqBand14kHz: StateFlow<Float> = _eqBand14kHz.asStateFlow()

    private val _eqBassBoost = MutableStateFlow(0f)
    val eqBassBoost: StateFlow<Float> = _eqBassBoost.asStateFlow()

    private val _eqVirtualizer = MutableStateFlow(0f)
    val eqVirtualizer: StateFlow<Float> = _eqVirtualizer.asStateFlow()

    private val _isVocalReductionActive = MutableStateFlow(false)
    val isVocalReductionActive: StateFlow<Boolean> = _isVocalReductionActive.asStateFlow()

    private var preVocalReductionGains: FloatArray? = null

    fun updateBand(bandIndex: Int, gainDb: Float) {
        audioEngine.setBandGain(bandIndex, gainDb)
        when (bandIndex) {
            0 -> _eqBand60Hz.value = gainDb
            1 -> _eqBand230Hz.value = gainDb
            2 -> _eqBand910Hz.value = gainDb
            3 -> _eqBand4kHz.value = gainDb
            4 -> _eqBand14kHz.value = gainDb
        }
        _currentPresetName.value = "Custom"
    }

    fun updateBassBoost(boost: Float) {
        audioEngine.setBassBoost(boost)
        _eqBassBoost.value = boost
        _currentPresetName.value = "Custom"
    }

    fun updateVirtualizer(virt: Float) {
        audioEngine.setVirtualizer(virt)
        _eqVirtualizer.value = virt
        _currentPresetName.value = "Custom"
    }

    fun toggleVocalReduction() = setVocalReduction(!_isVocalReductionActive.value)

    fun setVocalReduction(enabled: Boolean) {
        if (_isVocalReductionActive.value == enabled) return
        _isVocalReductionActive.value = enabled
        if (enabled) {
            preVocalReductionGains = floatArrayOf(
                _eqBand60Hz.value,
                _eqBand230Hz.value,
                _eqBand910Hz.value,
                _eqBand4kHz.value,
                _eqBand14kHz.value
            )
            audioEngine.setBandGain(0, (_eqBand60Hz.value + 1.5f).coerceAtMost(12f))
            audioEngine.setBandGain(1, (_eqBand230Hz.value - 3.0f).coerceAtLeast(-12f))
            audioEngine.setBandGain(2, -12.0f)
            audioEngine.setBandGain(3, -9.0f)
            audioEngine.setBandGain(4, _eqBand14kHz.value)
        } else {
            preVocalReductionGains?.let { gains ->
                for (i in gains.indices) audioEngine.setBandGain(i, gains[i])
            }
        }
    }

    fun selectPreset(preset: EqualizerPresetEntity) {
        _currentPresetName.value = preset.name
        _eqBand60Hz.value = preset.band60Hz
        _eqBand230Hz.value = preset.band230Hz
        _eqBand910Hz.value = preset.band910Hz
        _eqBand4kHz.value = preset.band4kHz
        _eqBand14kHz.value = preset.band14kHz
        _eqBassBoost.value = preset.bassBoost
        _eqVirtualizer.value = preset.virtualizer
        audioEngine.applyPreset(preset)
    }

    fun saveCustomPreset(name: String) {
        scope.launch {
            val preset = EqualizerPresetEntity(
                name = name,
                isCustom = true,
                band60Hz = _eqBand60Hz.value,
                band230Hz = _eqBand230Hz.value,
                band910Hz = _eqBand910Hz.value,
                band4kHz = _eqBand4kHz.value,
                band14kHz = _eqBand14kHz.value,
                bassBoost = _eqBassBoost.value,
                virtualizer = _eqVirtualizer.value
            )
            repository.savePreset(preset)
            _currentPresetName.value = name
        }
    }

    fun deletePreset(preset: EqualizerPresetEntity) {
        scope.launch {
            repository.deletePreset(preset)
            if (_currentPresetName.value == preset.name) {
                _currentPresetName.value = "Flat"
            }
        }
    }

    fun importCustomPreset(
        name: String,
        b60: Float,
        b230: Float,
        b910: Float,
        b4k: Float,
        b14k: Float,
        bass: Float,
        virt: Float
    ) {
        scope.launch {
            repository.savePreset(
                EqualizerPresetEntity(
                    name = name,
                    isCustom = true,
                    band60Hz = b60.coerceIn(-15f, 15f),
                    band230Hz = b230.coerceIn(-15f, 15f),
                    band910Hz = b910.coerceIn(-15f, 15f),
                    band4kHz = b4k.coerceIn(-15f, 15f),
                    band14kHz = b14k.coerceIn(-15f, 15f),
                    bassBoost = bass.coerceIn(0f, 100f),
                    virtualizer = virt.coerceIn(0f, 100f)
                )
            )
        }
    }

    fun createPlaylist(name: String, initialSongIds: List<String> = emptyList()) {
        scope.launch {
            val id = "playlist_" + System.currentTimeMillis()
            val initialJson = JSONArray(initialSongIds.distinct()).toString()
            repository.insertPlaylist(PlaylistEntity(id = id, name = name, songIdsJson = initialJson))
        }
    }

    fun deletePlaylist(playlistId: String) {
        scope.launch {
            repository.deletePlaylistById(playlistId)
            if (activePlaylist.value?.id == playlistId) {
                activePlaylist.value = null
            }
        }
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        scope.launch {
            val playlist = songDao.getPlaylistById(playlistId) ?: return@launch
            val updated = playlist.copy(name = newName.trim())
            repository.insertPlaylist(updated)
            if (activePlaylist.value?.id == playlistId) {
                activePlaylist.value = updated
            }
        }
    }

    fun addSongToPlaylist(songId: String, playlistId: String) {
        scope.launch {
            val playlist = songDao.getPlaylistById(playlistId) ?: return@launch
            val ids = parsePlaylistIds(playlist.songIdsJson).toMutableList()
            if (!ids.contains(songId)) {
                ids.add(songId)
                repository.insertPlaylist(playlist.copy(songIdsJson = JSONArray(ids).toString()))
            }
        }
    }

    fun removeSongFromPlaylist(songId: String, playlistId: String) {
        scope.launch {
            val playlist = songDao.getPlaylistById(playlistId) ?: return@launch
            val ids = parsePlaylistIds(playlist.songIdsJson).toMutableList()
            if (ids.remove(songId)) {
                repository.insertPlaylist(playlist.copy(songIdsJson = JSONArray(ids).toString()))
            }
        }
    }

    companion object {
        private const val TAG = "PlaylistAndEqDelegate"

        internal fun parsePlaylistIds(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val array = JSONArray(raw)
                List(array.length()) { array.getString(it) }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing playlist song IDs", e)
                emptyList()
            }
        }
    }
}
