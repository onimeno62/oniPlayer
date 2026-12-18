@file:OptIn(ExperimentalLayoutApi::class)

package com.example.ui.tagsuite

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.api.FileMetadata
import com.example.data.api.GeminiMusicService
import com.example.data.entity.SongEntity
import com.example.ui.components.music.OniArtwork
import com.example.ui.components.surface.OniSurface
import com.example.ui.components.surface.OniSurfaceVariant
import com.example.ui.screens.TagSearchResult
import com.example.ui.theme.OniSkin
import com.example.ui.viewmodel.MusicPlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun AdvancedTagSuiteDialog(
    song: SongEntity,
    viewModel: MusicPlayerViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val stableSong = remember(song.id) { song }
    val initialDraft = remember(stableSong) { TagDraft.fromSong(stableSong) }
    var draft by rememberSaveable(stableSong.id, stateSaver = TagDraftSaver) {
        mutableStateOf(initialDraft)
    }
    val dirtyFields = remember(draft, initialDraft) { draft.dirtyFields(initialDraft) }

    var activeTab by rememberSaveable(stableSong.id) { mutableStateOf(TagSuiteTab.EDIT) }
    var currentFilePath by rememberSaveable(stableSong.id) { mutableStateOf(stableSong.filePath) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    // Physical file metadata
    var actualMetadata by remember(stableSong.id) { mutableStateOf<FileMetadata?>(null) }
    var isLoadingActualMetadata by remember(stableSong.id) { mutableStateOf(false) }
    LaunchedEffect(currentFilePath) {
        isLoadingActualMetadata = true
        actualMetadata = try {
            GeminiMusicService.readActualFileMetadata(currentFilePath)
        } catch (_: Exception) {
            null
        }
        isLoadingActualMetadata = false
    }

    // Lookup tab shared state (also updated by acoustic fingerprint scan)
    var searchTitle by rememberSaveable(stableSong.id) { mutableStateOf(initialDraft.title) }
    var searchArtist by rememberSaveable(stableSong.id) { mutableStateOf(initialDraft.artist) }
    var selectedSource by rememberSaveable(stableSong.id) { mutableStateOf("All Sources") }
    var tagResults by remember(stableSong.id) { mutableStateOf<List<TagSearchResult>>(emptyList()) }
    var selectedResultIndex by rememberSaveable(stableSong.id) { mutableStateOf<Int?>(null) }
    var hasSearched by rememberSaveable(stableSong.id) { mutableStateOf(false) }

    val handleDismissRequest: () -> Unit = {
        if (dirtyFields.isNotEmpty()) {
            showDiscardConfirm = true
        } else {
            onDismiss()
        }
    }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val persistedUri = withContext(Dispatchers.IO) {
                    persistPickedArtworkToAppStorage(context, uri, stableSong.id)
                }
                draft = draft.copy(albumArtUri = persistedUri)
                Toast.makeText(context, "Cover image updated", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val onPickCover: () -> Unit = {
        coverPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val onExtractEmbedded: () -> Unit = {
        val embedded = Uri.parse("content://media/external/audio/media/${stableSong.id}/albumart").toString()
        draft = draft.copy(albumArtUri = embedded)
        Toast.makeText(context, "Restored embedded album art", Toast.LENGTH_SHORT).show()
    }

    Dialog(
        onDismissRequest = handleDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(onBack = handleDismissRequest)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .padding(horizontal = OniSkin.spacing.sm, vertical = OniSkin.spacing.xs),
            contentAlignment = Alignment.Center
        ) {
            val isTabletModal = maxWidth >= 680.dp
            val useTwoPane = maxWidth >= 760.dp

            OniSurface(
                variant = OniSurfaceVariant.Flat,
                containerColor = OniSkin.colors.surface,
                shape = OniSkin.shapes.dialog,
                elevation = OniSkin.elevation.floating,
                modifier = if (isTabletModal) {
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 960.dp)
                        .heightIn(max = 840.dp)
                } else {
                    Modifier.fillMaxSize()
                }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(OniSkin.spacing.md),
                    verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
                ) {
                    TagSuiteHeader(
                        songTitle = draft.title.ifBlank { stableSong.displayTitle },
                        dirtyCount = dirtyFields.size,
                        onClose = handleDismissRequest
                    )

                    val renderTabContent: @Composable (Boolean, Modifier) -> Unit = { twoPane, contentModifier ->
                        TagSuiteTabContent(
                            activeTab = activeTab,
                            useTwoPane = twoPane,
                            song = stableSong,
                            draft = draft,
                            initialDraft = initialDraft,
                            dirtyFields = dirtyFields,
                            currentFilePath = currentFilePath,
                            actualMetadata = actualMetadata,
                            isLoadingActualMetadata = isLoadingActualMetadata,
                            searchTitle = searchTitle,
                            searchArtist = searchArtist,
                            selectedSource = selectedSource,
                            tagResults = tagResults,
                            selectedResultIndex = selectedResultIndex,
                            hasSearched = hasSearched,
                            viewModel = viewModel,
                            onDraftChange = { draft = it },
                            onPickCover = onPickCover,
                            onExtractEmbedded = onExtractEmbedded,
                            onSearchTitleChange = { searchTitle = it },
                            onSearchArtistChange = { searchArtist = it },
                            onSelectedSourceChange = { selectedSource = it },
                            onResultsLoaded = { results ->
                                tagResults = results
                                hasSearched = true
                                selectedResultIndex = if (results.isNotEmpty()) 0 else null
                            },
                            onSelectResult = { idx ->
                                selectedResultIndex = if (selectedResultIndex == idx) null else idx
                            },
                            onApplyResult = { result, applyText, applyArt, switchToEdit ->
                                draft = draft.applyOnlineResult(result, applyText, applyArt)
                                if (switchToEdit) {
                                    activeTab = TagSuiteTab.EDIT
                                }
                                Toast.makeText(context, "Applied metadata to draft", Toast.LENGTH_SHORT).show()
                            },
                            onLoadEmbeddedHeaders = { meta ->
                                draft = draft.copy(
                                    title = meta.title ?: draft.title,
                                    artist = meta.artist ?: draft.artist,
                                    album = meta.album ?: draft.album,
                                    albumArtist = meta.albumArtist ?: draft.albumArtist,
                                    genre = meta.genre ?: draft.genre,
                                    composer = meta.composer ?: draft.composer,
                                    track = meta.track ?: draft.track,
                                    disc = meta.disc ?: draft.disc,
                                    year = meta.year ?: draft.year,
                                    comment = meta.comment ?: draft.comment
                                )
                                activeTab = TagSuiteTab.EDIT
                            },
                            onFingerprintMatched = { matches, matchedTitle, matchedArtist ->
                                tagResults = matches
                                hasSearched = true
                                selectedResultIndex = 0
                                searchTitle = matchedTitle
                                searchArtist = matchedArtist
                                activeTab = TagSuiteTab.LOOKUP
                            },
                            onFileRenamed = { updatedPath -> currentFilePath = updatedPath },
                            modifier = contentModifier
                        )
                    }

                    if (useTwoPane) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.md)
                        ) {
                            TagSuiteSummaryRail(
                                song = stableSong,
                                draft = draft,
                                dirtyFields = dirtyFields,
                                currentFilePath = currentFilePath,
                                onPickCover = onPickCover,
                                onExtractEmbedded = onExtractEmbedded,
                                onRemoveCover = { draft = draft.copy(albumArtUri = null) },
                                onResetCover = { draft = draft.resetField(TagField.COVER_ART, initialDraft) },
                                modifier = Modifier
                                    .width(260.dp)
                                    .fillMaxHeight()
                            )

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
                            ) {
                                TagSuiteTabBar(activeTab = activeTab, onSelectTab = { activeTab = it })
                                renderTabContent(true, Modifier.weight(1f))
                            }
                        }
                    } else {
                        TagSuiteTabBar(activeTab = activeTab, onSelectTab = { activeTab = it })
                        renderTabContent(false, Modifier.weight(1f))
                    }

                    TagSuiteFooter(
                        dirtyCount = dirtyFields.size,
                        onRevert = {
                            draft = initialDraft
                            Toast.makeText(context, "Reverted unsaved changes", Toast.LENGTH_SHORT).show()
                        },
                        onCancel = handleDismissRequest,
                        onSave = {
                            viewModel.updateSongFullTags(
                                songId = stableSong.id,
                                title = draft.title,
                                artist = draft.artist,
                                album = draft.album,
                                albumArtist = draft.albumArtist,
                                genre = draft.genre,
                                composer = draft.composer,
                                disc = draft.disc,
                                track = draft.track,
                                year = draft.year,
                                comment = draft.comment,
                                bpm = draft.bpm,
                                albumArtUri = draft.albumArtUri
                            )
                            if (draft.rating != initialDraft.rating) {
                                viewModel.updateSongRating(stableSong.id, draft.rating)
                            }
                            Toast.makeText(context, "Metadata saved", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }
                    )
                }
            }
        }
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text("Discard unsaved changes?") },
            text = {
                Text("You have ${dirtyFields.size} modified tag ${if (dirtyFields.size == 1) "field" else "fields"}. Closing now will discard them.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardConfirm = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OniSkin.colors.error,
                        contentColor = OniSkin.colors.onError
                    )
                ) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) {
                    Text("Keep Editing")
                }
            }
        )
    }
}

@Composable
private fun TagSuiteHeader(
    songTitle: String,
    dirtyCount: Int,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
    ) {
        OniSurface(
            variant = OniSurfaceVariant.Flat,
            containerColor = OniSkin.colors.primaryContainer,
            shape = OniSkin.shapes.small,
            modifier = Modifier.size(40.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = OniSkin.colors.primary)
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
            ) {
                Text(
                    text = "Advanced Tag Suite",
                    style = OniSkin.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = OniSkin.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (dirtyCount > 0) {
                    OniSurface(
                        variant = OniSurfaceVariant.Flat,
                        containerColor = OniSkin.colors.primaryContainer,
                        shape = OniSkin.shapes.pill
                    ) {
                        Text(
                            text = "$dirtyCount edited",
                            style = OniSkin.typography.caption,
                            fontWeight = FontWeight.Bold,
                            color = OniSkin.colors.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = OniSkin.spacing.xs, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = songTitle,
                style = OniSkin.typography.caption,
                color = OniSkin.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .size(48.dp)
                .testTag("tag_suite_close")
        ) {
            Icon(Icons.Default.Close, contentDescription = "Close Tag Suite", tint = OniSkin.colors.textPrimary)
        }
    }
}

@Composable
private fun TagSuiteTabBar(
    activeTab: TagSuiteTab,
    onSelectTab: (TagSuiteTab) -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    OniSurface(
        variant = OniSurfaceVariant.Soft,
        shape = OniSkin.shapes.button,
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            val stacked = maxWidth < 400.dp || fontScale > 1.15f
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TagSuiteTab.entries.forEach { tab ->
                    val isSelected = activeTab == tab
                    val icon = when (tab) {
                        TagSuiteTab.EDIT -> Icons.Default.Edit
                        TagSuiteTab.LOOKUP -> Icons.Default.Public
                        TagSuiteTab.SCAN -> Icons.Default.GraphicEq
                        TagSuiteTab.RENAME -> Icons.Default.DriveFileRenameOutline
                    }
                    val tint = if (isSelected) OniSkin.colors.onPrimary else OniSkin.colors.textSecondary
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = if (stacked) 52.dp else 48.dp)
                            .clip(OniSkin.shapes.small)
                            .background(if (isSelected) OniSkin.colors.primary else Color.Transparent)
                            .clickable(role = Role.Tab) { onSelectTab(tab) }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("tag_suite_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (stacked) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = tab.label,
                                    style = OniSkin.typography.caption,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = tint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = tab.label,
                                    style = OniSkin.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = tint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TagSuiteSummaryRail(
    song: SongEntity,
    draft: TagDraft,
    dirtyFields: Set<TagField>,
    currentFilePath: String,
    onPickCover: () -> Unit,
    onExtractEmbedded: () -> Unit,
    onRemoveCover: () -> Unit,
    onResetCover: () -> Unit,
    modifier: Modifier = Modifier
) {
    OniSurface(
        variant = OniSurfaceVariant.Soft,
        shape = OniSkin.shapes.card,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(OniSkin.spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
        ) {
            OniArtwork(
                artworkUri = draft.albumArtUri,
                contentDescription = "Cover art for ${draft.title}",
                size = 176.dp,
                shape = OniSkin.shapes.card
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = draft.title.ifBlank { "Untitled" },
                    style = OniSkin.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = OniSkin.colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = draft.artist.ifBlank { "Unknown Artist" },
                    style = OniSkin.typography.bodySmall,
                    color = OniSkin.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val ratingSuffix = if (draft.rating > 0) " • ★ ${draft.rating}/5" else ""
                Text(
                    text = "${song.format.uppercase().ifBlank { "AUDIO" }} • ${formatTrackDuration(song.duration)}$ratingSuffix",
                    style = OniSkin.typography.caption,
                    color = OniSkin.colors.textTertiary
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs)
            ) {
                IconButton(onClick = onPickCover, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = "Pick cover from Photos", tint = OniSkin.colors.primary)
                }
                IconButton(onClick = onExtractEmbedded, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Album, contentDescription = "Use embedded art", tint = OniSkin.colors.textPrimary)
                }
                IconButton(
                    onClick = onRemoveCover,
                    enabled = !draft.albumArtUri.isNullOrBlank(),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "Remove cover",
                        tint = if (!draft.albumArtUri.isNullOrBlank()) OniSkin.colors.error else OniSkin.colors.textTertiary
                    )
                }
                if (TagField.COVER_ART in dirtyFields) {
                    IconButton(onClick = onResetCover, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Reset cover", tint = OniSkin.colors.primary)
                    }
                }
            }

            HorizontalDivider(color = OniSkin.colors.outline.copy(alpha = 0.2f))

            Text(
                text = File(currentFilePath).name,
                style = OniSkin.typography.caption,
                color = OniSkin.colors.textTertiary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun TagSuiteTabContent(
    activeTab: TagSuiteTab,
    useTwoPane: Boolean,
    song: SongEntity,
    draft: TagDraft,
    initialDraft: TagDraft,
    dirtyFields: Set<TagField>,
    currentFilePath: String,
    actualMetadata: FileMetadata?,
    isLoadingActualMetadata: Boolean,
    searchTitle: String,
    searchArtist: String,
    selectedSource: String,
    tagResults: List<TagSearchResult>,
    selectedResultIndex: Int?,
    hasSearched: Boolean,
    viewModel: MusicPlayerViewModel,
    onDraftChange: (TagDraft) -> Unit,
    onPickCover: () -> Unit,
    onExtractEmbedded: () -> Unit,
    onSearchTitleChange: (String) -> Unit,
    onSearchArtistChange: (String) -> Unit,
    onSelectedSourceChange: (String) -> Unit,
    onResultsLoaded: (List<TagSearchResult>) -> Unit,
    onSelectResult: (Int) -> Unit,
    onApplyResult: (TagSearchResult, Boolean, Boolean, Boolean) -> Unit,
    onLoadEmbeddedHeaders: (FileMetadata) -> Unit,
    onFingerprintMatched: (List<TagSearchResult>, String, String) -> Unit,
    onFileRenamed: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (activeTab) {
            TagSuiteTab.EDIT -> TagSuiteEditTab(
                song = song,
                draft = draft,
                initialDraft = initialDraft,
                dirtyFields = dirtyFields,
                currentFilePath = currentFilePath,
                showInlineArtworkCard = !useTwoPane,
                onDraftChange = onDraftChange,
                onPickCover = onPickCover,
                onExtractEmbedded = onExtractEmbedded
            )

            TagSuiteTab.LOOKUP -> TagSuiteLookupTab(
                draft = draft,
                searchTitle = searchTitle,
                searchArtist = searchArtist,
                selectedSource = selectedSource,
                tagResults = tagResults,
                selectedResultIndex = selectedResultIndex,
                hasSearched = hasSearched,
                onSearchTitleChange = onSearchTitleChange,
                onSearchArtistChange = onSearchArtistChange,
                onSelectedSourceChange = onSelectedSourceChange,
                onResultsLoaded = onResultsLoaded,
                onSelectResult = onSelectResult,
                onApplyResult = onApplyResult
            )

            TagSuiteTab.SCAN -> TagSuiteScanTab(
                song = song,
                draft = draft,
                currentFilePath = currentFilePath,
                actualMetadata = actualMetadata,
                isLoadingActualMetadata = isLoadingActualMetadata,
                onLoadEmbeddedHeaders = onLoadEmbeddedHeaders,
                onFingerprintMatched = onFingerprintMatched
            )

            TagSuiteTab.RENAME -> TagSuiteRenameTab(
                songId = song.id,
                draft = draft,
                currentFilePath = currentFilePath,
                viewModel = viewModel,
                onFileRenamed = onFileRenamed
            )
        }
    }
}

@Composable
private fun TagSuiteFooter(
    dirtyCount: Int,
    onRevert: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val compact = maxWidth < 360.dp || fontScale > 1.2f
        if (compact) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs)
            ) {
                TextButton(
                    onClick = onRevert,
                    enabled = dirtyCount > 0,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("tag_suite_revert")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(OniSkin.spacing.xxs))
                    Text("Revert")
                }

                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }

                Button(
                    onClick = onSave,
                    shape = OniSkin.shapes.button,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("tag_suite_save")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(OniSkin.spacing.xs))
                    Text(if (dirtyCount > 0) "Save ($dirtyCount)" else "Save")
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(
                    onClick = onRevert,
                    enabled = dirtyCount > 0,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("tag_suite_revert")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(OniSkin.spacing.xxs))
                    Text("Revert")
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                ) {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Cancel")
                    }

                    Button(
                        onClick = onSave,
                        shape = OniSkin.shapes.button,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tag_suite_save")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(OniSkin.spacing.xs))
                        Text(if (dirtyCount > 0) "Save ($dirtyCount)" else "Save Changes")
                    }
                }
            }
        }
    }
}
