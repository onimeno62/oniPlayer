package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.preferences.PlayerSettingsStore
import com.example.ui.components.button.OniIconButton
import com.example.ui.components.button.OniIconButtonStyle
import com.example.ui.components.surface.OniSurface
import com.example.ui.components.surface.OniSurfaceVariant
import com.example.ui.theme.OniSkin
import com.example.ui.viewmodel.MusicPlayerViewModel
import java.util.Locale
import kotlin.math.abs

@Composable
fun EqualizerScreen(viewModel: MusicPlayerViewModel) {
    val presets by viewModel.allPresets.collectAsStateWithLifecycle()
    val activePresetName by viewModel.currentPresetName.collectAsStateWithLifecycle()
    val band60Hz by viewModel.eqBand60Hz.collectAsStateWithLifecycle()
    val band230Hz by viewModel.eqBand230Hz.collectAsStateWithLifecycle()
    val band910Hz by viewModel.eqBand910Hz.collectAsStateWithLifecycle()
    val band4kHz by viewModel.eqBand4kHz.collectAsStateWithLifecycle()
    val band14kHz by viewModel.eqBand14kHz.collectAsStateWithLifecycle()
    val bassBoost by viewModel.eqBassBoost.collectAsStateWithLifecycle()
    val virtualizer by viewModel.eqVirtualizer.collectAsStateWithLifecycle()
    val playerSettings by viewModel.playerSettings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameToSave by remember { mutableStateOf("") }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .padding(horizontal = OniSkin.spacing.screenHorizontal, vertical = OniSkin.spacing.sm)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Acoustic Tuning", style = OniSkin.typography.displayMedium, fontWeight = FontWeight.Bold, color = OniSkin.colors.textPrimary)
                    Text("Parametric EQ, stereo balance, ReplayGain & output profiles", style = OniSkin.typography.bodySmall, color = OniSkin.colors.textSecondary)
                }
                IconButton(onClick = { showSaveDialog = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Save, contentDescription = "Save Custom Preset", tint = OniSkin.colors.primary)
                }
            }

            EqualizerSectionLabel("PRESET SOUNDSTAGES")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)) {
                items(presets) { preset ->
                    val isActive = activePresetName == preset.name
                    OniSurface(
                        variant = if (isActive) OniSurfaceVariant.Elevated else OniSurfaceVariant.Outlined,
                        shape = OniSkin.shapes.chip,
                        containerColor = if (isActive) OniSkin.colors.primary.copy(alpha = 0.14f) else null,
                        onClick = { viewModel.selectPreset(preset) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).semantics { selected = isActive }
                    ) {
                        Row(modifier = Modifier.padding(horizontal = OniSkin.spacing.md, vertical = OniSkin.spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                            Text(preset.name, style = OniSkin.typography.labelLarge, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium, color = if (isActive) OniSkin.colors.primary else OniSkin.colors.textPrimary)
                            if (preset.isCustom) {
                                Spacer(modifier = Modifier.width(OniSkin.spacing.xs))
                                OniIconButton(
                                    icon = Icons.Default.Close,
                                    contentDescription = "Delete custom preset",
                                    onClick = {
                                        viewModel.deletePreset(preset)
                                        Toast.makeText(context, "Preset deleted", Toast.LENGTH_SHORT).show()
                                    },
                                    style = OniIconButtonStyle.Ghost,
                                    iconSize = 24.dp
                                )
                            }
                        }
                    }
                }
            }

            EqualizerSectionLabel("FREQUENCY RESPONSE BANDS (dB)")
            OniSurface(variant = OniSurfaceVariant.Soft, shape = OniSkin.shapes.card) {
                Column(modifier = Modifier.padding(OniSkin.spacing.md)) {
                    EqualizerSliderRow("60 Hz (Sub Bass)", band60Hz, OniSkin.colors.primary) { viewModel.updateBand(0, it) }
                    EqualizerSliderRow("230 Hz (Punchy Bass)", band230Hz, OniSkin.colors.primary) { viewModel.updateBand(1, it) }
                    EqualizerSliderRow("910 Hz (Acoustic Vocals)", band910Hz, OniSkin.colors.primary) { viewModel.updateBand(2, it) }
                    EqualizerSliderRow("4 kHz (Detail / Presence)", band4kHz, OniSkin.colors.primary) { viewModel.updateBand(3, it) }
                    EqualizerSliderRow("14 kHz (Air / Sparkle)", band14kHz, OniSkin.colors.primary) { viewModel.updateBand(4, it) }
                }
            }

            EqualizerSectionLabel("SPATIAL AUDIO EXPANSION")
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val compact = maxWidth < 420.dp
                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)) {
                        EffectCard("Sub-Bass", Icons.Default.Hearing, bassBoost, OniSkin.colors.primary, "% boost", Modifier.fillMaxWidth()) { viewModel.updateBassBoost(it) }
                        EffectCard("Spatializer", Icons.Default.SurroundSound, virtualizer, OniSkin.colors.accentSecondary, "% width", Modifier.fillMaxWidth()) { viewModel.updateVirtualizer(it) }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)) {
                        EffectCard("Sub-Bass", Icons.Default.Hearing, bassBoost, OniSkin.colors.primary, "% boost", Modifier.weight(1f)) { viewModel.updateBassBoost(it) }
                        EffectCard("Spatializer", Icons.Default.SurroundSound, virtualizer, OniSkin.colors.accentSecondary, "% width", Modifier.weight(1f)) { viewModel.updateVirtualizer(it) }
                    }
                }
            }

            EqualizerSectionLabel("STEREO BALANCE & LOUDNESS")
            OniSurface(variant = OniSurfaceVariant.Soft, shape = OniSkin.shapes.card) {
                Column(modifier = Modifier.padding(OniSkin.spacing.md), verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)) {
                    val balance = playerSettings.stereoBalance
                    val balanceLabel = when {
                        abs(balance) < 0.02f -> "Center"
                        balance < 0f -> "L ${(-balance * 100).toInt()}%"
                        else -> "R ${(balance * 100).toInt()}%"
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Stereo L/R Balance", style = OniSkin.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = OniSkin.colors.textPrimary)
                            Text("Shift output left or right for uneven drivers or hearing", style = OniSkin.typography.caption, color = OniSkin.colors.textSecondary)
                        }
                        TextButton(
                            onClick = { PlayerSettingsStore.update(context, PlayerSettingsStore.STEREO_BALANCE, 0f) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("eq_balance_reset")
                        ) {
                            Text(balanceLabel, style = OniSkin.typography.caption, fontWeight = FontWeight.Bold, color = OniSkin.colors.primary)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("L", style = OniSkin.typography.labelMedium, color = OniSkin.colors.textSecondary)
                        Slider(
                            value = balance,
                            onValueChange = { value ->
                                val snapped = if (abs(value) < 0.04f) 0f else value
                                PlayerSettingsStore.update(context, PlayerSettingsStore.STEREO_BALANCE, snapped)
                            },
                            valueRange = -1f..1f,
                            modifier = Modifier.weight(1f).padding(horizontal = OniSkin.spacing.xs).testTag("eq_balance_slider"),
                            colors = SliderDefaults.colors(thumbColor = OniSkin.colors.primary, activeTrackColor = OniSkin.colors.primary, inactiveTrackColor = OniSkin.colors.outline.copy(alpha = 0.35f))
                        )
                        Text("R", style = OniSkin.typography.labelMedium, color = OniSkin.colors.textSecondary)
                    }

                    HorizontalDivider(color = OniSkin.colors.outline.copy(alpha = 0.2f))

                    Column(verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)) {
                        Text("ReplayGain / Loudness Leveling", style = OniSkin.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = OniSkin.colors.textPrimary)
                        val modes = listOf(0 to "Off", 1 to "Track", 2 to "Album")
                        Row(horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)) {
                            modes.forEach { (id, label) ->
                                val selectedMode = playerSettings.replayGainMode == id
                                FilterChip(
                                    selected = selectedMode,
                                    onClick = { PlayerSettingsStore.update(context, PlayerSettingsStore.REPLAY_GAIN_MODE, id) },
                                    label = { Text(label) },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("eq_rg_$id")
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = OniSkin.colors.outline.copy(alpha = 0.2f))

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Preamp Loudness Boost", style = OniSkin.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = OniSkin.colors.textPrimary)
                            Text("+${String.format(Locale.US, "%.1f", playerSettings.loudnessBoostDb)} dB", style = OniSkin.typography.caption, fontWeight = FontWeight.Bold, color = OniSkin.colors.primary)
                        }
                        Slider(
                            value = playerSettings.loudnessBoostDb,
                            onValueChange = { PlayerSettingsStore.update(context, PlayerSettingsStore.LOUDNESS_BOOST_DB, it) },
                            valueRange = 0f..15f,
                            modifier = Modifier.testTag("eq_loudness_boost_slider"),
                            colors = SliderDefaults.colors(thumbColor = OniSkin.colors.primary, activeTrackColor = OniSkin.colors.primary, inactiveTrackColor = OniSkin.colors.outline.copy(alpha = 0.35f))
                        )
                    }
                }
            }

            EqualizerSectionLabel("PER-OUTPUT AUTO-SWITCH PRESETS")
            OniSurface(variant = OniSurfaceVariant.Soft, shape = OniSkin.shapes.card) {
                Column(modifier = Modifier.padding(OniSkin.spacing.md), verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)) {
                    Text(
                        "Automatically load a matching EQ preset when switching between phone speaker, wired headphones, or Bluetooth.",
                        style = OniSkin.typography.caption,
                        color = OniSkin.colors.textSecondary
                    )
                    val presetOptions = listOf("" to "Keep current") + presets.map { it.name to it.name }
                    OutputPresetRow(
                        label = "Speaker",
                        icon = Icons.Default.Speaker,
                        selectedPreset = playerSettings.eqPresetSpeaker,
                        options = presetOptions,
                        onSelect = { PlayerSettingsStore.update(context, PlayerSettingsStore.EQ_PRESET_SPEAKER, it) }
                    )
                    HorizontalDivider(color = OniSkin.colors.outline.copy(alpha = 0.2f))
                    OutputPresetRow(
                        label = "Wired Headphones",
                        icon = Icons.Default.Headphones,
                        selectedPreset = playerSettings.eqPresetWired,
                        options = presetOptions,
                        onSelect = { PlayerSettingsStore.update(context, PlayerSettingsStore.EQ_PRESET_WIRED, it) }
                    )
                    HorizontalDivider(color = OniSkin.colors.outline.copy(alpha = 0.2f))
                    OutputPresetRow(
                        label = "Bluetooth",
                        icon = Icons.Default.BluetoothAudio,
                        selectedPreset = playerSettings.eqPresetBluetooth,
                        options = presetOptions,
                        onSelect = { PlayerSettingsStore.update(context, PlayerSettingsStore.EQ_PRESET_BLUETOOTH, it) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(OniSkin.spacing.xxl))
        }
    }

    if (showSaveDialog) {
        Dialog(onDismissRequest = { showSaveDialog = false }) {
            OniSurface(variant = OniSurfaceVariant.Elevated, shape = OniSkin.shapes.dialog, modifier = Modifier.fillMaxWidth().padding(OniSkin.spacing.md)) {
                Column(modifier = Modifier.padding(OniSkin.spacing.xl)) {
                    Text("Save Personal Preset", style = OniSkin.typography.titleMedium, fontWeight = FontWeight.Bold, color = OniSkin.colors.textPrimary)
                    Spacer(modifier = Modifier.height(OniSkin.spacing.xs))
                    Text("Save current frequency filter bands configuration to custom preset library.", style = OniSkin.typography.bodySmall, color = OniSkin.colors.textSecondary)
                    Spacer(modifier = Modifier.height(OniSkin.spacing.md))
                    OutlinedTextField(
                        value = presetNameToSave,
                        onValueChange = { presetNameToSave = it },
                        placeholder = { Text("My Preset Name", style = OniSkin.typography.bodyMedium, color = OniSkin.colors.textSecondary) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = OniSkin.typography.bodyMedium,
                        shape = OniSkin.shapes.button,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = OniSkin.colors.textPrimary,
                            unfocusedTextColor = OniSkin.colors.textPrimary,
                            focusedBorderColor = OniSkin.colors.primary,
                            unfocusedBorderColor = OniSkin.colors.outline,
                            cursorColor = OniSkin.colors.primary
                        )
                    )
                    Spacer(modifier = Modifier.height(OniSkin.spacing.lg))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(
                            onClick = { showSaveDialog = false },
                            shape = OniSkin.shapes.button,
                            colors = ButtonDefaults.textButtonColors(contentColor = OniSkin.colors.primary)
                        ) { Text("Cancel", style = OniSkin.typography.labelLarge) }
                        Spacer(modifier = Modifier.width(OniSkin.spacing.xs))
                        Button(
                            onClick = {
                                if (presetNameToSave.isNotBlank()) {
                                    viewModel.saveCustomPreset(presetNameToSave.trim())
                                    Toast.makeText(context, "Preset saved!", Toast.LENGTH_SHORT).show()
                                    showSaveDialog = false
                                    presetNameToSave = ""
                                }
                            },
                            shape = OniSkin.shapes.button,
                            colors = ButtonDefaults.buttonColors(containerColor = OniSkin.colors.primary, contentColor = OniSkin.colors.onPrimary)
                        ) { Text("Save", style = OniSkin.typography.labelLarge, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutputPresetRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selectedPreset: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val displayValue = options.firstOrNull { it.first == selectedPreset }?.second ?: "Keep current"
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(icon, contentDescription = null, tint = OniSkin.colors.primary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(OniSkin.spacing.sm))
            Text(label, style = OniSkin.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = OniSkin.colors.textPrimary)
        }
        Box {
            TextButton(onClick = { expanded = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(displayValue, style = OniSkin.typography.labelMedium, color = OniSkin.colors.primary)
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = OniSkin.colors.primary)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (value, title) ->
                    DropdownMenuItem(
                        text = { Text(title, fontWeight = if (value == selectedPreset) FontWeight.Bold else FontWeight.Normal) },
                        onClick = {
                            onSelect(value)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EqualizerSectionLabel(text: String) {
    Text(text, style = OniSkin.typography.labelMedium, fontWeight = FontWeight.Bold, color = OniSkin.colors.primary)
}

@Composable
private fun EffectCard(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, value: Float, tint: Color, suffix: String, modifier: Modifier, onValueChange: (Float) -> Unit) {
    OniSurface(variant = OniSurfaceVariant.Soft, shape = OniSkin.shapes.card, modifier = modifier) {
        Column(modifier = Modifier.padding(OniSkin.spacing.md), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
            Spacer(modifier = Modifier.height(OniSkin.spacing.xs))
            Text(title, style = OniSkin.typography.bodyMedium, fontWeight = FontWeight.Bold, color = OniSkin.colors.textPrimary)
            Slider(value = value, onValueChange = onValueChange, valueRange = 0f..100f, colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint, inactiveTrackColor = OniSkin.colors.outline.copy(alpha = 0.35f)))
            Text("${value.toInt()}$suffix", style = OniSkin.typography.caption, fontWeight = FontWeight.Bold, color = tint)
        }
    }
}

@Composable
fun EqualizerSliderRow(label: String, value: Float, accentColor: Color, onValueChange: (Float) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = OniSkin.spacing.xs)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = OniSkin.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = OniSkin.colors.textPrimary)
            Text("${if (value >= 0) "+" else ""}${String.format(Locale.US, "%.1f", value)} dB", style = OniSkin.typography.caption, fontWeight = FontWeight.Bold, color = accentColor)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = -15f..15f, colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor, inactiveTrackColor = OniSkin.colors.outline.copy(alpha = 0.35f)))
    }
}
