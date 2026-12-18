@file:OptIn(ExperimentalLayoutApi::class)

package com.example.ui.tagsuite

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.api.GeminiMusicService
import com.example.ui.components.music.OniArtwork
import com.example.ui.components.surface.OniSurface
import com.example.ui.components.surface.OniSurfaceVariant
import com.example.ui.screens.TagSearchResult
import com.example.ui.theme.OniSkin
import kotlinx.coroutines.launch
import java.util.Locale

private val LOOKUP_SOURCES = listOf("All Sources", "MusicBrainz", "iTunes", "Deezer")

@Composable
fun TagSuiteLookupTab(
    draft: TagDraft,
    searchTitle: String,
    searchArtist: String,
    selectedSource: String,
    tagResults: List<TagSearchResult>,
    selectedResultIndex: Int?,
    hasSearched: Boolean,
    onSearchTitleChange: (String) -> Unit,
    onSearchArtistChange: (String) -> Unit,
    onSelectedSourceChange: (String) -> Unit,
    onResultsLoaded: (List<TagSearchResult>) -> Unit,
    onSelectResult: (Int) -> Unit,
    onApplyResult: (TagSearchResult, applyText: Boolean, applyArt: Boolean, switchToEdit: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    var isSearching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    val runSearch: () -> Unit = {
        if (searchTitle.isBlank() && searchArtist.isBlank()) {
            Toast.makeText(context, "Enter a song title or artist to search", Toast.LENGTH_SHORT).show()
        } else {
            focusManager.clearFocus()
            coroutineScope.launch {
                isSearching = true
                searchError = null
                try {
                    val fetched = GeminiMusicService.searchTagsOnlineMulti(
                        title = searchTitle.trim(),
                        artist = searchArtist.trim(),
                        source = selectedSource
                    )
                    val mapped = fetched.map { r ->
                        TagSearchResult(
                            title = r.title,
                            artist = r.artist,
                            album = r.album,
                            albumArtist = r.albumArtist,
                            genre = r.genre,
                            composer = r.composer,
                            disc = r.disc,
                            track = r.track,
                            year = r.year,
                            comment = r.comment,
                            bpm = r.bpm,
                            albumArtUri = r.albumArtUri,
                            matchDescription = r.matchDescription,
                            confidence = r.confidence
                        )
                    }
                    onResultsLoaded(mapped)
                } catch (e: Exception) {
                    searchError = e.localizedMessage ?: e.message ?: "Unable to reach metadata databases"
                    onResultsLoaded(emptyList())
                } finally {
                    isSearching = false
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm),
        contentPadding = PaddingValues(vertical = OniSkin.spacing.xxs)
    ) {
        item(key = "lookup_form") {
            OniSurface(
                variant = OniSurfaceVariant.Soft,
                shape = OniSkin.shapes.card,
                modifier = Modifier.fillMaxWidth()
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(OniSkin.spacing.sm)
                ) {
                    val sideBySide = maxWidth >= 380.dp
                    Column(verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)) {
                        Text(
                            text = "ONLINE METADATA LOOKUP",
                            style = OniSkin.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = OniSkin.colors.primary
                        )

                        if (sideBySide) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                            ) {
                                OutlinedTextField(
                                    value = searchTitle,
                                    onValueChange = onSearchTitleChange,
                                    label = { Text("Title") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    shape = OniSkin.shapes.button,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = searchArtist,
                                    onValueChange = onSearchArtistChange,
                                    label = { Text("Artist (optional)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                                    shape = OniSkin.shapes.button,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            OutlinedTextField(
                                value = searchTitle,
                                onValueChange = onSearchTitleChange,
                                label = { Text("Title") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                shape = OniSkin.shapes.button,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = searchArtist,
                                onValueChange = onSearchArtistChange,
                                label = { Text("Artist (optional)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                                shape = OniSkin.shapes.button,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs)
                        ) {
                            AssistChip(
                                onClick = {
                                    onSearchTitleChange(draft.title)
                                    onSearchArtistChange(draft.artist)
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Sync from Draft") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tag_suite_lookup_sync")
                            )
                            AssistChip(
                                onClick = {
                                    val prevTitle = searchTitle
                                    onSearchTitleChange(searchArtist)
                                    onSearchArtistChange(prevTitle)
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Swap Title ↔ Artist") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tag_suite_lookup_swap")
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                        ) {
                            LOOKUP_SOURCES.forEach { source ->
                                FilterChip(
                                    selected = selectedSource == source,
                                    onClick = { onSelectedSourceChange(source) },
                                    label = { Text(source) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        Button(
                            onClick = runSearch,
                            enabled = !isSearching,
                            shape = OniSkin.shapes.button,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("tag_suite_search_button")
                        ) {
                            if (isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = OniSkin.colors.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(OniSkin.spacing.xs))
                                Text("Searching databases...")
                            } else {
                                Icon(Icons.AutoMirrored.Filled.ManageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(OniSkin.spacing.xs))
                                Text("Search Databases")
                            }
                        }
                    }
                }
            }
        }

        if (searchError != null) {
            item(key = "lookup_error") {
                OniSurface(
                    variant = OniSurfaceVariant.Flat,
                    containerColor = OniSkin.colors.error.copy(alpha = 0.12f),
                    shape = OniSkin.shapes.card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(OniSkin.spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = OniSkin.colors.error)
                        Text(
                            text = searchError.orEmpty(),
                            style = OniSkin.typography.bodySmall,
                            color = OniSkin.colors.textPrimary
                        )
                    }
                }
            }
        }

        if (hasSearched) {
            item(key = "lookup_results_header") {
                Text(
                    text = if (tagResults.isNotEmpty()) {
                        "MATCHING RELEASES (${tagResults.size})"
                    } else {
                        "NO MATCHING RELEASES"
                    },
                    style = OniSkin.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = OniSkin.colors.primary,
                    modifier = Modifier.padding(top = OniSkin.spacing.xxs)
                )
            }

            if (tagResults.isEmpty() && searchError == null) {
                item(key = "lookup_empty") {
                    OniSurface(
                        variant = OniSurfaceVariant.Soft,
                        shape = OniSkin.shapes.card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(OniSkin.spacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
                        ) {
                            Icon(Icons.Default.SearchOff, contentDescription = null, tint = OniSkin.colors.textSecondary)
                            Text(
                                text = "No release matches returned. Try cleaning the title or clearing the artist field.",
                                style = OniSkin.typography.bodyMedium,
                                color = OniSkin.colors.textSecondary
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(tagResults) { idx, result ->
                    val isSelected = selectedResultIndex == idx
                    val sourceLabel = resolveSourceLabel(result)
                    val diffs = remember(draft, result) { computeResultDiffs(draft, result) }

                    OniSurface(
                        variant = if (isSelected) OniSurfaceVariant.Elevated else OniSurfaceVariant.Soft,
                        shape = OniSkin.shapes.card,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) OniSkin.colors.primary else OniSkin.colors.outline.copy(alpha = 0.2f)
                        ),
                        onClick = { onSelectResult(idx) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(OniSkin.spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
                            ) {
                                OniArtwork(
                                    artworkUri = result.albumArtUri,
                                    contentDescription = "Release cover for ${result.title}",
                                    size = 56.dp,
                                    shape = OniSkin.shapes.small
                                )

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                                    ) {
                                        Text(
                                            text = result.title,
                                            style = OniSkin.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = OniSkin.colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OniSurface(
                                            variant = OniSurfaceVariant.Flat,
                                            containerColor = OniSkin.colors.primaryContainer,
                                            shape = OniSkin.shapes.chip
                                        ) {
                                            Text(
                                                text = sourceLabel,
                                                style = OniSkin.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = OniSkin.colors.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = OniSkin.spacing.xs, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = listOf(result.artist, result.album).filter { it.isNotBlank() }.joinToString(" • "),
                                        style = OniSkin.typography.bodySmall,
                                        color = OniSkin.colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    val metaSummary = buildList {
                                        result.year.takeIf { it.isNotBlank() }?.let { add(it) }
                                        result.genre.takeIf { it.isNotBlank() }?.let { add(it) }
                                        add(String.format(Locale.US, "%.1f/5 match", result.confidence))
                                    }.joinToString(" • ")

                                    Text(
                                        text = metaSummary,
                                        style = OniSkin.typography.caption,
                                        color = OniSkin.colors.textTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isSelected) {
                                Column(verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)) {
                                    HorizontalDivider(color = OniSkin.colors.outline.copy(alpha = 0.2f))

                                    if (diffs.isEmpty() && result.albumArtUri == null) {
                                        Text(
                                            text = "All non-empty fields match your current draft.",
                                            style = OniSkin.typography.bodySmall,
                                            color = OniSkin.colors.textSecondary
                                        )
                                    } else if (diffs.isNotEmpty()) {
                                        Text(
                                            text = "CHANGES TO APPLY (${diffs.size})",
                                            style = OniSkin.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = OniSkin.colors.primary
                                        )
                                        diffs.take(6).forEach { diff ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                                            ) {
                                                Text(
                                                    text = "${diff.label}:",
                                                    style = OniSkin.typography.caption,
                                                    fontWeight = FontWeight.Bold,
                                                    color = OniSkin.colors.textSecondary
                                                )
                                                Text(
                                                    text = "${diff.before} → ${diff.after}",
                                                    style = OniSkin.typography.caption,
                                                    color = OniSkin.colors.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }

                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onApplyResult(result, true, false, false) },
                                            shape = OniSkin.shapes.button,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("tag_suite_apply_text")
                                        ) {
                                            Text("Apply Text", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }

                                        if (!result.albumArtUri.isNullOrBlank()) {
                                            OutlinedButton(
                                                onClick = { onApplyResult(result, false, true, false) },
                                                shape = OniSkin.shapes.button,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("tag_suite_apply_cover")
                                            ) {
                                                Text("Use Cover", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }

                                    Button(
                                        onClick = { onApplyResult(result, true, true, true) },
                                        shape = OniSkin.shapes.button,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("tag_suite_apply_all")
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(OniSkin.spacing.xs))
                                        Text("Apply All & Review in Edit")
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

private fun resolveSourceLabel(result: TagSearchResult): String = when {
    result.comment.contains("MusicBrainz", ignoreCase = true) -> "MusicBrainz"
    result.comment.contains("iTunes", ignoreCase = true) -> "iTunes"
    result.comment.contains("Deezer", ignoreCase = true) -> "Deezer"
    result.comment.contains("AudD", ignoreCase = true) -> "AudD"
    result.comment.contains("Gemini", ignoreCase = true) -> "Gemini AI"
    else -> "Online"
}
