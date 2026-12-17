package com.example.ui.library.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SettingsSuggest
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ui.theme.OniSkin

/**
 * Full-width header pinned to the top of every library category, list and detail screen.
 *
 * Layout:
 *  - top row: back icon (start), and the title when [collapsed]
 *  - middle (expanded only): category icon + name, and a static stats line under it
 *  - bottom row: Play All, Shuffle, Library menu (or playlist actions)
 */
@Composable
fun LibraryStickyHeader(
    title: String,
    icon: ImageVector,
    statsText: String,
    artworkUri: String?,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
    overline: String? = null,
    collapsed: Boolean = false,
    actionsEnabled: Boolean = true,
    onArtworkAction: (() -> Unit)? = null,
    playlistActions: Boolean = false,
    onNewPlaylist: (() -> Unit)? = null,
    onImportPlaylist: (() -> Unit)? = null
) {
    val minHeaderHeight = if (collapsed) 136.dp else 216.dp
    val onDark = Color.White

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeaderHeight)
            .animateContentSize()
            .clipToBounds()
    ) {
        if (artworkUri != null) {
            AsyncImage(
                model = artworkUri,
                contentDescription = null,
                modifier = Modifier
                    .matchParentSize()
                    .blur(24.dp),
                contentScale = ContentScale.Crop,
                alpha = 0.42f
            )
        } else {
            Box(Modifier.matchParentSize().background(OniSkin.colors.primaryContainer))
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    listOf(
                        OniSkin.colors.primary.copy(alpha = 0.10f),
                        Color.Black.copy(alpha = 0.46f),
                        Color.Black.copy(alpha = 0.90f)
                    )
                )
            )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = OniSkin.spacing.screenHorizontal, vertical = OniSkin.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
        ) {
            // Top: back (+ title when collapsed)
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeaderIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    description = "Back",
                    onClick = onBack
                )
                if (collapsed) {
                    Spacer(Modifier.width(OniSkin.spacing.sm))
                    Text(
                        text = title,
                        style = OniSkin.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = onDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (onArtworkAction != null) {
                    Spacer(Modifier.width(OniSkin.spacing.xs))
                    HeaderIconButton(Icons.Default.CloudDownload, "Artwork", onArtworkAction)
                }
            }

            // Middle: icon + name + static data (expanded only)
            if (!collapsed) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = onDark, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(OniSkin.spacing.md))
                    Column(Modifier.weight(1f)) {
                        if (overline != null) {
                            Text(
                                text = overline.uppercase(),
                                style = OniSkin.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = onDark.copy(alpha = 0.72f),
                                maxLines = 1
                            )
                        }
                        Text(
                            text = title,
                            style = OniSkin.typography.displayMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = onDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = statsText,
                            style = OniSkin.typography.bodyMedium,
                            color = onDark.copy(alpha = 0.84f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Bottom actions are contextual to the current library destination.
            Row(
                modifier = Modifier.fillMaxWidth().animateContentSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
            ) {
                if (playlistActions) {
                    Button(
                        onClick = { onNewPlaylist?.invoke() },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("header_new_playlist"),
                        shape = OniSkin.shapes.button,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OniSkin.colors.primary,
                            contentColor = OniSkin.colors.onPrimary
                        )
                    ) {
                        Text(
                            "New Playlist",
                            style = OniSkin.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = { onImportPlaylist?.invoke() },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("header_import_playlist"),
                        shape = OniSkin.shapes.button
                    ) {
                        Text(
                            "Import",
                            style = OniSkin.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Button(
                        onClick = onPlayAll,
                        enabled = actionsEnabled,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("header_play_all"),
                        shape = OniSkin.shapes.button,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OniSkin.colors.primary,
                            contentColor = OniSkin.colors.onPrimary
                        )
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(OniSkin.spacing.xs))
                        Text("Play All", style = OniSkin.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    HeaderIconButton(Icons.Default.Shuffle, "Shuffle", onShuffle, enabled = actionsEnabled)
                }
                HeaderIconButton(Icons.Default.SettingsSuggest, "Library menu", onOpenMenu)
            }
        }
    }
}

@Composable
private fun HeaderIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(48.dp)
            .background(Color.White.copy(alpha = if (enabled) 0.16f else 0.08f), CircleShape)
    ) {
        Icon(icon, contentDescription = description, tint = Color.White.copy(alpha = if (enabled) 1f else 0.4f))
    }
}


/** Static stats line, e.g. "128 tracks  ·  8 h 12 min". [extra] is appended (e.g. "14 albums"). */
fun libraryStatsLine(trackCount: Int, totalDurationMs: Long, extra: String? = null): String {
    val totalMin = totalDurationMs / 60_000L
    val time = if (totalMin >= 60) "${totalMin / 60} h ${totalMin % 60} min" else "$totalMin min"
    val tracks = if (trackCount == 1) "1 track" else "%,d tracks".format(trackCount)
    return listOfNotNull(tracks, time, extra).joinToString("  ·  ")
}
