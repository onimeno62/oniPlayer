@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.SongEntity
import com.example.ui.components.surface.OniSurface
import com.example.ui.components.surface.OniSurfaceVariant
import com.example.ui.library.components.LibraryEmptyState
import com.example.ui.library.components.SongRow
import com.example.ui.search.*
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.OniSkin
import com.example.ui.viewmodel.MusicPlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray

private const val PREFS_RECENT_SEARCHES_KEY = "oniplayer_recent_searches_v3"
private const val MAX_RECENT_SEARCHES = 12

@Composable
fun SearchScreen(viewModel: MusicPlayerViewModel) {
    val songs by viewModel.allSongs.collectAsStateWithLifecycle()
    val playlists by viewModel.allPlaylists.collectAsStateWithLifecycle()
    val artistSummaries by viewModel.allArtistSummaries.collectAsStateWithLifecycle()
    val currentSong by viewModel.audioEngine.currentSong.collectAsStateWithLifecycle()
    val isPlaying by viewModel.audioEngine.isPlaying.collectAsStateWithLifecycle()
    val pendingLaunch by viewModel.pendingSearchLaunch.collectAsStateWithLifecycle()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedScope by rememberSaveable { mutableStateOf(SearchScope.ALL) }
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    var sortField by rememberSaveable { mutableStateOf(SearchSortField.RELEVANCE) }
    var sortAscending by rememberSaveable { mutableStateOf(true) }
    var filters by remember { mutableStateOf(SearchFilters()) }

    var showSortMenu by remember { mutableStateOf(false) }
    var showSavePlaylistDialog by remember { mutableStateOf(false) }
    var selectedFacetGroup by remember { mutableStateOf<FacetGroupHit?>(null) }
    var songForMenu by remember { mutableStateOf<SongEntity?>(null) }
    var songToEdit by remember { mutableStateOf<SongEntity?>(null) }

    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val reduceMotion = LocalReduceMotion.current
    val sharedPrefs = remember(context) {
        context.getSharedPreferences("oniplayer_search_prefs", Context.MODE_PRIVATE)
    }

    var recentSearches by remember {
        val saved = sharedPrefs.getString(PREFS_RECENT_SEARCHES_KEY, null)
        val ordered = runCatching {
            if (saved.isNullOrBlank()) emptyList()
            else JSONArray(saved).let { array ->
                List(array.length()) { index -> array.getString(index) }
            }
        }.getOrDefault(emptyList())
        mutableStateOf(ordered.take(MAX_RECENT_SEARCHES))
    }

    fun persistRecentSearches(items: List<String>) {
        sharedPrefs.edit()
            .putString(PREFS_RECENT_SEARCHES_KEY, JSONArray(items).toString())
            .apply()
    }

    fun saveRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        val updated = (listOf(trimmed) + recentSearches.filterNot { it.equals(trimmed, ignoreCase = true) })
            .take(MAX_RECENT_SEARCHES)
        recentSearches = updated
        persistRecentSearches(updated)
    }

    fun removeRecentSearch(query: String) {
        val updated = recentSearches.filterNot { it.equals(query, ignoreCase = true) }
        recentSearches = updated
        persistRecentSearches(updated)
    }

    fun clearAllRecentSearches() {
        recentSearches = emptyList()
        sharedPrefs.edit().remove(PREFS_RECENT_SEARCHES_KEY).apply()
    }

    // Consume deep-link search launches from Dashboard, StickyHeader, or Settings
    LaunchedEffect(pendingLaunch) {
        val req = pendingLaunch ?: return@LaunchedEffect
        if (req.query.isNotBlank()) {
            searchQuery = req.query
        }
        if (req.expandFilters) {
            filtersExpanded = true
        }
        viewModel.consumeSearchLaunch()
    }

    val libraryFacets by produceState(initialValue = LibraryFacets(), songs) {
        value = withContext(Dispatchers.Default) {
            SearchEngine.buildFacets(songs)
        }
    }

    // Debounce typed query changes (150ms) so fast typing never spikes frames,
    // while filter/sort/library changes update immediately.
    var debouncedQuery by remember { mutableStateOf(searchQuery) }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            debouncedQuery = ""
        } else {
            delay(150L)
            debouncedQuery = searchQuery
        }
    }

    val searchResults by produceState(
        initialValue = SearchResults(),
        songs, playlists, artistSummaries, debouncedQuery, filters, sortField, sortAscending
    ) {
        value = withContext(Dispatchers.Default) {
            SearchEngine.search(
                songs = songs,
                playlists = playlists,
                artistSummaries = artistSummaries,
                query = debouncedQuery,
                filters = filters,
                sortField = sortField,
                sortAscending = sortAscending
            )
        }
    }

    val trimmedQuery = debouncedQuery.trim()
    val hasActiveQueryOrFilters = trimmedQuery.isNotEmpty() || filters.hasActiveFilters()
    val activeFilterCount = filters.activeCount()
    val matchedTrackEntities = remember(searchResults.tracks) { searchResults.tracks.map { it.song } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("search_screen")
    ) {
        // Search Bar + Filter + Sort Actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = OniSkin.spacing.screenHorizontal, vertical = OniSkin.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .weight(1f)
                    .testTag("oni_search_input"),
                placeholder = {
                    Text(
                        text = "Songs, lyrics, artists, tags, folders...",
                        style = OniSkin.typography.bodyMedium,
                        color = OniSkin.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = OniSkin.colors.primary
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.testTag("search_clear_input")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear search",
                                tint = OniSkin.colors.textSecondary
                            )
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        saveRecentSearch(searchQuery)
                        keyboard?.hide()
                    }
                ),
                shape = OniSkin.shapes.full,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = OniSkin.colors.textPrimary,
                    unfocusedTextColor = OniSkin.colors.textPrimary,
                    focusedBorderColor = OniSkin.colors.primary,
                    unfocusedBorderColor = OniSkin.colors.outline.copy(alpha = 0.5f),
                    cursorColor = OniSkin.colors.primary,
                    focusedContainerColor = OniSkin.colors.surfaceVariant.copy(alpha = 0.35f),
                    unfocusedContainerColor = OniSkin.colors.surfaceVariant.copy(alpha = 0.2f)
                )
            )

            // Multi-filter toggle with active badge count
            BadgedBox(
                badge = {
                    if (activeFilterCount > 0) {
                        Badge(
                            containerColor = OniSkin.colors.primary,
                            contentColor = OniSkin.colors.onPrimary
                        ) {
                            Text(activeFilterCount.toString())
                        }
                    }
                }
            ) {
                IconButton(
                    onClick = { filtersExpanded = !filtersExpanded },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(OniSkin.shapes.full)
                        .background(
                            if (filtersExpanded || activeFilterCount > 0) OniSkin.colors.primary.copy(alpha = 0.16f)
                            else OniSkin.colors.surfaceVariant.copy(alpha = 0.45f)
                        )
                        .testTag("search_filter_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Toggle search filters",
                        tint = if (filtersExpanded || activeFilterCount > 0) OniSkin.colors.primary else OniSkin.colors.textPrimary
                    )
                }
            }

            // Sort menu trigger
            Box {
                IconButton(
                    onClick = { showSortMenu = true },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(OniSkin.shapes.full)
                        .background(OniSkin.colors.surfaceVariant.copy(alpha = 0.45f))
                        .testTag("search_sort_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = "Sort search results",
                        tint = OniSkin.colors.textPrimary
                    )
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false }
                ) {
                    SearchSortField.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            leadingIcon = {
                                if (sortField == option) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = OniSkin.colors.primary)
                                }
                            },
                            onClick = {
                                sortField = option
                                showSortMenu = false
                            }
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(if (sortAscending) "Order: Ascending" else "Order: Descending") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (sortAscending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                contentDescription = null
                            )
                        },
                        onClick = {
                            sortAscending = !sortAscending
                            showSortMenu = false
                        }
                    )
                }
            }
        }

        // Expandable Filter Drawer
        AnimatedVisibility(
            visible = filtersExpanded,
            enter = if (reduceMotion) EnterTransition.None else expandVertically() + fadeIn(),
            exit = if (reduceMotion) ExitTransition.None else shrinkVertically() + fadeOut()
        ) {
            SearchFilterDrawer(
                filters = filters,
                facets = libraryFacets,
                onFiltersChange = { filters = it },
                onResetFilters = { filters = SearchFilters() }
            )
        }

        // Scope Chips
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = OniSkin.spacing.xs),
            contentPadding = PaddingValues(horizontal = OniSkin.spacing.screenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
        ) {
            items(SearchScope.entries, key = { it.name }) { scope ->
                val isSelected = selectedScope == scope
                val count = if (hasActiveQueryOrFilters) searchResults.countFor(scope) else 0
                FilterChip(
                    selected = isSelected,
                    onClick = { selectedScope = scope },
                    modifier = Modifier.testTag("search_scope_${scope.name.lowercase()}"),
                    label = {
                        Text(
                            text = if (hasActiveQueryOrFilters && count > 0) "${scope.label} ($count)" else scope.label,
                            style = OniSkin.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = scope.icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    shape = OniSkin.shapes.full,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OniSkin.colors.primary,
                        selectedLabelColor = OniSkin.colors.onPrimary,
                        selectedLeadingIconColor = OniSkin.colors.onPrimary,
                        containerColor = OniSkin.colors.surfaceVariant.copy(alpha = 0.4f),
                        labelColor = OniSkin.colors.textSecondary,
                        iconColor = OniSkin.colors.textSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        borderColor = if (isSelected) OniSkin.colors.primary else Color.Transparent,
                        selectedBorderColor = OniSkin.colors.primary,
                        enabled = true,
                        selected = isSelected
                    )
                )
            }
        }

        // Body Content
        if (!hasActiveQueryOrFilters) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = OniSkin.spacing.screenHorizontal),
                contentPadding = PaddingValues(top = OniSkin.spacing.xs, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.md)
            ) {
                // Recent Searches
                if (recentSearches.isNotEmpty()) {
                    item(key = "recent_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "RECENT SEARCHES",
                                style = OniSkin.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = OniSkin.colors.primary
                            )
                            TextButton(onClick = { clearAllRecentSearches() }) {
                                Text(
                                    text = "Clear all",
                                    style = OniSkin.typography.caption,
                                    color = OniSkin.colors.textTertiary
                                )
                            }
                        }
                    }
                    items(recentSearches, key = { "recent_$it" }) { queryItem ->
                        OniSurface(
                            variant = OniSurfaceVariant.Soft,
                            shape = OniSkin.shapes.card,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable { searchQuery = queryItem }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = OniSkin.spacing.md, end = OniSkin.spacing.xs, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = OniSkin.colors.textTertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(OniSkin.spacing.md))
                                Text(
                                    text = queryItem,
                                    style = OniSkin.typography.bodyMedium,
                                    color = OniSkin.colors.textPrimary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(
                                    onClick = { removeRecentSearch(queryItem) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove recent search",
                                        tint = OniSkin.colors.textTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Smart Quick Filters
                item(key = "smart_filters_header") {
                    SearchSectionHeader(title = "Quick Filters")
                }
                item(key = "smart_filters_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)) {
                            SmartPresetCard(
                                title = "Lossless Audio",
                                subtitle = "${libraryFacets.losslessCount} tracks",
                                icon = Icons.Default.GraphicEq,
                                onClick = {
                                    filters = filters.copy(qualityTier = QualityTier.LOSSLESS)
                                    selectedScope = SearchScope.TRACKS
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("preset_lossless")
                            )
                            SmartPresetCard(
                                title = "Has Lyrics",
                                subtitle = "${libraryFacets.withLyricsCount} tracks",
                                icon = Icons.Default.Lyrics,
                                onClick = {
                                    filters = filters.copy(lyricsStatus = LyricsStatus.HAS_LYRICS)
                                    selectedScope = SearchScope.LYRICS
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("preset_lyrics")
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)) {
                            SmartPresetCard(
                                title = "Top Rated",
                                subtitle = "4+ stars",
                                icon = Icons.Default.Star,
                                onClick = {
                                    filters = filters.copy(minRating = 4)
                                    selectedScope = SearchScope.TRACKS
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("preset_top_rated")
                            )
                            SmartPresetCard(
                                title = "Never Played",
                                subtitle = "Fresh discoveries",
                                icon = Icons.Default.NewReleases,
                                onClick = {
                                    filters = filters.copy(unplayedOnly = true)
                                    selectedScope = SearchScope.TRACKS
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("preset_unplayed")
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)) {
                            SmartPresetCard(
                                title = "Extended 5m+",
                                subtitle = "Long tracks",
                                icon = Icons.Default.Schedule,
                                onClick = {
                                    filters = filters.copy(durationRange = DurationRange.OVER_5M)
                                    selectedScope = SearchScope.TRACKS
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("preset_long")
                            )
                            SmartPresetCard(
                                title = "Missing Lyrics",
                                subtitle = "Ready to fetch",
                                icon = Icons.Default.FindInPage,
                                onClick = {
                                    filters = filters.copy(lyricsStatus = LyricsStatus.MISSING_LYRICS)
                                    selectedScope = SearchScope.TRACKS
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("preset_missing_lyrics")
                            )
                        }
                    }
                }

                // Library Facet Snapshot
                if (libraryFacets.topGenres.isNotEmpty()) {
                    item(key = "genres_snapshot_header") {
                        SearchSectionHeader(title = "Top Genres")
                    }
                    item(key = "genres_snapshot_row") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs)
                        ) {
                            libraryFacets.topGenres.forEach { (genre, count) ->
                                SearchOptionChip(
                                    label = "$genre ($count)",
                                    selected = false,
                                    icon = Icons.Default.Category,
                                    onClick = {
                                        filters = filters.copy(genreFilter = genre)
                                        selectedScope = SearchScope.TRACKS
                                    }
                                )
                            }
                        }
                    }
                }

                if (libraryFacets.formats.isNotEmpty()) {
                    item(key = "formats_snapshot_header") {
                        SearchSectionHeader(title = "Audio Formats")
                    }
                    item(key = "formats_snapshot_row") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs)
                        ) {
                            libraryFacets.formats.forEach { (format, count) ->
                                SearchOptionChip(
                                    label = "$format ($count)",
                                    selected = false,
                                    icon = Icons.Default.AudioFile,
                                    onClick = {
                                        filters = filters.copy(format = format)
                                        selectedScope = SearchScope.TRACKS
                                    }
                                )
                            }
                        }
                    }
                }

                if (libraryFacets.topYears.isNotEmpty()) {
                    item(key = "years_snapshot_header") {
                        SearchSectionHeader(title = "Years")
                    }
                    item(key = "years_snapshot_row") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs)
                        ) {
                            libraryFacets.topYears.forEach { (year, count) ->
                                SearchOptionChip(
                                    label = "$year ($count)",
                                    selected = false,
                                    icon = Icons.Default.DateRange,
                                    onClick = {
                                        filters = filters.copy(yearFilter = year)
                                        selectedScope = SearchScope.TRACKS
                                    }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val scopeCount = searchResults.countFor(selectedScope)
            if (scopeCount == 0) {
                LibraryEmptyState(
                    title = "No matches found",
                    message = if (trimmedQuery.isNotEmpty()) {
                        "Nothing matched \"$trimmedQuery\" with the active filters."
                    } else {
                        "No tracks match the active filters."
                    },
                    icon = Icons.Default.SearchOff,
                    actionLabel = if (filters.hasActiveFilters()) "Reset Filters" else null,
                    onActionClick = if (filters.hasActiveFilters()) {
                        { filters = SearchFilters() }
                    } else null,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = OniSkin.spacing.screenHorizontal),
                    contentPadding = PaddingValues(top = OniSkin.spacing.xs, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
                ) {
                    // Track Batch Action Bar
                    if ((selectedScope == SearchScope.ALL || selectedScope == SearchScope.TRACKS) && matchedTrackEntities.isNotEmpty()) {
                        item(key = "batch_bar") {
                            TrackResultsBatchBar(
                                trackCount = matchedTrackEntities.size,
                                onPlayAll = {
                                    saveRecentSearch(trimmedQuery)
                                    viewModel.playSong(matchedTrackEntities.first(), matchedTrackEntities)
                                },
                                onShuffleAll = {
                                    saveRecentSearch(trimmedQuery)
                                    val shuffled = matchedTrackEntities.shuffled()
                                    viewModel.playSong(shuffled.first(), shuffled)
                                },
                                onQueueAll = {
                                    saveRecentSearch(trimmedQuery)
                                    matchedTrackEntities.forEach { viewModel.addToQueue(it) }
                                    Toast.makeText(
                                        context,
                                        "Added ${matchedTrackEntities.size} tracks to queue",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onSavePlaylist = { showSavePlaylistDialog = true }
                            )
                        }
                    }

                    // 1. LYRICS MATCHES (prioritized when in LYRICS scope, or shown cleanly in ALL)
                    if (selectedScope == SearchScope.LYRICS && searchResults.lyricMatches.isNotEmpty()) {
                        item(key = "header_lyrics_only") {
                            SearchSectionHeader(title = "Lyric Matches (${searchResults.lyricMatches.size})")
                        }
                        items(searchResults.lyricMatches, key = { "lyric_${it.song.id}" }) { hit ->
                            LyricMatchRow(
                                hit = hit,
                                onClick = {
                                    saveRecentSearch(trimmedQuery)
                                    val list = searchResults.lyricMatches.map { it.song }
                                    if (hit.timestampMs != null) {
                                        viewModel.playSongAtPosition(hit.song, list, hit.timestampMs)
                                    } else {
                                        viewModel.playSong(hit.song, list)
                                    }
                                }
                            )
                        }
                    }

                    // 2. ARTISTS
                    if ((selectedScope == SearchScope.ALL || selectedScope == SearchScope.ARTISTS) && searchResults.artists.isNotEmpty()) {
                        val preview = if (selectedScope == SearchScope.ALL) searchResults.artists.take(4) else searchResults.artists
                        item(key = "header_artists") {
                            SearchSectionHeader(
                                title = "Artists (${searchResults.artists.size})",
                                actionLabel = if (selectedScope == SearchScope.ALL && searchResults.artists.size > 4) "See all" else null,
                                onActionClick = { selectedScope = SearchScope.ARTISTS }
                            )
                        }
                        items(preview, key = { "artist_${it.artistKey}" }) { artist ->
                            SearchResultRow(
                                title = artist.name,
                                subtitle = "${artist.songCount} songs • ${artist.albumCount} albums",
                                icon = Icons.Default.Person,
                                artworkUri = artist.artworkUri,
                                onClick = {
                                    saveRecentSearch(trimmedQuery)
                                    viewModel.selectTab(0)
                                    viewModel.setActiveCategoryIndex(3)
                                    viewModel.setSelectedGroup(artist.artistKey)
                                }
                            )
                        }
                    }

                    // 3. ALBUMS
                    if ((selectedScope == SearchScope.ALL || selectedScope == SearchScope.ALBUMS) && searchResults.albums.isNotEmpty()) {
                        val preview = if (selectedScope == SearchScope.ALL) searchResults.albums.take(4) else searchResults.albums
                        item(key = "header_albums") {
                            SearchSectionHeader(
                                title = "Albums (${searchResults.albums.size})",
                                actionLabel = if (selectedScope == SearchScope.ALL && searchResults.albums.size > 4) "See all" else null,
                                onActionClick = { selectedScope = SearchScope.ALBUMS }
                            )
                        }
                        items(preview, key = { "album_${it.albumKey}" }) { album ->
                            SearchResultRow(
                                title = album.title,
                                subtitle = "${album.artist} • ${album.songCount} songs",
                                icon = Icons.Default.Album,
                                artworkUri = album.artworkUri,
                                onClick = {
                                    saveRecentSearch(trimmedQuery)
                                    viewModel.selectTab(0)
                                    viewModel.setActiveCategoryIndex(2)
                                    viewModel.setSelectedGroup(album.albumKey)
                                }
                            )
                        }
                    }

                    // 4. ALBUM ARTISTS
                    if ((selectedScope == SearchScope.ALL || selectedScope == SearchScope.ALBUM_ARTISTS) && searchResults.albumArtists.isNotEmpty()) {
                        val preview = if (selectedScope == SearchScope.ALL) searchResults.albumArtists.take(4) else searchResults.albumArtists
                        item(key = "header_album_artists") {
                            SearchSectionHeader(
                                title = "Album Artists (${searchResults.albumArtists.size})",
                                actionLabel = if (selectedScope == SearchScope.ALL && searchResults.albumArtists.size > 4) "See all" else null,
                                onActionClick = { selectedScope = SearchScope.ALBUM_ARTISTS }
                            )
                        }
                        items(preview, key = { "album_artist_${it.key}" }) { group ->
                            SearchResultRow(
                                title = group.title,
                                subtitle = group.subtitle,
                                icon = Icons.Default.Groups,
                                artworkUri = group.artworkUri,
                                onClick = {
                                    saveRecentSearch(trimmedQuery)
                                    selectedFacetGroup = group
                                }
                            )
                        }
                    }

                    // 5. FOLDERS (Canonical folderPath deep-link)
                    if ((selectedScope == SearchScope.ALL || selectedScope == SearchScope.FOLDERS) && searchResults.folders.isNotEmpty()) {
                        val preview = if (selectedScope == SearchScope.ALL) searchResults.folders.take(4) else searchResults.folders
                        item(key = "header_folders") {
                            SearchSectionHeader(
                                title = "Folders (${searchResults.folders.size})",
                                actionLabel = if (selectedScope == SearchScope.ALL && searchResults.folders.size > 4) "See all" else null,
                                onActionClick = { selectedScope = SearchScope.FOLDERS }
                            )
                        }
                        items(preview, key = { "folder_${it.folderPath}" }) { folder ->
                            SearchResultRow(
                                title = folder.displayName,
                                subtitle = "${folder.songCount} songs • ${folder.folderPath}",
                                icon = Icons.Default.Folder,
                                artworkUri = folder.artworkUri,
                                onClick = {
                                    saveRecentSearch(trimmedQuery)
                                    viewModel.selectTab(0)
                                    viewModel.setActiveCategoryIndex(1)
                                    viewModel.setSelectedGroup(folder.folderPath)
                                }
                            )
                        }
                    }

                    // 6. GENRES
                    if ((selectedScope == SearchScope.ALL || selectedScope == SearchScope.GENRES) && searchResults.genres.isNotEmpty()) {
                        val preview = if (selectedScope == SearchScope.ALL) searchResults.genres.take(4) else searchResults.genres
                        item(key = "header_genres") {
                            SearchSectionHeader(
                                title = "Genres (${searchResults.genres.size})",
                                actionLabel = if (selectedScope == SearchScope.ALL && searchResults.genres.size > 4) "See all" else null,
                                onActionClick = { selectedScope = SearchScope.GENRES }
                            )
                        }
                        items(preview, key = { "genre_${it.genre}" }) { genre ->
                            SearchResultRow(
                                title = genre.genre,
                                subtitle = "${genre.songCount} songs",
                                icon = Icons.Default.Category,
                                artworkUri = genre.artworkUri,
                                onClick = {
                                    saveRecentSearch(trimmedQuery)
                                    viewModel.selectTab(0)
                                    viewModel.setActiveCategoryIndex(4)
                                    viewModel.setSelectedGroup(genre.genre)
                                }
                            )
                        }
                    }

                    // 7. COMPOSERS
                    if ((selectedScope == SearchScope.ALL || selectedScope == SearchScope.COMPOSERS) && searchResults.composers.isNotEmpty()) {
                        val preview = if (selectedScope == SearchScope.ALL) searchResults.composers.take(4) else searchResults.composers
                        item(key = "header_composers") {
                            SearchSectionHeader(
                                title = "Composers (${searchResults.composers.size})",
                                actionLabel = if (selectedScope == SearchScope.ALL && searchResults.composers.size > 4) "See all" else null,
                                onActionClick = { selectedScope = SearchScope.COMPOSERS }
                            )
                        }
                        items(preview, key = { "composer_${it.key}" }) { group ->
                            SearchResultRow(
                                title = group.title,
                                subtitle = group.subtitle,
                                icon = Icons.Default.EditNote,
                                artworkUri = group.artworkUri,
                                onClick = {
                                    saveRecentSearch(trimmedQuery)
                                    selectedFacetGroup = group
                                }
                            )
                        }
                    }

                    // 8. YEARS
                    if ((selectedScope == SearchScope.ALL || selectedScope == SearchScope.YEARS) && searchResults.years.isNotEmpty()) {
                        val preview = if (selectedScope == SearchScope.ALL) searchResults.years.take(4) else searchResults.years
                        item(key = "header_years") {
                            SearchSectionHeader(
                                title = "Years (${searchResults.years.size})",
                                actionLabel = if (selectedScope == SearchScope.ALL && searchResults.years.size > 4) "See all" else null,
                                onActionClick = { selectedScope = SearchScope.YEARS }
                            )
                        }
                        items(preview, key = { "year_${it.key}" }) { group ->
                            SearchResultRow(
                                title = group.title,
                                subtitle = group.subtitle,
                                icon = Icons.Default.DateRange,
                                artworkUri = group.artworkUri,
                                onClick = {
                                    saveRecentSearch(trimmedQuery)
                                    selectedFacetGroup = group
                                }
                            )
                        }
                    }

                    // 9. PLAYLISTS
                    if ((selectedScope == SearchScope.ALL || selectedScope == SearchScope.PLAYLISTS) && searchResults.playlists.isNotEmpty()) {
                        val preview = if (selectedScope == SearchScope.ALL) searchResults.playlists.take(4) else searchResults.playlists
                        item(key = "header_playlists") {
                            SearchSectionHeader(
                                title = "Playlists (${searchResults.playlists.size})",
                                actionLabel = if (selectedScope == SearchScope.ALL && searchResults.playlists.size > 4) "See all" else null,
                                onActionClick = { selectedScope = SearchScope.PLAYLISTS }
                            )
                        }
                        items(preview, key = { "playlist_${it.id}" }) { playlist ->
                            SearchResultRow(
                                title = playlist.name,
                                subtitle = "${playlist.songCount} songs • ${formatDuration(playlist.totalDurationMs)}",
                                icon = Icons.AutoMirrored.Filled.QueueMusic,
                                artworkUri = playlist.artworkUri,
                                onClick = {
                                    saveRecentSearch(trimmedQuery)
                                    val entity = playlists.find { it.id == playlist.id }
                                    if (entity != null) {
                                        viewModel.selectTab(0)
                                        viewModel.setActiveCategoryIndex(8)
                                        viewModel.setActivePlaylist(entity)
                                    }
                                }
                            )
                        }
                    }

                    // 10. LYRICS PREVIEW IN ALL MODE
                    if (selectedScope == SearchScope.ALL && searchResults.lyricMatches.isNotEmpty()) {
                        item(key = "header_lyrics_all") {
                            SearchSectionHeader(
                                title = "Lyrics (${searchResults.lyricMatches.size})",
                                actionLabel = if (searchResults.lyricMatches.size > 4) "See all" else null,
                                onActionClick = { selectedScope = SearchScope.LYRICS }
                            )
                        }
                        items(searchResults.lyricMatches.take(4), key = { "lyric_all_${it.song.id}" }) { hit ->
                            LyricMatchRow(
                                hit = hit,
                                onClick = {
                                    saveRecentSearch(trimmedQuery)
                                    val list = searchResults.lyricMatches.map { it.song }
                                    if (hit.timestampMs != null) {
                                        viewModel.playSongAtPosition(hit.song, list, hit.timestampMs)
                                    } else {
                                        viewModel.playSong(hit.song, list)
                                    }
                                }
                            )
                        }
                    }

                    // 11. TRACKS
                    if ((selectedScope == SearchScope.ALL || selectedScope == SearchScope.TRACKS) && searchResults.tracks.isNotEmpty()) {
                        item(key = "header_tracks") {
                            SearchSectionHeader(title = "Tracks (${searchResults.tracks.size})")
                        }
                        items(searchResults.tracks, key = { "track_${it.song.id}" }) { hit ->
                            SongRow(
                                song = hit.song,
                                isCurrent = hit.song.id == currentSong?.id,
                                isPlaying = isPlaying,
                                onClick = {
                                    saveRecentSearch(trimmedQuery)
                                    viewModel.playSong(hit.song, matchedTrackEntities)
                                },
                                onShowMenu = { songForMenu = hit.song }
                            )
                        }
                    }
                }
            }
        }
    }

    selectedFacetGroup?.let { group ->
        FacetGroupTracksSheet(
            group = group,
            currentSongId = currentSong?.id,
            isPlaying = isPlaying,
            onPlayAll = {
                if (group.songs.isNotEmpty()) {
                    viewModel.playSong(group.songs.first(), group.songs)
                }
                selectedFacetGroup = null
            },
            onShuffle = {
                if (group.songs.isNotEmpty()) {
                    val shuffled = group.songs.shuffled()
                    viewModel.playSong(shuffled.first(), shuffled)
                }
                selectedFacetGroup = null
            },
            onPlaySong = { song ->
                viewModel.playSong(song, group.songs)
                selectedFacetGroup = null
            },
            onShowSongMenu = { song -> songForMenu = song },
            onDismiss = { selectedFacetGroup = null }
        )
    }

    if (showSavePlaylistDialog) {
        var playlistName by remember {
            mutableStateOf(
                trimmedQuery.takeIf { it.isNotBlank() }?.let { "Search: $it" } ?: "Filtered Mix"
            )
        }
        AlertDialog(
            onDismissRequest = { showSavePlaylistDialog = false },
            containerColor = OniSkin.colors.surface,
            shape = OniSkin.shapes.card,
            title = {
                Text(
                    text = "Save Results as Playlist",
                    style = OniSkin.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = OniSkin.colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)) {
                    Text(
                        text = "${matchedTrackEntities.size} tracks will be added.",
                        style = OniSkin.typography.bodySmall,
                        color = OniSkin.colors.textSecondary
                    )
                    OutlinedTextField(
                        value = playlistName,
                        onValueChange = { playlistName = it },
                        label = { Text("Playlist Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = playlistName.trim()
                        if (name.isNotEmpty() && matchedTrackEntities.isNotEmpty()) {
                            viewModel.createPlaylist(name, matchedTrackEntities.map { it.id })
                            Toast.makeText(context, "Saved playlist \"$name\"", Toast.LENGTH_SHORT).show()
                            showSavePlaylistDialog = false
                        }
                    },
                    enabled = playlistName.trim().isNotEmpty() && matchedTrackEntities.isNotEmpty(),
                    shape = OniSkin.shapes.button
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePlaylistDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    songToEdit?.let { song ->
        AdvancedTagEditorDialog(song = song, viewModel = viewModel, onDismiss = { songToEdit = null })
    }

    songForMenu?.let { song ->
        TrackMenuBottomSheetDialog(
            song = song,
            songs = songs,
            viewModel = viewModel,
            onManualEdit = { songToEdit = song },
            onDismiss = { songForMenu = null }
        )
    }
}
