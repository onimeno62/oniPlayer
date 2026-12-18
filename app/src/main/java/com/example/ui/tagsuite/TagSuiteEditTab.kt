@file:OptIn(ExperimentalLayoutApi::class)

package com.example.ui.tagsuite

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.api.GeminiMusicService
import com.example.data.entity.SongEntity
import com.example.ui.components.music.OniArtwork
import com.example.ui.components.surface.OniSurface
import com.example.ui.components.surface.OniSurfaceVariant
import com.example.ui.theme.OniSkin
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun TagSuiteEditTab(
    song: SongEntity,
    draft: TagDraft,
    initialDraft: TagDraft,
    dirtyFields: Set<TagField>,
    currentFilePath: String,
    showInlineArtworkCard: Boolean,
    onDraftChange: (TagDraft) -> Unit,
    onPickCover: () -> Unit,
    onExtractEmbedded: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    var isCropped by remember { mutableStateOf(true) }
    var isAiOptimizing by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.md),
        contentPadding = PaddingValues(vertical = OniSkin.spacing.xxs)
    ) {
        if (showInlineArtworkCard) {
            item(key = "cover_card") {
                CoverArtworkCard(
                    song = song,
                    albumArtUri = draft.albumArtUri,
                    isDirty = TagField.COVER_ART in dirtyFields,
                    isCropped = isCropped,
                    onToggleCrop = { isCropped = !isCropped },
                    onPickCover = onPickCover,
                    onExtractEmbedded = onExtractEmbedded,
                    onRemoveCover = {
                        onDraftChange(draft.copy(albumArtUri = null))
                        Toast.makeText(context, "Cover removed in draft", Toast.LENGTH_SHORT).show()
                    },
                    onResetCover = {
                        onDraftChange(draft.resetField(TagField.COVER_ART, initialDraft))
                    }
                )
            }
        }

        item(key = "quick_tools") {
            OniSurface(
                variant = OniSurfaceVariant.Soft,
                shape = OniSkin.shapes.card,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(OniSkin.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                ) {
                    Text(
                        text = "SMART CLEANUP & AUTO-TAG",
                        style = OniSkin.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = OniSkin.colors.primary
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val parsed = parseTagsFromFilename(currentFilePath)
                                if (parsed.title.isBlank()) {
                                    Toast.makeText(context, "Filename had no parseable tags", Toast.LENGTH_SHORT).show()
                                } else {
                                    onDraftChange(
                                        draft.copy(
                                            title = parsed.title.ifBlank { draft.title },
                                            artist = parsed.artist ?: draft.artist,
                                            track = parsed.track ?: draft.track
                                        )
                                    )
                                    Toast.makeText(context, "Parsed tags from filename", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("tag_suite_parse_filename"),
                            shape = OniSkin.shapes.button
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(OniSkin.spacing.xs))
                            Text("From Filename", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        FilledTonalButton(
                            onClick = {
                                val cleanedTitle = GeminiMusicService.cleanMusicTitle(draft.title)
                                val cleanedArtist = GeminiMusicService.cleanMusicArtist(draft.artist)
                                onDraftChange(
                                    draft.copy(
                                        title = cleanedTitle,
                                        artist = cleanedArtist.ifBlank { draft.artist }
                                    )
                                )
                                Toast.makeText(context, "Cleaned title & artist formatting", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("tag_suite_clean_names"),
                            shape = OniSkin.shapes.button
                        ) {
                            Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(OniSkin.spacing.xs))
                            Text("Clean Names", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    isAiOptimizing = true
                                    val result = GeminiMusicService.optimizeMusicTags(
                                        fileName = File(currentFilePath).name,
                                        currentTitle = draft.title,
                                        currentArtist = draft.artist,
                                        currentAlbum = draft.album
                                    )
                                    isAiOptimizing = false
                                    if (result != null) {
                                        onDraftChange(
                                            draft.copy(
                                                title = result.title.ifBlank { draft.title },
                                                artist = result.artist.ifBlank { draft.artist },
                                                album = result.album.ifBlank { draft.album },
                                                genre = result.genre.ifBlank { draft.genre }
                                            )
                                        )
                                        Toast.makeText(context, "Suggested clean metadata loaded into draft", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "Could not generate tag suggestions", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !isAiOptimizing,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("tag_suite_ai_suggest"),
                            shape = OniSkin.shapes.button
                        ) {
                            if (isAiOptimizing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = OniSkin.colors.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(OniSkin.spacing.xs))
                            Text(if (isAiOptimizing) "Optimizing..." else "AI Auto-Tag", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        item(key = "core_metadata") {
            OniSurface(
                variant = OniSurfaceVariant.Soft,
                shape = OniSkin.shapes.card,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(OniSkin.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
                ) {
                    Text(
                        text = "CORE METADATA",
                        style = OniSkin.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = OniSkin.colors.primary
                    )

                    TagTextField(
                        value = draft.title,
                        label = "Song Title",
                        icon = Icons.Default.Title,
                        isDirty = TagField.TITLE in dirtyFields,
                        onValueChange = { onDraftChange(draft.copy(title = it)) },
                        onReset = { onDraftChange(draft.resetField(TagField.TITLE, initialDraft)) },
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        modifier = Modifier.testTag("tag_field_title")
                    )

                    TagTextField(
                        value = draft.artist,
                        label = "Artist",
                        icon = Icons.Default.Person,
                        isDirty = TagField.ARTIST in dirtyFields,
                        onValueChange = { onDraftChange(draft.copy(artist = it)) },
                        onReset = { onDraftChange(draft.resetField(TagField.ARTIST, initialDraft)) },
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        modifier = Modifier.testTag("tag_field_artist")
                    )

                    TagTextField(
                        value = draft.album,
                        label = "Album",
                        icon = Icons.Default.Album,
                        isDirty = TagField.ALBUM in dirtyFields,
                        onValueChange = { onDraftChange(draft.copy(album = it)) },
                        onReset = { onDraftChange(draft.resetField(TagField.ALBUM, initialDraft)) },
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        modifier = Modifier.testTag("tag_field_album")
                    )

                    TagTextField(
                        value = draft.albumArtist,
                        label = "Album Artist",
                        icon = Icons.Default.Group,
                        isDirty = TagField.ALBUM_ARTIST in dirtyFields,
                        onValueChange = { onDraftChange(draft.copy(albumArtist = it)) },
                        onReset = { onDraftChange(draft.resetField(TagField.ALBUM_ARTIST, initialDraft)) },
                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                    )
                }
            }
        }

        item(key = "classification_metadata") {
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
                    val useTwoColumns = maxWidth >= 340.dp
                    Column(verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)) {
                        Text(
                            text = "CLASSIFICATION & SEQUENCING",
                            style = OniSkin.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = OniSkin.colors.primary
                        )

                        AdaptiveFieldPair(
                            useTwoColumns = useTwoColumns,
                            first = { mod ->
                                TagTextField(
                                    value = draft.genre,
                                    label = "Genre",
                                    icon = Icons.Default.Category,
                                    isDirty = TagField.GENRE in dirtyFields,
                                    onValueChange = { onDraftChange(draft.copy(genre = it)) },
                                    onReset = { onDraftChange(draft.resetField(TagField.GENRE, initialDraft)) },
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                    modifier = mod
                                )
                            },
                            second = { mod ->
                                TagTextField(
                                    value = draft.year,
                                    label = "Year",
                                    icon = Icons.Default.CalendarToday,
                                    isDirty = TagField.YEAR in dirtyFields,
                                    keyboardType = KeyboardType.Number,
                                    onValueChange = { onDraftChange(draft.copy(year = it)) },
                                    onReset = { onDraftChange(draft.resetField(TagField.YEAR, initialDraft)) },
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                    modifier = mod
                                )
                            }
                        )

                        AdaptiveFieldPair(
                            useTwoColumns = useTwoColumns,
                            first = { mod ->
                                TagTextField(
                                    value = draft.track,
                                    label = "Track No.",
                                    icon = Icons.Default.Numbers,
                                    isDirty = TagField.TRACK in dirtyFields,
                                    keyboardType = KeyboardType.Number,
                                    onValueChange = { onDraftChange(draft.copy(track = it)) },
                                    onReset = { onDraftChange(draft.resetField(TagField.TRACK, initialDraft)) },
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                    modifier = mod
                                )
                            },
                            second = { mod ->
                                TagTextField(
                                    value = draft.disc,
                                    label = "Disc No.",
                                    icon = Icons.Default.Layers,
                                    isDirty = TagField.DISC in dirtyFields,
                                    keyboardType = KeyboardType.Number,
                                    onValueChange = { onDraftChange(draft.copy(disc = it)) },
                                    onReset = { onDraftChange(draft.resetField(TagField.DISC, initialDraft)) },
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                    modifier = mod
                                )
                            }
                        )

                        AdaptiveFieldPair(
                            useTwoColumns = useTwoColumns,
                            first = { mod ->
                                TagTextField(
                                    value = draft.bpm,
                                    label = "BPM",
                                    icon = Icons.Default.Speed,
                                    isDirty = TagField.BPM in dirtyFields,
                                    keyboardType = KeyboardType.Number,
                                    onValueChange = { onDraftChange(draft.copy(bpm = it)) },
                                    onReset = { onDraftChange(draft.resetField(TagField.BPM, initialDraft)) },
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                    modifier = mod
                                )
                            },
                            second = { mod ->
                                TagTextField(
                                    value = draft.composer,
                                    label = "Composer",
                                    icon = Icons.Default.MusicNote,
                                    isDirty = TagField.COMPOSER in dirtyFields,
                                    onValueChange = { onDraftChange(draft.copy(composer = it)) },
                                    onReset = { onDraftChange(draft.resetField(TagField.COMPOSER, initialDraft)) },
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                    modifier = mod
                                )
                            }
                        )
                    }
                }
            }
        }

        item(key = "notes_metadata") {
            OniSurface(
                variant = OniSurfaceVariant.Soft,
                shape = OniSkin.shapes.card,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(OniSkin.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                ) {
                    Text(
                        text = "NOTES, RATING & COMMENTS",
                        style = OniSkin.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = OniSkin.colors.primary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (TagField.RATING in dirtyFields) "Track Rating *" else "Track Rating",
                            style = OniSkin.typography.bodyMedium,
                            color = if (TagField.RATING in dirtyFields) OniSkin.colors.primary else OniSkin.colors.textSecondary
                        )
                        if (TagField.RATING in dirtyFields) {
                            IconButton(
                                onClick = { onDraftChange(draft.resetField(TagField.RATING, initialDraft)) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = "Revert rating",
                                    tint = OniSkin.colors.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs),
                        verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs)
                    ) {
                        (1..5).forEach { star ->
                            val filled = star <= draft.rating
                            IconButton(
                                onClick = {
                                    val nextRating = if (draft.rating == star) 0 else star
                                    onDraftChange(draft.copy(rating = nextRating))
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("tag_suite_star_$star")
                            ) {
                                Icon(
                                    imageVector = if (filled) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Rate $star stars",
                                    tint = if (filled) OniSkin.colors.primary else OniSkin.colors.textTertiary
                                )
                            }
                        }
                    }

                    TagTextField(
                        value = draft.comment,
                        label = "Comment",
                        icon = Icons.AutoMirrored.Filled.Comment,
                        isDirty = TagField.COMMENT in dirtyFields,
                        singleLine = false,
                        maxLines = 3,
                        imeAction = ImeAction.Done,
                        onValueChange = { onDraftChange(draft.copy(comment = it)) },
                        onReset = { onDraftChange(draft.resetField(TagField.COMMENT, initialDraft)) },
                        onDone = { focusManager.clearFocus() }
                    )
                }
            }
        }
    }
}

@Composable
fun CoverArtworkCard(
    song: SongEntity,
    albumArtUri: String?,
    isDirty: Boolean,
    isCropped: Boolean,
    onToggleCrop: () -> Unit,
    onPickCover: () -> Unit,
    onExtractEmbedded: () -> Unit,
    onRemoveCover: () -> Unit,
    onResetCover: () -> Unit
) {
    OniSurface(
        variant = OniSurfaceVariant.Soft,
        shape = OniSkin.shapes.card,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(OniSkin.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
        ) {
            OniArtwork(
                artworkUri = albumArtUri,
                contentDescription = "Cover preview for ${song.displayTitle}",
                size = 88.dp,
                shape = OniSkin.shapes.small,
                contentScale = if (isCropped) ContentScale.Crop else ContentScale.Fit
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isDirty) "Cover Artwork • Modified" else "Cover Artwork",
                        style = OniSkin.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isDirty) OniSkin.colors.primary else OniSkin.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isDirty) {
                        IconButton(onClick = onResetCover, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Revert cover art",
                                tint = OniSkin.colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs),
                    verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs)
                ) {
                    IconButton(
                        onClick = onPickCover,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("tag_suite_pick_cover")
                    ) {
                        Icon(
                            Icons.Default.PhotoLibrary,
                            contentDescription = "Pick cover from Photos",
                            tint = OniSkin.colors.primary
                        )
                    }

                    IconButton(
                        onClick = onExtractEmbedded,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("tag_suite_restore_cover")
                    ) {
                        Icon(
                            Icons.Default.Album,
                            contentDescription = "Use embedded album art",
                            tint = OniSkin.colors.textPrimary
                        )
                    }

                    IconButton(
                        onClick = onToggleCrop,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Default.Crop,
                            contentDescription = if (isCropped) "Switch cover preview to fit" else "Switch cover preview to crop",
                            tint = if (isCropped) OniSkin.colors.primary else OniSkin.colors.textSecondary
                        )
                    }

                    IconButton(
                        onClick = onRemoveCover,
                        enabled = !albumArtUri.isNullOrBlank(),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Remove cover art",
                            tint = if (!albumArtUri.isNullOrBlank()) OniSkin.colors.error else OniSkin.colors.textTertiary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdaptiveFieldPair(
    useTwoColumns: Boolean,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit
) {
    if (useTwoColumns) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
        ) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
        ) {
            first(Modifier.fillMaxWidth())
            second(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TagTextField(
    value: String,
    label: String,
    icon: ImageVector,
    isDirty: Boolean,
    onValueChange: (String) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onNext: () -> Unit = {},
    onDone: () -> Unit = {}
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = {
            Text(
                text = if (isDirty) "$label *" else label,
                color = if (isDirty) OniSkin.colors.primary else OniSkin.colors.textSecondary
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isDirty) OniSkin.colors.primary else OniSkin.colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        },
        trailingIcon = if (isDirty) {
            {
                IconButton(onClick = onReset, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Revert $label",
                        tint = OniSkin.colors.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else null,
        singleLine = singleLine,
        maxLines = maxLines,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            imeAction = imeAction
        ),
        keyboardActions = KeyboardActions(
            onNext = { onNext() },
            onDone = { onDone() }
        ),
        shape = OniSkin.shapes.button,
        modifier = modifier.fillMaxWidth()
    )
}
