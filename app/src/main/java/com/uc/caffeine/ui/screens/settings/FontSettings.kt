package com.uc.caffeine.ui.screens.settings

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.uc.caffeine.R
import com.uc.caffeine.data.AppFont
import com.uc.caffeine.monetization.LocalOpenPlus
import com.uc.caffeine.monetization.LocalRequestPlusFeature
import com.uc.caffeine.monetization.PlusDivider
import com.uc.caffeine.monetization.ProFeature
import com.uc.caffeine.monetization.isPlusFeatureLocked
import com.uc.caffeine.monetization.plusLockedContent
import com.uc.caffeine.monetization.plusLockedSemantics
import com.uc.caffeine.ui.components.SettingsPageScaffold
import com.uc.caffeine.ui.components.rememberAppHaptics
import com.uc.caffeine.ui.components.segmentedListItemShapes
import com.uc.caffeine.ui.components.settingsRowColors
import com.uc.caffeine.ui.theme.CaffeineSurfaceDefaults
import com.uc.caffeine.ui.theme.FontRoles
import com.uc.caffeine.ui.theme.fontRolesFor

/**
 * App font: a live preview of the chosen font on top, then one row per font. Each row draws its
 * own name in the font's heading face and its description in the reading face, so the list itself
 * is the comparison. Plus fonts follow the Free/Plus barrier convention when locked.
 */
@Composable
internal fun FontSettingsScreen(
    selectedFont: AppFont,
    onFontChange: (AppFont) -> Unit,
    onBack: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    val locked = isPlusFeatureLocked(ProFeature.AdvancedAppearance)
    val openPlus = LocalOpenPlus.current
    val request = LocalRequestPlusFeature.current
    val freeFonts = if (locked) listOf(AppFont.DEFAULT) else AppFont.entries
    // A saved Plus font is kept while locked but not applied, so preview what is actually shown.
    val previewFont = if (selectedFont in freeFonts) selectedFont else AppFont.DEFAULT

    SettingsPageScaffold(
        title = stringResource(R.string.appearance_font_label),
        showBackButton = true,
        onBack = onBack,
    ) { bottomPadding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true)
                .verticalScroll(rememberScrollState())
                .padding(bottom = bottomPadding + 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FontPreviewCard(previewFont)
            FontOptionGroup(
                fonts = freeFonts,
                selectedFont = previewFont,
                locked = false,
                onClick = { font ->
                    haptics.toggle()
                    if (font != selectedFont) onFontChange(font)
                },
            )
            if (locked) {
                PlusDivider(stringResource(R.string.plus_divider_label), openPlus)
                FontOptionGroup(
                    fonts = AppFont.entries.filter { it != AppFont.DEFAULT },
                    selectedFont = null,
                    locked = true,
                    onClick = {
                        haptics.toggle()
                        request(ProFeature.AdvancedAppearance)
                    },
                )
            }
        }
    }
}

/** A small slice of the app set in [font]: a reading, a drink name and a line of body text. */
@Composable
private fun FontPreviewCard(font: AppFont) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        val enterSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val exitSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        AnimatedContent(
            targetState = font,
            transitionSpec = { fadeIn(enterSpec) togetherWith fadeOut(exitSpec) },
            label = "font_preview",
        ) { shown ->
            val roles = remember(shown) { fontRolesFor(shown) }
            val type = MaterialTheme.typography
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(shown.labelRes()),
                    style = type.labelLarge.copy(fontFamily = roles.label),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
                Text(
                    text = stringResource(R.string.caffeine_mg, 128),
                    style = type.displaySmall.copy(
                        fontFamily = roles.display,
                        fontWeight = roles.headingWeight ?: type.displaySmall.fontWeight,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = stringResource(R.string.appearance_font_preview_title),
                    style = type.titleMedium.copy(fontFamily = roles.title),
                )
                Text(
                    text = stringResource(R.string.appearance_font_preview_body),
                    style = type.bodyMedium.copy(fontFamily = roles.body),
                )
            }
        }
    }
}

@Composable
private fun FontOptionGroup(
    fonts: List<AppFont>,
    selectedFont: AppFont?,
    locked: Boolean,
    onClick: (AppFont) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        fonts.forEachIndexed { index, font ->
            FontOptionRow(
                font = font,
                isSelected = font == selectedFont,
                locked = locked,
                index = index,
                count = fonts.size,
                onClick = { onClick(font) },
            )
        }
    }
}

@Composable
private fun FontOptionRow(
    font: AppFont,
    isSelected: Boolean,
    locked: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    val roles = remember(font) { fontRolesFor(font) }
    val type = MaterialTheme.typography
    SegmentedListItem(
        onClick = onClick,
        modifier = Modifier
            .semantics { selected = isSelected }
            .plusLockedSemantics(locked),
        leadingContent = { FontGlyphTile(roles, isSelected, Modifier.plusLockedContent(locked)) },
        supportingContent = {
            Text(
                text = stringResource(font.summaryRes()),
                style = type.bodyMedium.copy(fontFamily = roles.body),
                color = if (locked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.plusLockedContent(locked),
            )
        },
        trailingContent = {
            // The whole row selects; the radio button only mirrors the state.
            RadioButton(selected = isSelected, onClick = null, modifier = Modifier.plusLockedContent(locked))
        },
        verticalAlignment = Alignment.CenterVertically,
        shapes = segmentedListItemShapes(index, count),
        colors = if (isSelected) ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ) else settingsRowColors(),
    ) {
        Text(
            text = stringResource(font.labelRes()),
            style = type.titleMedium.copy(
                fontFamily = roles.headline,
                fontWeight = roles.headingWeight ?: FontWeight.SemiBold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.plusLockedContent(locked),
        )
    }
}

/** "Aa" in the font's heading face; the tile rounds into a circle when its font is chosen. */
@Composable
private fun FontGlyphTile(roles: FontRoles, isSelected: Boolean, modifier: Modifier = Modifier) {
    val corner by animateDpAsState(
        targetValue = if (isSelected) 24.dp else 12.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "font_tile_corner",
    )
    Surface(
        modifier = modifier.size(48.dp),
        shape = RoundedCornerShape(corner),
        color = if (isSelected) MaterialTheme.colorScheme.primary else CaffeineSurfaceDefaults.groupedListContainerColor,
        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        tonalElevation = if (isSelected) 0.dp else 2.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = "Aa",
                style = TextStyle(
                    fontFamily = roles.headline,
                    fontWeight = roles.headingWeight ?: FontWeight.SemiBold,
                    fontSize = MaterialTheme.typography.titleLarge.fontSize,
                ),
                maxLines = 1,
            )
        }
    }
}

@StringRes
internal fun AppFont.labelRes(): Int = when (this) {
    AppFont.MIXED -> R.string.appearance_font_mixed
    AppFont.MONTSERRAT -> R.string.appearance_font_montserrat
    AppFont.INTER -> R.string.appearance_font_inter
    AppFont.SANS_FLEX -> R.string.appearance_font_sans_flex
    AppFont.ROBOTO_FLEX -> R.string.appearance_font_roboto_flex
    AppFont.CLASSIC -> R.string.appearance_font_classic
    AppFont.SPACE_GROTESK -> R.string.appearance_font_space_grotesk
    AppFont.SYSTEM -> R.string.appearance_font_system
}

@StringRes
private fun AppFont.summaryRes(): Int = when (this) {
    AppFont.MIXED -> R.string.appearance_font_mixed_summary
    AppFont.CLASSIC -> R.string.appearance_font_classic_summary
    AppFont.SYSTEM -> R.string.appearance_font_system_summary
    AppFont.MONTSERRAT, AppFont.INTER, AppFont.SANS_FLEX,
    AppFont.ROBOTO_FLEX, AppFont.SPACE_GROTESK -> R.string.appearance_font_single_summary
}
