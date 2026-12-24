package com.example.ui.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.entity.SongEntity
import com.example.data.smartplaylist.*
import com.example.ui.theme.OniSkin

/**
 * Rule-builder dialog for creating or editing custom local Smart Playlists.
 */
@Composable
fun SmartPlaylistBuilderDialog(
    songs: List<SongEntity>,
    onSave: (SmartPlaylistDefinition) -> Unit,
    onDismiss: () -> Unit,
    existing: SmartPlaylistDefinition? = null
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var matchMode by remember { mutableStateOf(existing?.matchMode ?: SmartMatchMode.ALL) }
    var sortBy by remember { mutableStateOf(existing?.sortBy ?: SmartSortBy.PLAY_COUNT) }
    var limitText by remember { mutableStateOf(existing?.limit?.toString().orEmpty()) }
    val rules = remember {
        mutableStateListOf<SmartPlaylistRule>().apply {
            if (existing != null && existing.rules.isNotEmpty()) addAll(existing.rules)
            else add(SmartPlaylistRule(SmartRuleField.GENRE, SmartRuleOperator.CONTAINS, ""))
        }
    }

    val previewCount = remember(name, matchMode, sortBy, limitText, rules.toList(), songs) {
        val def = SmartPlaylistDefinition(
            id = existing?.id ?: "preview",
            name = name.ifBlank { "Untitled" },
            matchMode = matchMode,
            rules = rules.toList(),
            sortBy = sortBy,
            limit = limitText.trim().toIntOrNull()?.takeIf { it > 0 }
        )
        SmartPlaylistEngine.evaluate(def, songs).size
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OniSkin.colors.surface,
        titleContentColor = OniSkin.colors.textPrimary,
        textContentColor = OniSkin.colors.textSecondary,
        title = {
            Column {
                Text(
                    if (existing == null) "New Smart Playlist" else "Edit Smart Playlist",
                    style = OniSkin.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "$previewCount matching tracks right now",
                    style = OniSkin.typography.caption,
                    color = OniSkin.colors.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist name") },
                    placeholder = { Text("e.g. High-Res Night Drive") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smart_playlist_name_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmartMatchMode.entries.forEach { mode ->
                        FilterChip(
                            selected = matchMode == mode,
                            onClick = { matchMode = mode },
                            label = { Text(mode.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                rules.forEachIndexed { idx, rule ->
                    RuleEditorRow(
                        rule = rule,
                        canDelete = rules.size > 1,
                        onUpdate = { rules[idx] = it },
                        onDelete = { rules.removeAt(idx) }
                    )
                }

                OutlinedButton(
                    onClick = {
                        rules.add(SmartPlaylistRule(SmartRuleField.RATING, SmartRuleOperator.AT_LEAST, "4"))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("smart_playlist_add_rule_button"),
                    shape = OniSkin.shapes.button
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add rule")
                }

                Text("Sort by", style = OniSkin.typography.labelLarge, color = OniSkin.colors.textPrimary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmartSortBy.entries.forEach { option ->
                        FilterChip(
                            selected = sortBy == option,
                            onClick = { sortBy = option },
                            label = { Text(option.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it.filter(Char::isDigit).take(4) },
                    label = { Text("Max tracks (optional)") },
                    placeholder = { Text("Unlimited") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        onSave(
                            SmartPlaylistDefinition(
                                id = existing?.id ?: "sp_${System.currentTimeMillis()}",
                                name = trimmed,
                                matchMode = matchMode,
                                rules = rules.toList(),
                                sortBy = sortBy,
                                limit = limitText.trim().toIntOrNull()?.takeIf { it > 0 }
                            )
                        )
                    }
                },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("smart_playlist_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun RuleEditorRow(
    rule: SmartPlaylistRule,
    canDelete: Boolean,
    onUpdate: (SmartPlaylistRule) -> Unit,
    onDelete: () -> Unit
) {
    var fieldExpanded by remember { mutableStateOf(false) }
    var opExpanded by remember { mutableStateOf(false) }
    val validOps = remember(rule.field) { SmartPlaylistEngine.operatorsFor(rule.field) }

    Surface(
        shape = OniSkin.shapes.medium,
        color = OniSkin.colors.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { fieldExpanded = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Text(rule.field.label, maxLines = 1)
                    }
                    DropdownMenu(expanded = fieldExpanded, onDismissRequest = { fieldExpanded = false }) {
                        SmartRuleField.entries.forEach { field ->
                            DropdownMenuItem(
                                text = { Text(field.label) },
                                onClick = {
                                    fieldExpanded = false
                                    onUpdate(
                                        rule.copy(
                                            field = field,
                                            operator = SmartPlaylistEngine.defaultOperatorFor(field),
                                            value = ""
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(0.9f)) {
                    OutlinedButton(
                        onClick = { opExpanded = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Text(rule.operator.label, maxLines = 1)
                    }
                    DropdownMenu(expanded = opExpanded, onDismissRequest = { opExpanded = false }) {
                        validOps.forEach { op ->
                            DropdownMenuItem(
                                text = { Text(op.label) },
                                onClick = {
                                    opExpanded = false
                                    onUpdate(rule.copy(operator = op))
                                }
                            )
                        }
                    }
                }
                if (canDelete) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Remove rule",
                            tint = OniSkin.colors.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            if (!rule.field.isBoolean) {
                OutlinedTextField(
                    value = rule.value,
                    onValueChange = { next ->
                        val sanitized = if (rule.field.isNumeric) next.filter(Char::isDigit) else next
                        onUpdate(rule.copy(value = sanitized))
                    },
                    label = { Text("Value") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
