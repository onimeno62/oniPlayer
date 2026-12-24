package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.entity.SongEntity
import com.example.ui.components.surface.OniSurface
import com.example.ui.components.surface.OniSurfaceVariant
import com.example.ui.theme.OniSkin
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SongStaticDataCard(song: SongEntity) {
    val file = remember(song.filePath) { File(song.filePath) }
    val fileSizeStr = remember(file) {
        if (file.exists() && file.length() > 0) {
            val bytes = file.length()
            val mb = bytes / (1024.0 * 1024.0)
            if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
            else String.format(Locale.US, "%d KB", bytes / 1024)
        } else null
    }

    val audioDetails = remember(song, file) {
        val detectedBitrate = if (song.bitrate > 0) {
            "${song.bitrate} kbps"
        } else if (file.exists() && file.length() > 0 && song.duration > 0) {
            val kbps = ((file.length() * 8) / song.duration).toInt()
            if (kbps > 0) "$kbps kbps" else null
        } else null
        val path = song.filePath.lowercase()
        val defaultSampleRate = if (path.endsWith(".opus") || path.endsWith(".ogg") || path.endsWith(".aac")) "48.0 kHz" else "44.1 kHz"
        Pair(defaultSampleRate, detectedBitrate)
    }

    val formatBadge = remember(song) {
        val path = song.filePath.lowercase()
        val ext = path.substringAfterLast('.', "")
        when {
            ext == "flac" || song.format.equals("FLAC", ignoreCase = true) -> "FLAC"
            ext == "wav" -> "WAV"
            ext == "m4a" || ext == "aac" -> "AAC"
            ext == "ogg" || ext == "opus" -> "OPUS"
            ext.isNotBlank() -> ext.uppercase()
            song.format.isNotBlank() -> song.format.uppercase()
            else -> "MP3"
        }
    }

    val bitrateStr = when {
        song.bitrate > 0 -> "${song.bitrate} kbps"
        audioDetails.second != null -> audioDetails.second
        else -> null
    }
    val durationStr = formatDuration(song.duration)
    val sampleRateStr = audioDetails.first

    val dateFormat = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    val dateTimeFormat = remember { SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()) }

    val dateAddedStr = remember(song.dateAdded) {
        if (song.dateAdded > 0) dateFormat.format(Date(song.dateAdded)) else null
    }

    val lastPlayedStr = remember(song.lastPlayedTimestamp) {
        if (song.lastPlayedTimestamp > 0) {
            val now = System.currentTimeMillis()
            val diff = now - song.lastPlayedTimestamp
            when {
                diff < 60_000 -> "Just now"
                diff < 3600_000 -> "${diff / 60_000}m ago"
                diff < 86400_000 -> "${diff / 3600_000}h ago"
                diff < 7 * 86400_000 -> "${diff / 86400_000}d ago"
                else -> dateFormat.format(Date(song.lastPlayedTimestamp))
            }
        } else "Never"
    }

    val fileName = remember(file) { file.name.ifBlank { song.displayTitle } }
    val lastModifiedStr = remember(file) {
        if (file.exists() && file.lastModified() > 0) {
            dateTimeFormat.format(Date(file.lastModified()))
        } else null
    }

    val trackDiscStr = buildString {
        if (song.displayTrack.isNotBlank()) append("Track ${song.displayTrack}")
        if (song.displayDisc.isNotBlank()) {
            if (isNotEmpty()) append(" • ")
            append("Disc ${song.displayDisc}")
        }
    }

    val ratingStr = if (song.rating > 0) {
        val filled = "★".repeat(song.rating.coerceIn(1, 5))
        val empty = "☆".repeat((5 - song.rating).coerceAtLeast(0))
        "$filled$empty (${song.rating}/5)"
    } else null

    var isExpanded by remember { mutableStateOf(false) }

    OniSurface(
        variant = OniSurfaceVariant.Soft,
        shape = OniSkin.shapes.card,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = OniSkin.spacing.md, vertical = OniSkin.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StaticDataChip(text = formatBadge, isHighlight = true)
                StaticDataChip(text = durationStr, icon = Icons.Default.Schedule)
                if (bitrateStr != null) {
                    StaticDataChip(text = bitrateStr, icon = Icons.Default.Speed)
                }
                StaticDataChip(text = sampleRateStr)
                if (fileSizeStr != null) {
                    StaticDataChip(text = fileSizeStr, icon = Icons.Default.Save)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.md)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (song.displayGenre.isNotBlank() && song.displayGenre != "Unknown") {
                        MetadataKeyValue(label = "Genre", value = song.displayGenre)
                    }
                    if (trackDiscStr.isNotBlank()) {
                        MetadataKeyValue(label = "Track / Disc", value = trackDiscStr)
                    }
                    if (song.displayYear.isNotBlank()) {
                        MetadataKeyValue(label = "Year", value = song.displayYear)
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MetadataKeyValue(label = "Play Count", value = "${song.playCount} times")
                    MetadataKeyValue(label = "Last Played", value = lastPlayedStr)
                    if (ratingStr != null) {
                        MetadataKeyValue(label = "Rating", value = ratingStr)
                    }
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = OniSkin.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    HorizontalDivider(
                        color = OniSkin.colors.outline.copy(alpha = 0.2f),
                        modifier = Modifier.padding(vertical = OniSkin.spacing.xxs)
                    )
                    MetadataKeyValue(label = "File Name", value = fileName)
                    MetadataKeyValue(label = "File Path", value = song.filePath)
                    if (dateAddedStr != null) {
                        MetadataKeyValue(label = "Date Added", value = dateAddedStr)
                    }
                    if (lastModifiedStr != null) {
                        MetadataKeyValue(label = "Last Modified", value = lastModifiedStr)
                    }
                    if (song.displayComposer.isNotBlank()) {
                        MetadataKeyValue(label = "Composer", value = song.displayComposer)
                    }
                    if (song.displayBpm.isNotBlank()) {
                        MetadataKeyValue(label = "BPM", value = song.displayBpm)
                    }
                    if (song.displayComment.isNotBlank()) {
                        MetadataKeyValue(label = "Comment", value = song.displayComment)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable { isExpanded = !isExpanded }
                    .padding(vertical = OniSkin.spacing.xxs),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isExpanded) "Show Less" else "Technical Details",
                    style = OniSkin.typography.caption,
                    color = OniSkin.colors.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = OniSkin.colors.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun StaticDataChip(
    text: String,
    icon: ImageVector? = null,
    isHighlight: Boolean = false
) {
    OniSurface(
        variant = if (isHighlight) OniSurfaceVariant.Elevated else OniSurfaceVariant.Soft,
        shape = OniSkin.shapes.chip,
        containerColor = if (isHighlight) OniSkin.colors.primaryContainer else OniSkin.colors.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = OniSkin.spacing.xs, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isHighlight) OniSkin.colors.primary else OniSkin.colors.textSecondary,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = text,
                style = OniSkin.typography.caption,
                fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Medium,
                color = if (isHighlight) OniSkin.colors.primary else OniSkin.colors.textSecondary
            )
        }
    }
}

@Composable
fun MetadataKeyValue(label: String, value: String) {
    Column {
        Text(
            text = label.uppercase(),
            style = OniSkin.typography.caption,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = OniSkin.colors.textTertiary,
            letterSpacing = 0.5.sp
        )
        Text(
            text = value,
            style = OniSkin.typography.bodySmall,
            color = OniSkin.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TrackMenuActionTile(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    iconTint: Color? = null,
    textColor: Color? = null,
    onClick: () -> Unit
) {
    OniSurface(
        variant = OniSurfaceVariant.Soft,
        shape = OniSkin.shapes.card,
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = OniSkin.spacing.sm, horizontal = OniSkin.spacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint ?: OniSkin.colors.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = title,
                style = OniSkin.typography.caption,
                fontWeight = FontWeight.Medium,
                color = textColor ?: OniSkin.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
