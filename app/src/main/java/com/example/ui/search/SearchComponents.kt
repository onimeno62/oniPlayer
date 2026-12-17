@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.entity.SongEntity
import com.example.ui.components.music.OniArtwork
import com.example.ui.components.surface.OniSurface
import com.example.ui.components.surface.OniSurfaceVariant
import com.example.ui.library.components.SongRow
import com.example.ui.screens.formatDuration
import com.example.ui.theme.OniSkin

@Composable
internal fun SearchFilterDrawer(
    filters: SearchFilters,
    facets: LibraryFacets,
    onFiltersChange: (SearchFilters) -> Unit,
    onResetFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    OniSurface(
        variant = OniSurfaceVariant.Soft,
        shape = OniSkin.shapes.card,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = OniSkin.spacing.screenHorizontal, vertical = OniSkin.spacing.xs)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(OniSkin.spacing.md),
            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FILTERS & QUALITY",
                    style = OniSkin.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = OniSkin.colors.primary
                )
                if (filters.hasActiveFilters()) {
                    TextButton(
                        onClick = onResetFilters,
                        modifier = Modifier.testTag("search_reset_filters")
                    ) {
                        Text(
                            text = "Reset (${filters.activeCount()})",
                            style = OniSkin.typography.labelMedium,
                            color = OniSkin.colors.primary
                        )
                    }
                }
            }

            // Format row
            val formatOptions = remember(facets.formats) {
                listOf("ALL") + facets.formats.map { it.first }
            }
            if (formatOptions.size > 1) {
                FilterChipGroup(
                    label = "Format",
                    items = formatOptions,
                    selected = filters.format,
                    labelFor = { if (it == "ALL") "All Formats" else it },
                    onSelect = { onFiltersChange(filters.copy(format = it)) }
                )
            }

            // Audio quality tier
            FilterChipGroup(
                label = "Audio Quality",
                items = QualityTier.entries,
                selected = filters.qualityTier,
                labelFor = { it.label },
                onSelect = { onFiltersChange(filters.copy(qualityTier = it)) }
            )

            // Duration
            FilterChipGroup(
                label = "Duration",
                items = DurationRange.entries,
                selected = filters.durationRange,
                labelFor = { it.label },
                onSelect = { onFiltersChange(filters.copy(durationRange = it)) }
            )

            // Date added
            FilterChipGroup(
                label = "Date Added",
                items = DateAddedRange.entries,
                selected = filters.dateAddedRange,
                labelFor = { it.label },
                onSelect = { onFiltersChange(filters.copy(dateAddedRange = it)) }
            )

            // Rating & Lyrics
            FilterChipGroup(
                label = "Rating",
                items = listOf(0, 4, 5),
                selected = filters.minRating,
                labelFor = {
                    when (it) {
                        0 -> "Any Rating"
                        4 -> "4+ Stars"
                        else -> "5 Stars"
                    }
                },
                onSelect = { onFiltersChange(filters.copy(minRating = it)) }
            )

            FilterChipGroup(
                label = "Lyrics",
                items = LyricsStatus.entries,
                selected = filters.lyricsStatus,
                labelFor = { it.label },
                onSelect = { onFiltersChange(filters.copy(lyricsStatus = it)) }
            )

            // Quick switches + active genre/year badges
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs)
            ) {
                SearchOptionChip(
                    label = "Favorites Only",
                    selected = filters.favoritesOnly,
                    icon = Icons.Default.Favorite,
                    onClick = { onFiltersChange(filters.copy(favoritesOnly = !filters.favoritesOnly)) }
                )
                SearchOptionChip(
                    label = "Never Played",
                    selected = filters.unplayedOnly,
                    icon = Icons.Default.NewReleases,
                    onClick = { onFiltersChange(filters.copy(unplayedOnly = !filters.unplayedOnly)) }
                )
                if (!filters.genreFilter.isNullOrBlank()) {
                    SearchOptionChip(
                        label = "Genre: ${filters.genreFilter}",
                        selected = true,
                        icon = Icons.Default.Close,
                        onClick = { onFiltersChange(filters.copy(genreFilter = null)) }
                    )
                }
                if (!filters.yearFilter.isNullOrBlank()) {
                    SearchOptionChip(
                        label = "Year: ${filters.yearFilter}",
                        selected = true,
                        icon = Icons.Default.Close,
                        onClick = { onFiltersChange(filters.copy(yearFilter = null)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun <T> FilterChipGroup(
    label: String,
    items: List<T>,
    selected: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs)) {
        Text(
            text = label,
            style = OniSkin.typography.caption,
            fontWeight = FontWeight.SemiBold,
            color = OniSkin.colors.textSecondary
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)) {
            items(items) { item ->
                val isSelected = item == selected
                SearchOptionChip(
                    label = labelFor(item),
                    selected = isSelected,
                    onClick = { onSelect(item) }
                )
            }
        }
    }
}

@Composable
internal fun SearchOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        label = {
            Text(
                text = label,
                style = OniSkin.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        },
        leadingIcon = if (icon != null) {
            {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else null,
        shape = OniSkin.shapes.full,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = OniSkin.colors.primary,
            selectedLabelColor = OniSkin.colors.onPrimary,
            selectedLeadingIconColor = OniSkin.colors.onPrimary,
            containerColor = OniSkin.colors.surface,
            labelColor = OniSkin.colors.textSecondary,
            iconColor = OniSkin.colors.textSecondary
        ),
        border = FilterChipDefaults.filterChipBorder(
            borderColor = OniSkin.colors.outline.copy(alpha = 0.35f),
            selectedBorderColor = OniSkin.colors.primary,
            enabled = true,
            selected = selected
        )
    )
}

@Composable
internal fun TrackResultsBatchBar(
    trackCount: Int,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onQueueAll: () -> Unit,
    onSavePlaylist: () -> Unit,
    modifier: Modifier = Modifier
) {
    OniSurface(
        variant = OniSurfaceVariant.Soft,
        shape = OniSkin.shapes.card,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = OniSkin.spacing.md, vertical = OniSkin.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
        ) {
            Text(
                text = "$trackCount matching ${if (trackCount == 1) "track" else "tracks"}",
                style = OniSkin.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = OniSkin.colors.textPrimary
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
            ) {
                item {
                    Button(
                        onClick = onPlayAll,
                        shape = OniSkin.shapes.button,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("search_play_all_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = OniSkin.colors.primary,
                            contentColor = OniSkin.colors.onPrimary
                        )
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(OniSkin.spacing.xxs))
                        Text("Play All", style = OniSkin.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
                item {
                    FilledTonalButton(
                        onClick = onShuffleAll,
                        shape = OniSkin.shapes.button,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("search_shuffle_button")
                    ) {
                        Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(OniSkin.spacing.xxs))
                        Text("Shuffle", style = OniSkin.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onQueueAll,
                        shape = OniSkin.shapes.button,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("search_queue_all_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(OniSkin.spacing.xxs))
                        Text("Queue All", style = OniSkin.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onSavePlaylist,
                        shape = OniSkin.shapes.button,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("search_save_playlist_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(OniSkin.spacing.xxs))
                        Text("Save Playlist", style = OniSkin.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchSectionHeader(
    title: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = OniSkin.spacing.sm, bottom = OniSkin.spacing.xxs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(),
            style = OniSkin.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = OniSkin.colors.primary
        )
        if (actionLabel != null && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(
                    text = actionLabel,
                    style = OniSkin.typography.labelMedium,
                    color = OniSkin.colors.primary
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = OniSkin.colors.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun SearchResultRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    artworkUri: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OniSurface(
        variant = OniSurfaceVariant.Soft,
        shape = OniSkin.shapes.card,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = OniSkin.spacing.md, vertical = OniSkin.spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!artworkUri.isNullOrBlank()) {
                OniArtwork(
                    artworkUri = artworkUri,
                    contentDescription = null,
                    size = 44.dp,
                    shape = OniSkin.shapes.small,
                    elevation = 0.dp
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(OniSkin.shapes.small)
                        .background(OniSkin.colors.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = OniSkin.colors.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(OniSkin.spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = OniSkin.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = OniSkin.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = OniSkin.typography.bodySmall,
                    color = OniSkin.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = OniSkin.colors.textTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun LyricMatchRow(
    hit: LyricMatchHit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OniSurface(
        variant = OniSurfaceVariant.Soft,
        shape = OniSkin.shapes.card,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = OniSkin.spacing.md, vertical = OniSkin.spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OniArtwork(
                artworkUri = hit.song.albumArtUri,
                contentDescription = null,
                size = 44.dp,
                shape = OniSkin.shapes.small,
                elevation = 0.dp
            )
            Spacer(modifier = Modifier.width(OniSkin.spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                ) {
                    Text(
                        text = hit.song.displayTitle,
                        style = OniSkin.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = OniSkin.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (hit.timestampMs != null) {
                        Text(
                            text = formatDuration(hit.timestampMs),
                            style = OniSkin.typography.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = OniSkin.colors.primary,
                            modifier = Modifier
                                .clip(OniSkin.shapes.xs)
                                .background(OniSkin.colors.primary.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "“${hit.snippet}”",
                    style = OniSkin.typography.bodySmall,
                    color = OniSkin.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = hit.song.displayArtist.ifBlank { "Unknown Artist" },
                    style = OniSkin.typography.caption,
                    color = OniSkin.colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "Play from lyric line",
                tint = OniSkin.colors.primary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
internal fun SmartPresetCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OniSurface(
        variant = OniSurfaceVariant.Soft,
        shape = OniSkin.shapes.card,
        modifier = modifier
            .defaultMinSize(minHeight = 68.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = OniSkin.spacing.md, vertical = OniSkin.spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(OniSkin.shapes.small)
                    .background(OniSkin.colors.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = OniSkin.colors.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(OniSkin.spacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = OniSkin.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = OniSkin.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = OniSkin.typography.caption,
                    color = OniSkin.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun FacetGroupTracksSheet(
    group: FacetGroupHit,
    currentSongId: String?,
    isPlaying: Boolean,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onPlaySong: (SongEntity) -> Unit,
    onShowSongMenu: (SongEntity) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = OniSkin.colors.surface,
        shape = OniSkin.shapes.bottomSheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = OniSkin.spacing.screenHorizontal)
        ) {
            Text(
                text = group.title,
                style = OniSkin.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = OniSkin.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${group.songCount} songs • ${formatDuration(group.totalDurationMs)}",
                style = OniSkin.typography.bodySmall,
                color = OniSkin.colors.textSecondary
            )
            Spacer(modifier = Modifier.height(OniSkin.spacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
            ) {
                Button(
                    onClick = onPlayAll,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = OniSkin.shapes.button,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OniSkin.colors.primary,
                        contentColor = OniSkin.colors.onPrimary
                    )
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(OniSkin.spacing.xxs))
                    Text("Play All", fontWeight = FontWeight.Bold)
                }
                FilledTonalButton(
                    onClick = onShuffle,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = OniSkin.shapes.button
                ) {
                    Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(OniSkin.spacing.xxs))
                    Text("Shuffle", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(OniSkin.spacing.sm))
            HorizontalDivider(color = OniSkin.colors.outline.copy(alpha = 0.2f))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp),
                contentPadding = PaddingValues(vertical = OniSkin.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs)
            ) {
                items(group.songs, key = { it.id }) { song ->
                    SongRow(
                        song = song,
                        isCurrent = song.id == currentSongId,
                        isPlaying = isPlaying,
                        onClick = { onPlaySong(song) },
                        onShowMenu = { onShowSongMenu(song) }
                    )
                }
            }
        }
    }
}
