package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.OniSkin
import com.example.ui.theme.OniSkinMetadata
import com.example.ui.theme.OniSkinRegistry

/**
 * Visual skin selector displaying miniature surface, corner-radius, palette, and
 * typography previews for every built-in oniPlayer skin.
 */
@Composable
fun SkinPickerSection(
    selectedSkinId: String,
    isDarkPreview: Boolean,
    onSelectSkin: (String) -> Unit
) {
    val activeId = OniSkinRegistry.normalizeId(selectedSkinId)

    SettingSection(
        title = "Skin",
        description = "Switch the entire visual identity — colors, typography, corners, artwork framing, and playback controls.",
        cardModifier = Modifier.testTag("appearance_card_skin")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(OniSkin.spacing.md),
            verticalArrangement = Arrangement.spacedBy(OniSkin.spacing.sm)
        ) {
            OniSkinRegistry.all.forEach { skin ->
                SkinPreviewCard(
                    skin = skin,
                    isSelected = skin.id == activeId,
                    isDarkPreview = isDarkPreview,
                    onClick = { onSelectSkin(skin.id) }
                )
            }
        }
    }
}

@Composable
private fun SkinPreviewCard(
    skin: OniSkinMetadata,
    isSelected: Boolean,
    isDarkPreview: Boolean,
    onClick: () -> Unit
) {
    val bg = if (isDarkPreview) skin.darkPreviewBackground else skin.lightPreviewBackground
    val surf = if (isDarkPreview) skin.darkPreviewSurface else skin.lightPreviewSurface
    val accent = if (isDarkPreview) skin.darkPreviewAccent else skin.lightPreviewAccent
    val cardShape = RoundedCornerShape(skin.previewCornerRadius)
    val outerShape = OniSkin.shapes.card
    val borderStroke = if (isSelected) {
        BorderStroke(2.dp, OniSkin.colors.primary)
    } else {
        BorderStroke(1.dp, OniSkin.colors.outline.copy(alpha = 0.7f))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(outerShape)
            .background(
                if (isSelected) OniSkin.colors.primaryContainer.copy(alpha = 0.35f)
                else OniSkin.colors.surfaceElevated.copy(alpha = 0.55f)
            )
            .border(borderStroke, outerShape)
            .semantics { selected = isSelected }
            .testTag("skin_option_${skin.id}")
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(OniSkin.spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Miniature skin frame showing real background, surface, accent, and corner silhouette
        Box(
            modifier = Modifier
                .size(width = 76.dp, height = 56.dp)
                .clip(cardShape)
                .background(bg)
                .border(1.dp, accent.copy(alpha = 0.35f), cardShape)
                .padding(7.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(RoundedCornerShape((skin.previewCornerRadius / 3f).coerceAtLeast(3.dp)))
                            .background(accent)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(
                            modifier = Modifier
                                .size(width = 30.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isDarkPreview) surf.copy(alpha = 0.95f)
                                    else accent.copy(alpha = 0.4f)
                                )
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 20.dp, height = 3.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.55f))
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape((skin.previewCornerRadius / 2.2f).coerceAtLeast(4.dp)))
                        .background(surf)
                        .border(0.5.dp, accent.copy(alpha = 0.28f), RoundedCornerShape((skin.previewCornerRadius / 2.2f).coerceAtLeast(4.dp))),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 5.dp)
                            .fillMaxWidth(0.55f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(OniSkin.spacing.sm))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = skin.name,
                    style = OniSkin.typography.titleSmall.copy(
                        fontFamily = if (skin.usesSerifHeadings) FontFamily.Serif else FontFamily.Default
                    ),
                    fontWeight = FontWeight.Bold,
                    color = OniSkin.colors.textPrimary
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = skin.tagline,
                style = OniSkin.typography.caption,
                color = OniSkin.colors.textSecondary
            )
            Spacer(modifier = Modifier.height(6.dp))
            // Palette swatch strip
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                SwatchDot(color = bg)
                SwatchDot(color = surf)
                SwatchDot(color = accent)
            }
        }

        Spacer(modifier = Modifier.width(OniSkin.spacing.xs))

        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    if (isSelected) OniSkin.colors.primary
                    else OniSkin.colors.outline.copy(alpha = 0.35f)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected skin",
                    tint = OniSkin.colors.onPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun SwatchDot(color: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(color)
            .border(0.75.dp, OniSkin.colors.outline.copy(alpha = 0.65f), CircleShape)
    )
}
