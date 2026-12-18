package com.example.ui.tagsuite

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.api.FileMetadata
import com.example.data.api.GeminiMusicService
import com.example.data.entity.SongEntity
import com.example.ui.components.surface.OniSurface
import com.example.ui.components.surface.OniSurfaceVariant
import com.example.ui.screens.TagSearchResult
import com.example.ui.theme.OniSkin
import com.example.ui.viewmodel.MusicPlayerViewModel
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun TagSuiteScanTab(
    song: SongEntity,
    draft: TagDraft,
    currentFilePath: String,
    actualMetadata: FileMetadata?,
    isLoadingActualMetadata: Boolean,
    onLoadEmbeddedHeaders: (FileMetadata) -> Unit,
    onFingerprintMatched: (List<TagSearchResult>, matchedTitle: String, matchedArtist: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var fingerprintProvider by rememberSaveable { mutableStateOf("AudD API") }
    var audDApiToken by remember { mutableStateOf("") }
    var isFingerprinting by remember { mutableStateOf(false) }

    val fileInfo = remember(currentFilePath) {
        val f = File(currentFilePath)
        Triple(f.exists(), f.length(), f.name)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.md),
        contentPadding = PaddingValues(vertical = OniSkin.spacing.xxs)
    ) {
        item(key = "audio_diagnostics") {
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
                        text = "AUDIO FILE DIAGNOSTICS",
                        style = OniSkin.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = OniSkin.colors.primary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                    ) {
                        DiagnosticPill(label = "Format", value = song.format.uppercase().ifBlank { "AUDIO" }, modifier = Modifier.weight(1f))
                        DiagnosticPill(label = "Bitrate", value = if (song.bitrate > 0) "${song.bitrate} kbps" else "VBR", modifier = Modifier.weight(1f))
                        DiagnosticPill(label = "Size", value = formatFileSize(fileInfo.second), modifier = Modifier.weight(1f))
                    }

                    Text(
                        text = "Duration: ${formatTrackDuration(song.duration)} • Plays: ${song.playCount}",
                        style = OniSkin.typography.bodySmall,
                        color = OniSkin.colors.textSecondary
                    )
                    Text(
                        text = currentFilePath,
                        style = OniSkin.typography.caption,
                        color = OniSkin.colors.textTertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        item(key = "fingerprint_card") {
            OniSurface(
                variant = OniSurfaceVariant.Soft,
                shape = OniSkin.shapes.card,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(OniSkin.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                        ) {
                            Icon(Icons.Default.Hearing, contentDescription = null, tint = OniSkin.colors.primary)
                            Text(
                                text = "ACOUSTIC RECOGNITION",
                                style = OniSkin.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = OniSkin.colors.primary
                            )
                        }
                        if (isFingerprinting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        }
                    }

                    Text(
                        text = "Sample the audio file to recognize untagged tracks and send matches directly to Lookup.",
                        style = OniSkin.typography.bodySmall,
                        color = OniSkin.colors.textSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                    ) {
                        listOf("AudD API", "Gemini AI").forEach { provider ->
                            FilterChip(
                                selected = fingerprintProvider == provider,
                                onClick = { fingerprintProvider = provider },
                                label = { Text(provider) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            )
                        }
                    }

                    if (fingerprintProvider == "AudD API") {
                        OutlinedTextField(
                            value = audDApiToken,
                            onValueChange = { audDApiToken = it },
                            label = { Text("AudD API Token (Optional)") },
                            singleLine = true,
                            shape = OniSkin.shapes.button,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = "Uses Gemini audio analysis with your configured GEMINI_API_KEY secret.",
                            style = OniSkin.typography.caption,
                            color = OniSkin.colors.textTertiary
                        )
                    }

                    Button(
                        onClick = {
                            coroutineScope.launch {
                                if (currentFilePath.isBlank()) {
                                    Toast.makeText(context, "Audio path is empty", Toast.LENGTH_SHORT).show()
                                    return@launch
                                }
                                isFingerprinting = true
                                try {
                                    val recognized = if (fingerprintProvider == "AudD API") {
                                        GeminiMusicService.recognizeMusicByAudD(currentFilePath, audDApiToken)
                                    } else {
                                        GeminiMusicService.recognizeMusicByFingerprint(currentFilePath)
                                    }
                                    if (recognized.isNotEmpty()) {
                                        val mapped = recognized.map { r ->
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
                                        val first = mapped.first()
                                        Toast.makeText(context, "Identified: ${first.title} — ${first.artist}", Toast.LENGTH_LONG).show()
                                        onFingerprintMatched(mapped, first.title, first.artist)
                                    } else {
                                        Toast.makeText(context, "No acoustic match found. Try manual Lookup.", Toast.LENGTH_LONG).show()
                                    }
                                } catch (e: Exception) {
                                    Log.e("TagSuiteScan", "Fingerprint scan failed: ${e.message}", e)
                                    Toast.makeText(context, "Scan failed: ${e.localizedMessage ?: "Error"}", Toast.LENGTH_LONG).show()
                                } finally {
                                    isFingerprinting = false
                                }
                            }
                        },
                        enabled = !isFingerprinting,
                        shape = OniSkin.shapes.button,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("tag_suite_scan_fingerprint")
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(OniSkin.spacing.xs))
                        Text(if (isFingerprinting) "Analyzing Audio..." else "Scan & Identify Track")
                    }
                }
            }
        }

        item(key = "embedded_headers_card") {
            OniSurface(
                variant = OniSurfaceVariant.Soft,
                shape = OniSkin.shapes.card,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(OniSkin.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "EMBEDDED FILE HEADERS",
                            style = OniSkin.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = OniSkin.colors.primary
                        )
                        if (isLoadingActualMetadata) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        }
                    }

                    when {
                        isLoadingActualMetadata -> {
                            Text(
                                text = "Reading raw file metadata headers...",
                                style = OniSkin.typography.bodySmall,
                                color = OniSkin.colors.textSecondary
                            )
                        }

                        actualMetadata == null || (actualMetadata.title.isNullOrBlank() && actualMetadata.artist.isNullOrBlank() && actualMetadata.album.isNullOrBlank()) -> {
                            Text(
                                text = "No embedded physical tags detected on this file.",
                                style = OniSkin.typography.bodySmall,
                                color = OniSkin.colors.textSecondary
                            )
                        }

                        else -> {
                            HeaderLine("Title", actualMetadata.title, draft.title)
                            HeaderLine("Artist", actualMetadata.artist, draft.artist)
                            HeaderLine("Album", actualMetadata.album, draft.album)
                            HeaderLine("Genre", actualMetadata.genre, draft.genre)
                            HeaderLine("Year", actualMetadata.year, draft.year)
                            HeaderLine("Track", actualMetadata.track, draft.track)

                            Spacer(modifier = Modifier.height(OniSkin.spacing.xxs))

                            FilledTonalButton(
                                onClick = {
                                    onLoadEmbeddedHeaders(actualMetadata)
                                    Toast.makeText(context, "Physical file headers loaded into Edit draft", Toast.LENGTH_SHORT).show()
                                },
                                shape = OniSkin.shapes.button,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("tag_suite_load_embedded")
                            ) {
                                Icon(Icons.Default.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(OniSkin.spacing.xs))
                                Text("Load Physical Headers into Edit")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticPill(label: String, value: String, modifier: Modifier = Modifier) {
    OniSurface(
        variant = OniSurfaceVariant.Flat,
        containerColor = OniSkin.colors.surfaceVariant,
        shape = OniSkin.shapes.small,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = OniSkin.spacing.xs, vertical = OniSkin.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = OniSkin.typography.caption, color = OniSkin.colors.textTertiary)
            Text(
                text = value,
                style = OniSkin.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = OniSkin.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HeaderLine(label: String, physicalValue: String?, draftValue: String) {
    val cleanPhysical = physicalValue?.takeIf { it.isNotBlank() } ?: "Not set"
    val differs = physicalValue != null && physicalValue.isNotBlank() && physicalValue != draftValue
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label:",
            style = OniSkin.typography.bodySmall,
            color = OniSkin.colors.textSecondary
        )
        Text(
            text = if (differs) "$cleanPhysical (modified)" else cleanPhysical,
            style = OniSkin.typography.bodySmall,
            fontWeight = if (differs) FontWeight.SemiBold else FontWeight.Normal,
            color = if (differs) OniSkin.colors.primary else OniSkin.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TagSuiteRenameTab(
    songId: String,
    draft: TagDraft,
    currentFilePath: String,
    viewModel: MusicPlayerViewModel,
    onFileRenamed: (newFilePath: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedPattern by rememberSaveable { mutableStateOf(RenamePattern.ARTIST_TITLE) }
    var customPattern by rememberSaveable { mutableStateOf("%artist% - %title%") }
    var zeroPadTrack by rememberSaveable { mutableStateOf(true) }
    var isRenaming by remember { mutableStateOf(false) }

    val activeFile = remember(currentFilePath) { File(currentFilePath) }
    val fileExists = remember(currentFilePath) { activeFile.exists() }

    val activePattern = if (selectedPattern == RenamePattern.CUSTOM) customPattern else selectedPattern.pattern
    val previewName = remember(activePattern, draft, currentFilePath, zeroPadTrack) {
        formatRenameFilename(
            pattern = activePattern,
            draft = draft,
            currentFilePath = currentFilePath,
            zeroPadTrack = zeroPadTrack
        )
    }
    val unchanged = previewName == activeFile.name

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm),
        contentPadding = PaddingValues(vertical = OniSkin.spacing.xxs)
    ) {
        item(key = "current_file_card") {
            OniSurface(
                variant = OniSurfaceVariant.Soft,
                shape = OniSkin.shapes.card,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(OniSkin.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xxs)
                ) {
                    Text(
                        text = "CURRENT PHYSICAL FILE",
                        style = OniSkin.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = OniSkin.colors.primary
                    )
                    Text(
                        text = activeFile.name.ifBlank { "Unknown file" },
                        style = OniSkin.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = OniSkin.colors.textPrimary
                    )
                    Text(
                        text = currentFilePath,
                        style = OniSkin.typography.caption,
                        color = OniSkin.colors.textTertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!fileExists) {
                        Text(
                            text = "Physical file was not found on storage (remote stream or moved file).",
                            style = OniSkin.typography.bodySmall,
                            color = OniSkin.colors.error
                        )
                    }
                }
            }
        }

        item(key = "zero_pad_row") {
            OniSurface(
                variant = OniSurfaceVariant.Soft,
                shape = OniSkin.shapes.card,
                onClick = { zeroPadTrack = !zeroPadTrack },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = OniSkin.spacing.sm, vertical = OniSkin.spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Zero-pad track numbers", style = OniSkin.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Format single digits as 01, 02, 03", style = OniSkin.typography.caption, color = OniSkin.colors.textSecondary)
                    }
                    Switch(checked = zeroPadTrack, onCheckedChange = { zeroPadTrack = it })
                }
            }
        }

        itemsIndexed(RenamePattern.entries) { _, pattern ->
            val isSelected = selectedPattern == pattern
            OniSurface(
                variant = OniSurfaceVariant.Soft,
                shape = OniSkin.shapes.button,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) OniSkin.colors.primary else OniSkin.colors.outline.copy(alpha = 0.2f)
                ),
                onClick = { selectedPattern = pattern },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(horizontal = OniSkin.spacing.sm, vertical = OniSkin.spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = isSelected, onClick = { selectedPattern = pattern })
                    Spacer(modifier = Modifier.width(OniSkin.spacing.xs))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pattern.label, style = OniSkin.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(pattern.example, style = OniSkin.typography.caption, color = OniSkin.colors.textSecondary)
                    }
                }
            }
        }

        if (selectedPattern == RenamePattern.CUSTOM) {
            item(key = "custom_pattern_input") {
                OniSurface(
                    variant = OniSurfaceVariant.Soft,
                    shape = OniSkin.shapes.card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(OniSkin.spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                    ) {
                        OutlinedTextField(
                            value = customPattern,
                            onValueChange = { customPattern = it },
                            label = { Text("Custom Template") },
                            placeholder = { Text("%artist% - %title%") },
                            singleLine = true,
                            shape = OniSkin.shapes.button,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(OniSkin.spacing.xs)
                        ) {
                            listOf("%artist%", "%title%", "%track%", "%album%", "%year%").forEach { token ->
                                AssistChip(
                                    onClick = { customPattern = if (customPattern.isBlank()) token else "$customPattern $token" },
                                    label = { Text(token) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "rename_preview_card") {
            OniSurface(
                variant = OniSurfaceVariant.Elevated,
                shape = OniSkin.shapes.card,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(OniSkin.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
                ) {
                    Text(
                        text = "TARGET FILE NAME PREVIEW",
                        style = OniSkin.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = OniSkin.colors.primary
                    )

                    Text(
                        text = previewName,
                        style = OniSkin.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = OniSkin.colors.textPrimary
                    )

                    Button(
                        onClick = {
                            isRenaming = true
                            viewModel.renameSongFile(
                                songId = songId,
                                newFileName = previewName,
                                onSuccess = { newName ->
                                    isRenaming = false
                                    val parentDir = activeFile.parent ?: ""
                                    val updatedPath = if (parentDir.isNotEmpty()) "$parentDir/$newName" else newName
                                    onFileRenamed(updatedPath)
                                    Toast.makeText(context, "Renamed to $newName", Toast.LENGTH_LONG).show()
                                },
                                onError = { err ->
                                    isRenaming = false
                                    Toast.makeText(context, "Rename failed: $err", Toast.LENGTH_LONG).show()
                                }
                            )
                        },
                        enabled = fileExists && !unchanged && !isRenaming,
                        shape = OniSkin.shapes.button,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("tag_suite_rename_button")
                    ) {
                        Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(OniSkin.spacing.xs))
                        Text(
                            when {
                                isRenaming -> "Renaming File..."
                                unchanged -> "Filename Matches Current"
                                else -> "Rename Physical File"
                            }
                        )
                    }
                }
            }
        }
    }
}
