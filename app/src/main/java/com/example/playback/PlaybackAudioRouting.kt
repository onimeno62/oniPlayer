package com.example.playback

import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.LoudnessEnhancer
import android.os.Handler
import android.util.Log
import androidx.media3.common.C
import com.example.data.preferences.PlayerSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections

/**
 * Isolates hardware audio output route classification, ReplayGain/fade master volume math,
 * and optional LoudnessEnhancer lifecycle management from [PlaybackController].
 */
internal class PlaybackAudioRouting(
    private val audioManager: AudioManager
) {
    private var lastOutputRoute: AudioOutputRoute? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var loudnessSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private val replayGainCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, ReplayGainTags>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ReplayGainTags>?): Boolean =
                size > MAX_RG_CACHE_SIZE
        }
    )
    private val replayGainLoading = Collections.synchronizedSet(mutableSetOf<String>())

    fun cachedReplayGain(filePath: String?): ReplayGainTags? {
        if (filePath.isNullOrBlank()) return null
        return replayGainCache[filePath]
    }

    fun loadReplayGainAsync(
        filePath: String?,
        scope: CoroutineScope,
        onLoaded: () -> Unit
    ) {
        if (filePath.isNullOrBlank() || replayGainCache.containsKey(filePath)) return
        if (!replayGainLoading.add(filePath)) return
        scope.launch {
            try {
                val tags = withContext(Dispatchers.IO) { ReplayGainTagReader.readFromFile(filePath) }
                replayGainCache[filePath] = tags
                if (!tags.isEmpty) onLoaded()
            } finally {
                replayGainLoading.remove(filePath)
            }
        }
    }

    fun registerAudioDeviceCallback(callback: AudioDeviceCallback, handler: Handler) {
        runCatching { audioManager.registerAudioDeviceCallback(callback, handler) }
    }

    fun unregisterAudioDeviceCallback(callback: AudioDeviceCallback) {
        runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
    }

    fun currentOutputRoute(): AudioOutputRoute {
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull().orEmpty()
        return classifyDeviceTypes(outputs.map { it.type })
    }

    fun selectPresetNameForRoute(settings: PlayerSettings, force: Boolean): String? {
        val route = currentOutputRoute()
        if (!force && route == lastOutputRoute) return null
        lastOutputRoute = route
        return presetNameFor(settings, route).takeIf { it.isNotEmpty() }
    }

    fun applyLoudnessBoost(sessionId: Int, gainDb: Float) {
        val gainMb = (gainDb * 100f).toInt()
        try {
            if (gainMb <= 0 || sessionId <= 0 || sessionId == C.AUDIO_SESSION_ID_UNSET) {
                loudnessEnhancer?.setEnabled(false)
                return
            }
            val supported = runCatching {
                AudioEffect.queryEffects()?.any { it.type == AudioEffect.EFFECT_TYPE_LOUDNESS_ENHANCER } == true
            }.getOrDefault(false)
            if (!supported) {
                loudnessEnhancer?.setEnabled(false)
                return
            }
            if (loudnessEnhancer == null || loudnessSessionId != sessionId) {
                loudnessEnhancer?.release()
                loudnessEnhancer = LoudnessEnhancer(sessionId)
                loudnessSessionId = sessionId
            }
            loudnessEnhancer?.setTargetGain(gainMb)
            loudnessEnhancer?.setEnabled(true)
        } catch (t: Throwable) {
            Log.w(TAG, "LoudnessEnhancer unavailable", t)
            releaseLoudness()
        }
    }

    fun releaseLoudness() {
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        loudnessSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    companion object {
        private const val TAG = "PlaybackAudioRouting"
        private const val MAX_RG_CACHE_SIZE = 256

        internal fun classifyDeviceTypes(deviceTypes: Collection<Int>): AudioOutputRoute = when {
            deviceTypes.any {
                it == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it == AudioDeviceInfo.TYPE_BLE_SPEAKER
            } -> AudioOutputRoute.BLUETOOTH
            deviceTypes.any {
                it == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it == AudioDeviceInfo.TYPE_USB_DEVICE
            } -> AudioOutputRoute.WIRED
            else -> AudioOutputRoute.SPEAKER
        }

        internal fun presetNameFor(settings: PlayerSettings, route: AudioOutputRoute): String = when (route) {
            AudioOutputRoute.SPEAKER -> settings.eqPresetSpeaker
            AudioOutputRoute.WIRED -> settings.eqPresetWired
            AudioOutputRoute.BLUETOOTH -> settings.eqPresetBluetooth
        }.trim()

        internal fun computeMasterVolume(
            crossfadeGain: Float,
            sleepFadeMultiplier: Float,
            replayGainMode: Int,
            format: String?,
            bitrate: Int,
            replayGainTags: ReplayGainTags? = null
        ): Float {
            val rg = ReplayGainTagReader.resolveMultiplier(
                mode = replayGainMode,
                tags = replayGainTags,
                format = format,
                bitrate = bitrate
            )
            return (crossfadeGain * sleepFadeMultiplier * rg).coerceIn(0f, 1f)
        }
    }
}
