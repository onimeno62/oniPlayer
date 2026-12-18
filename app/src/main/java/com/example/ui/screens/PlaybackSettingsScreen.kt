package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.preferences.PlayerSettingsStore
import com.example.ui.viewmodel.MusicPlayerViewModel
import kotlin.math.abs
import kotlin.math.roundToInt

private val SpeedPresets = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private val DelayPresets = listOf(0, 1, 2, 3, 5, 10, 15, 30, 60)
private val CrossfadeCurveLabels = listOf("Linear", "Equal power", "Slow fade", "Fast cut")
private val SleepFadePresets = listOf(0, 15, 30, 60)

/** Playback behaviour: transitions, speed/pitch, sleep timer, queue behaviour, audio focus and outputs. */
@Composable
fun PlaybackSettingsScreen(
    viewModel: MusicPlayerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current.applicationContext
    val nextSongDelaySeconds by viewModel.nextSongDelaySeconds.collectAsStateWithLifecycle()
    val crossfadeEnabled by viewModel.crossfadeEnabled.collectAsStateWithLifecycle()
    val crossfadeDurationSeconds by viewModel.crossfadeDurationSeconds.collectAsStateWithLifecycle()
    val settings by rememberPlayerSettings()

    SettingsPage(
        title = "Playback",
        subtitle = "Choose how songs transition, pace playback, and tune smart timers.",
        onBack = onBack,
        backButtonTestTag = "playback_back_button"
    ) {
        item {
            SettingSection(
                title = "Transitions",
                description = "Crossfade, gapless flow, and pause between tracks."
            ) {
                SwitchSettingRow(
                    title = "Gapless playback",
                    description = "Eliminate silence between consecutive tracks on live or concept albums.",
                    checked = settings.gaplessEnabled,
                    onCheckedChange = { PlayerSettingsStore.update(context, PlayerSettingsStore.GAPLESS_ENABLED, it) },
                    testTag = "setting_gapless_enabled"
                )
                SettingDivider()
                SwitchSettingRow(
                    title = "Crossfade",
                    description = "Gradually fades between tracks.",
                    checked = crossfadeEnabled,
                    onCheckedChange = { viewModel.setCrossfadeEnabled(it) },
                    testTag = "setting_crossfade_enabled"
                )
                if (crossfadeEnabled) {
                    SettingDivider()
                    SliderSettingRow(
                        title = "Crossfade duration",
                        value = crossfadeDurationSeconds.toFloat(),
                        onValueChange = { viewModel.setCrossfadeDurationSeconds(it.toInt()) },
                        valueRange = 1f..20f,
                        valueFormatter = { value -> "${value.toInt()} s" },
                        testTag = "setting_crossfade_duration"
                    )
                    SettingDivider()
                    SettingsChoiceRow(
                        title = "Crossfade curve",
                        description = "Equal power keeps perceived loudness steady during fades.",
                        options = CrossfadeCurveLabels,
                        selectedIndex = settings.crossfadeCurve.coerceIn(0, CrossfadeCurveLabels.lastIndex),
                        onSelect = { PlayerSettingsStore.update(context, PlayerSettingsStore.CROSSFADE_CURVE, it) },
                        testTag = "setting_crossfade_curve"
                    )
                }
                SettingDivider()
                SettingsChoiceRow(
                    title = "Pause between songs",
                    description = "Insert a countdown pause before the next song begins.",
                    options = DelayPresets.map { if (it == 0) "Off" else "${it}s" },
                    selectedIndex = DelayPresets.indexOf(nextSongDelaySeconds),
                    onSelect = { viewModel.setNextSongDelaySeconds(DelayPresets[it]) },
                    testTag = "setting_playback_delay_presets"
                )
                SliderSettingRow(
                    title = "Custom pause duration",
                    value = nextSongDelaySeconds.toFloat().coerceIn(0f, 120f),
                    onValueChange = { viewModel.setNextSongDelaySeconds(it.roundToInt()) },
                    valueRange = 0f..120f,
                    valueFormatter = { seconds ->
                        val s = seconds.roundToInt()
                        when {
                            s <= 0 -> "Off"
                            s < 60 -> "$s s"
                            s % 60 == 0 -> "${s / 60}m"
                            else -> "${s / 60}m ${s % 60}s"
                        }
                    },
                    testTag = "setting_playback_delay"
                )
                if (crossfadeEnabled && nextSongDelaySeconds > 0) {
                    SettingsNote("Both Crossfade and Pause between songs are active. The pause timer runs at the end of a track instead of overlapping with crossfade.")
                }
            }
        }

        item {
            SettingSection(
                title = "Smart sleep timer",
                description = "Gentle fade-out behavior when the sleep timer finishes."
            ) {
                SettingsChoiceRow(
                    title = "Fade-out duration",
                    description = "Gradually lowers volume before pausing playback.",
                    options = SleepFadePresets.map { if (it == 0) "Instant" else "${it}s" },
                    selectedIndex = SleepFadePresets.indexOf(settings.sleepFadeOutSeconds),
                    onSelect = { PlayerSettingsStore.update(context, PlayerSettingsStore.SLEEP_FADE_OUT_SECONDS, SleepFadePresets[it]) },
                    testTag = "setting_sleep_fade_out"
                )
                SettingsNote("Use the Player tools sheet for End of track, Finish queue, +5m quick extend, and A-B loop markers.")
            }
        }

        item {
            SettingSection(
                title = "Speed & pitch",
                description = "Playback rate and pitch controls."
            ) {
                SettingsChoiceRow(
                    title = "Quick speed",
                    options = SpeedPresets.map { formatPlaybackRate(it) },
                    selectedIndex = SpeedPresets.indexOfFirst { abs(it - settings.playbackSpeed) < 0.001f },
                    onSelect = { PlayerSettingsStore.update(context, PlayerSettingsStore.PLAYBACK_SPEED, SpeedPresets[it]) },
                    testTag = "setting_speed_presets"
                )
                SettingDivider()
                SliderSettingRow(
                    title = "Playback speed",
                    value = settings.playbackSpeed.coerceIn(0.5f, 2f),
                    onValueChange = { PlayerSettingsStore.update(context, PlayerSettingsStore.PLAYBACK_SPEED, (it * 20f).roundToInt() / 20f) },
                    valueRange = 0.5f..2f,
                    steps = 29,
                    valueFormatter = { formatPlaybackRate(it) },
                    testTag = "setting_playback_speed"
                )
                SettingDivider()
                SwitchSettingRow(
                    title = "Pitch lock",
                    description = "Keep original vocal pitch (1x) when changing playback speed.",
                    checked = settings.pitchLock,
                    onCheckedChange = { locked ->
                        PlayerSettingsStore.update(context, PlayerSettingsStore.PITCH_LOCK, locked)
                        if (locked) PlayerSettingsStore.update(context, PlayerSettingsStore.PLAYBACK_PITCH, 1f)
                    },
                    testTag = "setting_pitch_lock"
                )
                if (!settings.pitchLock) {
                    SettingDivider()
                    SliderSettingRow(
                        title = "Pitch",
                        value = settings.playbackPitch.coerceIn(0.5f, 2f),
                        onValueChange = { PlayerSettingsStore.update(context, PlayerSettingsStore.PLAYBACK_PITCH, (it * 20f).roundToInt() / 20f) },
                        valueRange = 0.5f..2f,
                        steps = 29,
                        valueFormatter = { formatPlaybackRate(it) },
                        testTag = "setting_playback_pitch"
                    )
                }
                if (settings.playbackSpeed != 1f || settings.playbackPitch != 1f || settings.pitchLock) {
                    SettingDivider()
                    SettingsActionRow(
                        title = "Reset to normal",
                        description = "Back to 1x speed and original pitch.",
                        icon = Icons.Default.RestartAlt,
                        showChevron = false,
                        onClick = {
                            PlayerSettingsStore.update(context, PlayerSettingsStore.PITCH_LOCK, false)
                            PlayerSettingsStore.resetSpeedAndPitch(context)
                        },
                        testTag = "setting_reset_speed_pitch"
                    )
                }
            }
        }

        item {
            SettingSection(
                title = "Behavior",
                description = "Controls for previous, resume, and silence skipping."
            ) {
                SwitchSettingRow(
                    title = "Restart song on previous",
                    description = "After 3 seconds, Previous restarts the current song instead of jumping back.",
                    checked = settings.rewindOnPrevious,
                    onCheckedChange = { PlayerSettingsStore.update(context, PlayerSettingsStore.REWIND_ON_PREVIOUS, it) },
                    testTag = "setting_rewind_on_previous"
                )
                SettingDivider()
                SwitchSettingRow(
                    title = "Remember position",
                    description = "Reopen the app exactly where you left off in the current song.",
                    checked = settings.rememberPosition,
                    onCheckedChange = { PlayerSettingsStore.update(context, PlayerSettingsStore.REMEMBER_POSITION, it) },
                    testTag = "setting_remember_position"
                )
                SettingDivider()
                SwitchSettingRow(
                    title = "Skip silence",
                    description = "Trim silent gaps inside tracks. Best for spoken word.",
                    checked = settings.skipSilence,
                    onCheckedChange = { PlayerSettingsStore.update(context, PlayerSettingsStore.SKIP_SILENCE, it) },
                    testTag = "setting_skip_silence"
                )
            }
        }

        item {
            SettingSection(
                title = "Audio focus & outputs",
                description = "Audio focus and output-device behavior."
            ) {
                SwitchSettingRow(
                    title = "Pause for other audio",
                    description = "Pause for calls and other players, duck for short sounds, then resume automatically.",
                    checked = settings.handleAudioFocus,
                    onCheckedChange = { PlayerSettingsStore.update(context, PlayerSettingsStore.HANDLE_AUDIO_FOCUS, it) },
                    testTag = "setting_audio_focus"
                )
                SettingDivider()
                SwitchSettingRow(
                    title = "Pause on headphone disconnect",
                    description = "Stop playback when wired or Bluetooth headphones disconnect.",
                    checked = settings.pauseOnDisconnect,
                    onCheckedChange = { PlayerSettingsStore.update(context, PlayerSettingsStore.PAUSE_ON_DISCONNECT, it) },
                    testTag = "setting_pause_on_disconnect"
                )
                SettingDivider()
                SwitchSettingRow(
                    title = "Resume on Bluetooth connect",
                    description = "Automatically resume your last track when a trusted headset connects.",
                    checked = settings.bluetoothAutoResume,
                    onCheckedChange = { PlayerSettingsStore.update(context, PlayerSettingsStore.BLUETOOTH_AUTO_RESUME, it) },
                    testTag = "setting_bt_auto_resume"
                )
            }
        }
    }
}
