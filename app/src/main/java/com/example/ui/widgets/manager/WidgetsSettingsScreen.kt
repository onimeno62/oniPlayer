@file:OptIn(ExperimentalLayoutApi::class)

package com.example.ui.widgets.manager

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.surface.OniSurface
import com.example.ui.components.surface.OniSurfaceVariant
import com.example.ui.screens.SettingDivider
import com.example.ui.screens.SettingSection
import com.example.ui.screens.SettingsActionRow
import com.example.ui.screens.SettingsSubscreenHeader
import com.example.ui.screens.SwitchSettingRow
import com.example.ui.theme.OniSkin
import com.example.ui.widgets.defaultpack.DefaultWidgetPack
import com.example.ui.widgets.glance.CompactPlayerWidgetReceiver
import com.example.ui.widgets.glance.CompactQueueWidgetReceiver
import com.example.ui.widgets.glance.DynamicAlbumWidgetReceiver
import com.example.ui.widgets.glance.LyricsWidgetReceiver
import com.example.ui.widgets.glance.NowPlayingWidgetReceiver
import com.example.ui.widgets.settings.WidgetSettings
import com.example.ui.widgets.settings.WidgetSettingsStore
import com.example.ui.widgets.updater.WidgetUpdateManager
import kotlinx.coroutines.launch

/** Widget visibility, refresh controls, live previews, and pin-to-launcher shortcuts. */
@Composable
fun WidgetsSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by WidgetSettingsStore.settings(context).collectAsStateWithLifecycle(
        initialValue = WidgetSettings()
    )
    var refreshing by remember { mutableStateOf(false) }

    fun update(transform: (WidgetSettings) -> WidgetSettings) {
        scope.launch { WidgetSettingsStore.update(context, transform) }
    }

    val receiverMap = remember {
        mapOf(
            "oni.miniplayer" to CompactPlayerWidgetReceiver::class.java,
            "oni.nowplaying" to NowPlayingWidgetReceiver::class.java,
            "oni.dynamicalbum" to DynamicAlbumWidgetReceiver::class.java,
            "oni.lyrics" to LyricsWidgetReceiver::class.java,
            "oni.compactqueue" to CompactQueueWidgetReceiver::class.java
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SettingsSubscreenHeader(
            title = "Home Screen Widgets",
            subtitle = "5 distinct styles, live previews, instant refresh, and pinning",
            onBack = onBack,
            backButtonTestTag = "widgets_settings_back_button"
        )

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .padding(horizontal = OniSkin.spacing.screenHorizontal),
            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.section),
            contentPadding = PaddingValues(top = OniSkin.spacing.xs, bottom = 96.dp)
        ) {
            item {
                SettingSection(
                    title = "Quick actions",
                    description = "Push fresh playback state, artwork, lyrics, and queue snapshots immediately."
                ) {
                    SettingsActionRow(
                        title = if (refreshing) "Refreshing widgets…" else "Force refresh all widgets",
                        description = "Updates every placed Mini Player, Now Playing, Dynamic Album, Lyrics, and Compact Queue widget.",
                        icon = Icons.Default.Refresh,
                        showChevron = false,
                        enabled = !refreshing && settings.widgetsEnabled,
                        onClick = {
                            refreshing = true
                            scope.launch {
                                WidgetUpdateManager.forceRefreshAll(context)
                                refreshing = false
                                Toast.makeText(context, "All widgets refreshed", Toast.LENGTH_SHORT).show()
                            }
                        },
                        testTag = "setting_widgets_force_refresh"
                    )
                }
            }

            item {
                SettingSection(
                    title = "Widget availability",
                    description = "Enable the widget families you want to keep updated on your launcher."
                ) {
                    SwitchSettingRow(
                        title = "Enable oniPlayer widgets",
                        description = "Allow playback, queue, and lyrics updates for launcher widgets.",
                        checked = settings.widgetsEnabled,
                        onCheckedChange = { value -> update { it.copy(widgetsEnabled = value) } },
                        testTag = "setting_widgets_enabled"
                    )
                    SettingDivider()
                    WidgetSwitch("Mini Player", "Transport-first strip with Shuffle, Favorite & Repeat.", settings.miniPlayerEnabled, settings.widgetsEnabled, "setting_widget_mini_player") { value -> update { it.copy(miniPlayerEnabled = value) } }
                    SettingDivider()
                    WidgetSwitch("Now Playing", "Flagship 4×2 player with progress, favorite, shuffle & 3-state repeat.", settings.nowPlayingEnabled, settings.widgetsEnabled, "setting_widget_now_playing") { value -> update { it.copy(nowPlayingEnabled = value) } }
                    SettingDivider()
                    WidgetSwitch("Dynamic Album", "Immersive artwork-first poster & cover with glass controls.", settings.dynamicAlbumEnabled, settings.widgetsEnabled, "setting_widget_dynamic_album") { value -> update { it.copy(dynamicAlbumEnabled = value) } }
                    SettingDivider()
                    WidgetSwitch("Lyrics", "Lyric-first editorial layout with synced timing offset support.", settings.lyricsEnabled, settings.widgetsEnabled, "setting_widget_lyrics") { value -> update { it.copy(lyricsEnabled = value) } }
                    SettingDivider()
                    WidgetSwitch("Compact Queue (Up Next)", "Current track plus tappable upcoming queue items.", settings.compactQueueEnabled, settings.widgetsEnabled, "setting_widget_compact_queue") { value -> update { it.copy(compactQueueEnabled = value) } }
                }
            }

            item {
                SettingSection(
                    title = "Update behavior",
                    description = "Shorter intervals improve progress and lyric freshness while keeping battery impact low."
                ) {
                    SwitchSettingRow(
                        title = "Live lyric updates",
                        description = "Refresh synchronized lyric context while a song is playing.",
                        checked = settings.liveLyricsUpdates,
                        enabled = settings.widgetsEnabled && settings.lyricsEnabled,
                        onCheckedChange = { value -> update { it.copy(liveLyricsUpdates = value) } },
                        testTag = "setting_widget_live_lyrics"
                    )
                    SettingDivider()
                    RefreshChoiceRow(
                        title = "Playback refresh interval",
                        values = listOf(1, 2, 3, 5, 10),
                        selected = settings.playerRefreshSeconds,
                        enabled = settings.widgetsEnabled,
                        onSelected = { value -> update { it.copy(playerRefreshSeconds = value) } },
                        testTag = "setting_widget_player_refresh"
                    )
                    SettingDivider()
                    RefreshChoiceRow(
                        title = "Lyrics refresh interval",
                        values = listOf(1, 2, 3, 5, 10),
                        selected = settings.lyricsRefreshSeconds,
                        enabled = settings.widgetsEnabled && settings.lyricsEnabled && settings.liveLyricsUpdates,
                        onSelected = { value -> update { it.copy(lyricsRefreshSeconds = value) } },
                        testTag = "setting_widget_lyrics_refresh"
                    )
                }
            }

            item {
                SettingSection(
                    title = "Widget gallery & pinning",
                    description = "Previews inherit your active theme, accent, AMOLED, and corner radius settings."
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(OniSkin.spacing.md),
                        verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.md)
                    ) {
                        DefaultWidgetPack.widgets.forEach { widget ->
                            OniSurface(
                                variant = OniSurfaceVariant.Elevated,
                                shape = OniSkin.shapes.card,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(OniSkin.spacing.md),
                                    verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(widget.name, style = OniSkin.typography.titleSmall, color = OniSkin.colors.textPrimary, fontWeight = FontWeight.Bold)
                                            Text(widget.description, style = OniSkin.typography.caption, color = OniSkin.colors.textSecondary)
                                        }
                                        Text(
                                            widget.supportedSizes.joinToString(" · ") { it.displayName },
                                            style = OniSkin.typography.caption,
                                            color = OniSkin.colors.primary
                                        )
                                    }

                                    WidgetMiniPreview(widgetId = widget.id)

                                    val receiver = receiverMap[widget.id]
                                    if (receiver != null) {
                                        FilledTonalButton(
                                            onClick = { requestPinWidget(context, receiver, widget.name) },
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = OniSkin.colors.primaryContainer,
                                                contentColor = OniSkin.colors.onPrimaryContainer
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("pin_widget_${widget.id}")
                                        ) {
                                            Icon(Icons.Default.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Pin to Home Screen", style = OniSkin.typography.labelLarge)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun requestPinWidget(context: Context, receiverClass: Class<*>, name: String) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        Toast.makeText(context, "Long-press your home screen to add $name", Toast.LENGTH_LONG).show()
        return
    }
    val manager = AppWidgetManager.getInstance(context)
    if (manager.isRequestPinAppWidgetSupported) {
        val provider = ComponentName(context, receiverClass)
        val ok = manager.requestPinAppWidget(provider, null, null)
        if (!ok) {
            Toast.makeText(context, "Long-press your home screen to add $name", Toast.LENGTH_LONG).show()
        }
    } else {
        Toast.makeText(context, "Launcher pinning unavailable — long-press your home screen to add $name", Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun WidgetMiniPreview(widgetId: String) {
    val bg = OniSkin.colors.surface
    val accent = OniSkin.colors.primary
    val onText = OniSkin.colors.textPrimary
    val muted = OniSkin.colors.textSecondary
    val shape = OniSkin.shapes.card

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .padding(12.dp)
    ) {
        when (widgetId) {
            "oni.miniplayer" -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.MusicNote, null, tint = accent, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Midnight Echoes", style = OniSkin.typography.bodySmall, color = onText, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Aurora Waves", style = OniSkin.typography.caption, color = muted, maxLines = 1)
                    }
                    Row(
                        modifier = Modifier.clip(CircleShape).background(onText.copy(alpha = 0.08f)).padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.SkipPrevious, null, tint = onText, modifier = Modifier.size(16.dp))
                        Box(Modifier.size(24.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Pause, null, tint = OniSkin.colors.onPrimary, modifier = Modifier.size(14.dp))
                        }
                        Icon(Icons.Default.SkipNext, null, tint = onText, modifier = Modifier.size(16.dp))
                    }
                }
            }
            "oni.nowplaying" -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.MusicNote, null, tint = accent, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("NOW PLAYING", style = OniSkin.typography.caption, color = accent)
                                Text("Midnight Echoes", style = OniSkin.typography.bodyMedium, color = onText, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            Icon(Icons.Default.Favorite, null, tint = accent, modifier = Modifier.size(16.dp))
                        }
                        LinearProgressIndicator(
                            progress = { 0.58f },
                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                            color = accent,
                            trackColor = onText.copy(alpha = 0.14f)
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Shuffle, null, tint = accent, modifier = Modifier.size(14.dp))
                            Icon(Icons.Default.SkipPrevious, null, tint = onText, modifier = Modifier.size(18.dp))
                            Box(Modifier.size(26.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Pause, null, tint = OniSkin.colors.onPrimary, modifier = Modifier.size(14.dp))
                            }
                            Icon(Icons.Default.SkipNext, null, tint = onText, modifier = Modifier.size(18.dp))
                            Icon(Icons.Default.Repeat, null, tint = accent, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
            "oni.dynamicalbum" -> {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.28f))
                        .padding(10.dp)
                ) {
                    Row(Modifier.fillMaxWidth().align(Alignment.TopCenter), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Night Drive", style = OniSkin.typography.caption, color = onText)
                        Icon(Icons.Default.Favorite, null, tint = onText, modifier = Modifier.size(15.dp))
                    }
                    Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Midnight Echoes", style = OniSkin.typography.bodyMedium, color = onText, fontWeight = FontWeight.Bold)
                            Text("Aurora Waves", style = OniSkin.typography.caption, color = onText.copy(alpha = 0.78f))
                        }
                        Box(Modifier.size(28.dp).clip(CircleShape).background(onText.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Pause, null, tint = onText, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            "oni.lyrics" -> {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Across the fading city lights", style = OniSkin.typography.caption, color = muted.copy(alpha = 0.6f), maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(3.dp).height(16.dp).clip(CircleShape).background(accent))
                        Spacer(Modifier.width(8.dp))
                        Text("We chase the echo in the night", style = OniSkin.typography.bodyMedium, color = onText, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Text("Until the morning breaks away", style = OniSkin.typography.caption, color = muted, maxLines = 1)
                }
            }
            else -> {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("UP NEXT", style = OniSkin.typography.caption, color = accent, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.Favorite, null, tint = accent, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.size(22.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Pause, null, tint = OniSkin.colors.onPrimary, modifier = Modifier.size(12.dp))
                        }
                    }
                    listOf("1  Starlight Harbor" to "Vela", "2  Glass Horizon" to "Koda").forEach { (title, artist) ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(onText.copy(alpha = 0.06f)).padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(title, style = OniSkin.typography.caption, color = onText, maxLines = 1)
                            Text(artist, style = OniSkin.typography.caption, color = muted, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetSwitch(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    SwitchSettingRow(
        title = title,
        description = description,
        checked = checked,
        enabled = enabled,
        onCheckedChange = onCheckedChange,
        testTag = testTag
    )
}

@Composable
private fun RefreshChoiceRow(
    title: String,
    values: List<Int>,
    selected: Int,
    enabled: Boolean,
    onSelected: (Int) -> Unit,
    testTag: String
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = OniSkin.spacing.md, vertical = OniSkin.spacing.sm), verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = if (enabled) OniSkin.colors.primary else OniSkin.colors.disabled, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(OniSkin.spacing.xs))
                Text(title, style = OniSkin.typography.bodyLarge, color = if (enabled) OniSkin.colors.textPrimary else OniSkin.colors.disabled)
            }
            Text("${selected}s", style = OniSkin.typography.labelMedium, color = if (enabled) OniSkin.colors.primary else OniSkin.colors.disabled)
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs)
        ) {
            values.forEach { value ->
                FilterChip(
                    selected = enabled && selected == value,
                    onClick = { if (enabled) onSelected(value) },
                    enabled = enabled,
                    label = { Text("${value}s", style = OniSkin.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = OniSkin.colors.surfaceVariant,
                        labelColor = OniSkin.colors.textSecondary,
                        selectedContainerColor = OniSkin.colors.primaryContainer,
                        selectedLabelColor = OniSkin.colors.onPrimaryContainer,
                        disabledContainerColor = OniSkin.colors.surfaceVariant,
                        disabledLabelColor = OniSkin.colors.disabled
                    ),
                    shape = OniSkin.shapes.chip,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${testTag}_$value")
                )
            }
        }
    }
}
