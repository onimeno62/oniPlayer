package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.button.OniPrimaryButton
import com.example.ui.components.button.OniSecondaryButton
import com.example.ui.components.music.OniArtwork
import com.example.ui.components.playback.OniPlaybackProgress
import com.example.ui.player.AudioVisualizerMode
import com.example.ui.player.SeekBarStyle
import com.example.ui.theme.OniSkin
import com.example.ui.viewmodel.MusicPlayerViewModel

/**
 * Complete Appearance settings screen for oniPlayer Default Skin.
 * Every control is genuinely wired to persisted preferences and reflected live across the app.
 */
@Composable
fun AppearanceSettingsScreen(
    viewModel: MusicPlayerViewModel,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit = { viewModel.selectTab(1) },
    onOpenWidgets: () -> Unit = {}
) {
    val context = LocalContext.current
    val selectedThemeOption by viewModel.selectedThemeOption.collectAsStateWithLifecycle()
    val materialYouEnabled by viewModel.materialYouEnabled.collectAsStateWithLifecycle()
    val useArtworkAccent by viewModel.useArtworkAccent.collectAsStateWithLifecycle()
    val customAccentColor by viewModel.customAccentColor.collectAsStateWithLifecycle()
    val uiFontScale by viewModel.uiFontScale.collectAsStateWithLifecycle()
    val glassEffectEnabled by viewModel.glassEffectEnabled.collectAsStateWithLifecycle()
    val blurStrength by viewModel.blurStrength.collectAsStateWithLifecycle()
    val cornerRadius by viewModel.cornerRadius.collectAsStateWithLifecycle()
    val backgroundTransparency by viewModel.backgroundTransparency.collectAsStateWithLifecycle()
    val nowPlayingEffect by viewModel.nowPlayingEffect.collectAsStateWithLifecycle()
    val selectedSeekBarStyle by viewModel.playerSeekBarStyle.collectAsStateWithLifecycle()
    val selectedLyricMode by viewModel.playerLyricMode.collectAsStateWithLifecycle()
    val selectedLineCount by viewModel.playerLyricLines.collectAsStateWithLifecycle()
    val audioVisualizerMode by viewModel.playerAudioVisualizer.collectAsStateWithLifecycle()
    val showPlayerBottomNav by viewModel.playerBottomNav.collectAsStateWithLifecycle()
    val playerLayoutStyle by viewModel.playerLayoutStyle.collectAsStateWithLifecycle()
    val isSystemDark = isSystemInDarkTheme()

    var showResetDialog by remember { mutableStateOf(false) }
    var pendingVisualizerMode by remember { mutableStateOf<Int?>(null) }

    val visualizerPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val requested = pendingVisualizerMode
        pendingVisualizerMode = null
        if (granted && requested != null) {
            viewModel.setPlayerAudioVisualizer(requested)
        }
    }

    // Interactive seek bar preview state
    var previewPositionMs by remember { mutableLongStateOf(68_000L) }
    var previewPlaying by remember { mutableStateOf(true) }
    val previewDurationMs = 180_000L

    val activeSeekStyle = SeekBarStyle.entries.getOrElse(selectedSeekBarStyle) { SeekBarStyle.SIMPLE }
    val accentSourceLabel = when {
        useArtworkAccent -> "Song Artwork"
        materialYouEnabled -> "Material You"
        else -> customAccentColor
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SettingsSubscreenHeader(
            title = "Appearance",
            subtitle = "Custom themes, colors, surfaces, and player styling",
            onBack = onBack,
            backButtonTestTag = "appearance_back_button"
        )

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .padding(horizontal = OniSkin.spacing.screenHorizontal),
            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.section),
            contentPadding = PaddingValues(top = OniSkin.spacing.xs, bottom = 96.dp)
        ) {
            // Live Preview Section
            item {
                SettingSection(
                    title = "Live Token Preview",
                    description = "Shows your active theme, accent color, surface glass, and corner radius in real time."
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        OniSkin.colors.primary.copy(alpha = 0.14f),
                                        OniSkin.colors.accentSecondary.copy(alpha = 0.06f),
                                        OniSkin.colors.background.copy(alpha = 0.0f)
                                    )
                                )
                            )
                            .padding(OniSkin.spacing.md),
                        verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(OniSkin.shapes.card)
                                .background(
                                    if (glassEffectEnabled) OniSkin.surfaces.frosted.containerColor
                                    else OniSkin.surfaces.soft.containerColor
                                )
                                .border(
                                    border = (if (glassEffectEnabled) OniSkin.surfaces.frosted.borderStroke else OniSkin.surfaces.soft.borderStroke)
                                        ?: androidx.compose.foundation.BorderStroke(1.dp, OniSkin.colors.outline),
                                    shape = OniSkin.shapes.card
                                )
                                .padding(OniSkin.spacing.sm)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OniArtwork(
                                    artworkUri = null,
                                    contentDescription = "Preview artwork",
                                    shape = OniSkin.artwork.shape,
                                    elevation = OniSkin.artwork.shadowElevation,
                                    modifier = Modifier.size(54.dp)
                                )
                                Spacer(modifier = Modifier.width(OniSkin.spacing.sm))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "oniPlayer Default Skin",
                                        style = OniSkin.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = OniSkin.colors.textPrimary
                                    )
                                    Text(
                                        text = "$selectedThemeOption • $accentSourceLabel",
                                        style = OniSkin.typography.bodySmall,
                                        color = OniSkin.colors.textSecondary
                                    )
                                }
                                OniPrimaryButton(
                                    text = "Player",
                                    onClick = onOpenPlayer,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("appearance_open_player_preview")
                                )
                            }
                        }
                        OniSecondaryButton(
                            text = "Preview Widgets Appearance Sync",
                            onClick = onOpenWidgets,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("appearance_open_widgets_preview")
                        )
                    }
                }
            }

            // Seek Bar Customization Section with interactive live preview
            item {
                SettingSection(
                    title = "Player Seek Bar Style",
                    description = "Try each animated scrubber style live right here — changes apply immediately on the Player screen."
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = OniSkin.spacing.md, vertical = OniSkin.spacing.sm)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { previewPlaying = !previewPlaying },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(OniSkin.colors.primary.copy(alpha = 0.14f))
                            ) {
                                Icon(
                                    imageVector = if (previewPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (previewPlaying) "Pause preview" else "Animate preview",
                                    tint = OniSkin.colors.primary
                                )
                            }
                            Spacer(modifier = Modifier.width(OniSkin.spacing.sm))
                            OniPlaybackProgress(
                                positionMs = previewPositionMs,
                                durationMs = previewDurationMs,
                                onSeek = { previewPositionMs = it },
                                isPlaying = previewPlaying,
                                showTimeLabels = false,
                                style = activeSeekStyle,
                                beatEnergy = 0.8f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    SettingDivider()

                    val seekStyles = listOf(
                        SeekBarStyle.SIMPLE to ("Modern Sleek" to "Gradient capsule bar with glowing tactile thumb"),
                        SeekBarStyle.WAVY to ("Expressive Wave" to "Dual-layer animated sine wave that calms when paused"),
                        SeekBarStyle.DOT_LINE to ("Rhythm Dots" to "Swelling dot rhythm morphing into a gradient solid bar"),
                        SeekBarStyle.AUDIO_SPECTRUM to ("Studio Waveform" to "32-bar reactive equalizer waveform with playhead needle"),
                        SeekBarStyle.GLOW_RAIL to ("Liquid Glow Rail" to "Frosted glass capsule with sweeping specular sheen")
                    )

                    seekStyles.forEachIndexed { index, (style, labelDesc) ->
                        val isSelected = selectedSeekBarStyle == style.ordinal
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 56.dp)
                                .testTag("seekbar_style_${style.name.lowercase()}")
                                .clickable(role = Role.RadioButton) {
                                    viewModel.setPlayerSeekBarStyle(style.ordinal)
                                }
                                .padding(horizontal = OniSkin.spacing.md, vertical = OniSkin.spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = OniSkin.colors.primary,
                                    unselectedColor = OniSkin.colors.outline
                                )
                            )
                            Spacer(modifier = Modifier.width(OniSkin.spacing.sm))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(labelDesc.first, style = OniSkin.typography.bodyLarge, color = OniSkin.colors.textPrimary)
                                Text(labelDesc.second, style = OniSkin.typography.bodySmall, color = OniSkin.colors.textSecondary)
                            }
                        }
                        if (index < seekStyles.lastIndex) SettingDivider()
                    }
                }
            }

            // Canvas & Live Lyrics Display Section
            item {
                SettingSection(
                    title = "Live Lyrics Display",
                    description = "Choose placement and multi-line density for player lyrics."
                ) {
                    SettingsChoiceRow(
                        title = "Lyric Placement",
                        options = listOf("Underneath Art", "Over Artwork Bottom", "Hidden"),
                        selectedIndex = selectedLyricMode.coerceIn(0, 2),
                        onSelect = { viewModel.setPlayerLyricMode(it) },
                        testTag = "setting_lyric_mode"
                    )
                    SettingDivider()
                    SettingsChoiceRow(
                        title = "Visible Lyric Lines",
                        options = listOf("1 Line", "2 Lines", "3 Lines"),
                        selectedIndex = (selectedLineCount - 1).coerceIn(0, 2),
                        onSelect = { viewModel.setPlayerLyricLines(it + 1) },
                        testTag = "setting_lyric_lines"
                    )
                }
            }

            // Audio & Artwork Effects Section
            item {
                SettingSection(
                    title = "Player Visual & Audio Effects",
                    description = "Real-time visualizer modes, artwork motion, and player chrome."
                ) {
                    SettingsChoiceRow(
                        title = "Audio Visualizer",
                        description = "Replace player artwork with a live frequency visualizer (requires microphone permission).",
                        options = AudioVisualizerMode.entries.map { it.label },
                        selectedIndex = audioVisualizerMode.coerceIn(0, AudioVisualizerMode.entries.lastIndex),
                        onSelect = { mode ->
                            if (mode == 0 || ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                viewModel.setPlayerAudioVisualizer(mode)
                            } else {
                                pendingVisualizerMode = mode
                                visualizerPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        testTag = "setting_audio_visualizer_mode"
                    )
                    SettingDivider()
                    SettingsChoiceRow(
                        title = "Artwork Effects",
                        description = "Optional subtle ambient glow, breathing motion, and smooth crossfade on album art.",
                        options = com.example.ui.player.ArtworkEffectIntensity.entries.map { it.label },
                        selectedIndex = nowPlayingEffect.coerceIn(0, 2),
                        onSelect = { viewModel.setNowPlayingEffect(it) },
                        testTag = "setting_artwork_effect"
                    )
                    SettingDivider()
                    SettingsChoiceRow(
                        title = "Now Playing Layout",
                        description = "Switch between the Classic controller card and full-bleed Canvas player.",
                        options = listOf("Classic", "Canvas"),
                        selectedIndex = playerLayoutStyle.coerceIn(0, 1),
                        onSelect = { viewModel.setPlayerLayoutStyle(it) },
                        testTag = "setting_player_layout_style"
                    )
                    SettingDivider()
                    SwitchSettingRow(
                        title = "Bottom Navigation Bar on Player",
                        description = "Keep bottom nav bar visible while full player is active.",
                        checked = showPlayerBottomNav,
                        onCheckedChange = { viewModel.setPlayerBottomNav(it) },
                        testTag = "setting_player_bottom_nav"
                    )
                }
            }

            // Theme Section
            item {
                SettingSection(
                    title = "Theme Option",
                    description = "Choose between light, dark, pure black AMOLED, or system appearance.",
                    cardModifier = Modifier.testTag("appearance_card_theme")
                ) {
                    val themeOptions = listOf("Light", "Dark", "AMOLED", "Follow System")
                    themeOptions.forEachIndexed { index, option ->
                        val isSelected = selectedThemeOption.equals(option, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("theme_option_$option")
                                .clickable(
                                    role = Role.RadioButton,
                                    onClick = { viewModel.setThemeOption(option, isSystemDark) }
                                )
                                .padding(
                                    horizontal = OniSkin.spacing.md,
                                    vertical = OniSkin.spacing.sm
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = OniSkin.colors.primary,
                                    unselectedColor = OniSkin.colors.outline
                                )
                            )
                            Spacer(modifier = Modifier.width(OniSkin.spacing.sm))
                            Text(
                                text = option,
                                style = OniSkin.typography.bodyLarge,
                                color = OniSkin.colors.textPrimary
                            )
                        }
                        if (index < themeOptions.lastIndex) {
                            SettingDivider()
                        }
                    }
                }
            }

            // Accent Color Section
            item {
                SettingSection(
                    title = "Accent Color",
                    description = "Personalize buttons, sliders, and highlights across light, dark, and AMOLED themes.",
                    cardModifier = Modifier.testTag("appearance_card_accent_colors")
                ) {
                    SwitchSettingRow(
                        title = "Dynamic Accent from Song",
                        description = "Automatically tint the app based on the currently playing track.",
                        checked = useArtworkAccent,
                        onCheckedChange = { viewModel.setUseArtworkAccent(it) },
                        testTag = "setting_artwork_accent"
                    )

                    if (!useArtworkAccent) {
                        SettingDivider()
                        SwitchSettingRow(
                            title = "Dynamic Material You",
                            description = "Extract accent colors from your system wallpaper (Android 12+).",
                            checked = materialYouEnabled,
                            onCheckedChange = { viewModel.setMaterialYouEnabled(it) },
                            testTag = "setting_material_you"
                        )

                        if (!materialYouEnabled) {
                            SettingDivider()
                            AccentColorPickerRow(
                                selectedHex = customAccentColor,
                                onColorSelect = { viewModel.setCustomAccentColor(it) },
                                testTag = "setting_accent_color"
                            )
                        }
                    }
                }
            }

            // Surfaces & Effects Section
            item {
                SettingSection(
                    title = "Surfaces & Glass",
                    description = "Configure frosted glass depth, border sheen, corner radius, and transparency.",
                    cardModifier = Modifier.testTag("appearance_card_visual_effects")
                ) {
                    SwitchSettingRow(
                        title = "Glass Effect",
                        description = "Enable frosted translucent styling on navigation capsules, player card, and surfaces.",
                        checked = glassEffectEnabled,
                        onCheckedChange = { viewModel.setGlassEffectEnabled(it) },
                        testTag = "setting_glass_effect"
                    )

                    if (glassEffectEnabled) {
                        SettingDivider()
                        SliderSettingRow(
                            title = "Frost Intensity",
                            value = blurStrength,
                            onValueChange = { viewModel.setBlurStrength(it) },
                            valueRange = 0f..50f,
                            valueFormatter = { "${it.toInt()} dp" },
                            testTag = "setting_blur_strength"
                        )
                    }

                    SettingDivider()
                    SliderSettingRow(
                        title = "Corner Radius",
                        value = cornerRadius,
                        onValueChange = { viewModel.setCornerRadius(it) },
                        valueRange = 4f..32f,
                        valueFormatter = { "${it.toInt()} dp" },
                        testTag = "setting_corner_radius"
                    )

                    if (glassEffectEnabled) {
                        SettingDivider()
                        SliderSettingRow(
                            title = "Background Transparency",
                            value = backgroundTransparency,
                            onValueChange = { viewModel.setBackgroundTransparency(it) },
                            valueRange = 0f..100f,
                            valueFormatter = { "${it.toInt()}%" },
                            testTag = "setting_background_transparency"
                        )
                    }
                }
            }

            // Typography Scale
            item {
                val scaleOptions = listOf(0.90f to "Compact", 1.0f to "Default", 1.10f to "Large", 1.20f to "XL")
                val selectedScaleIdx = scaleOptions.indices.minByOrNull { kotlin.math.abs(scaleOptions[it].first - uiFontScale) } ?: 1
                SettingSection(
                    title = "Typography Hierarchy",
                    description = "Scale UI text size cleanly across lists, cards, and headers."
                ) {
                    SettingsChoiceRow(
                        title = "Text Scale",
                        options = scaleOptions.map { it.second },
                        selectedIndex = selectedScaleIdx,
                        onSelect = { viewModel.setUiFontScale(scaleOptions[it].first) },
                        testTag = "setting_ui_font_scale"
                    )
                    SettingDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(OniSkin.spacing.md),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Display • ${(26f * uiFontScale).toInt()}sp SemiBold",
                            style = OniSkin.typography.displayMedium,
                            color = OniSkin.colors.textPrimary
                        )
                        Text(
                            text = "Title • ${(18f * uiFontScale).toInt()}sp Medium",
                            style = OniSkin.typography.titleMedium,
                            color = OniSkin.colors.primary
                        )
                        Text(
                            text = "Body • ${(14f * uiFontScale).toInt()}sp Regular proportional scale",
                            style = OniSkin.typography.bodyMedium,
                            color = OniSkin.colors.textSecondary
                        )
                    }
                }
            }

            // Reset Appearance Action
            item {
                SettingSection(
                    title = "Reset Appearance",
                    description = "Revert all theme, color, seek bar, visualizer, surface, and text scale settings to defaults."
                ) {
                    Box(modifier = Modifier.padding(OniSkin.spacing.md)) {
                        OniSecondaryButton(
                            text = "Reset Appearance to Defaults",
                            onClick = { showResetDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset Appearance?", style = OniSkin.typography.titleMedium, fontWeight = FontWeight.Bold) },
            text = { Text("This will reset your theme, accent colors, seek bar style, visualizer, artwork effects, surfaces, and text scale back to default. Your music library and playback history will not be affected.", style = OniSkin.typography.bodyMedium) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.resetAppearancePreferences()
                        showResetDialog = false
                    }
                ) {
                    Text("Reset", color = OniSkin.colors.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel", color = OniSkin.colors.textPrimary)
                }
            },
            containerColor = OniSkin.colors.surface,
            shape = OniSkin.shapes.dialog
        )
    }
}
