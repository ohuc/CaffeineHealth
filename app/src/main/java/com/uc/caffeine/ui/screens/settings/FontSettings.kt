package com.uc.caffeine.ui.screens.settings

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlin.math.PI
import kotlin.math.sin
import com.uc.caffeine.R
import com.uc.caffeine.data.AppFont
import com.uc.caffeine.monetization.plusLockedContent
import com.uc.caffeine.monetization.plusLockedSemantics
import com.uc.caffeine.ui.components.rememberAppHaptics
import com.uc.caffeine.ui.theme.CaffeineSurfaceDefaults
import com.uc.caffeine.ui.theme.FontRoles
import com.uc.caffeine.ui.theme.fontRolesFor

/**
 * App font, laid out like a type specimen sheet: a fixed-size poster that sets a slice of the app
 * in the chosen font (an oversized "Ag" bleeding off the edge behind it), then a strip of raised
 * "Aa" tiles, each drawn in the font it picks; the chosen tile fills with colour like a cup.
 * Locked Plus fonts use the same strip below the Plus divider, without the poster.
 */
@Composable
internal fun FontGallery(
    fonts: List<AppFont>,
    selectedFont: AppFont,
    onSelect: (AppFont) -> Unit,
    locked: Boolean = false,
    onLocked: () -> Unit = {},
) {
    val haptics = rememberAppHaptics()
    Surface(
        modifier = Modifier.fillMaxWidth().plusLockedSemantics(locked),
        shape = MaterialTheme.shapes.large,
        color = CaffeineSurfaceDefaults.groupedListContainerColor,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .plusLockedContent(locked),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.FontDownload, contentDescription = null)
                Text(
                    text = stringResource(if (locked) R.string.appearance_more_fonts else R.string.appearance_font_label),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (!locked) {
                FontPoster(
                    font = selectedFont,
                    number = AppFont.entries.indexOf(selectedFont) + 1,
                    total = AppFont.entries.size,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
            val listState = rememberLazyListState()
            // Open with the chosen font in view; later picks are already on screen.
            LaunchedEffect(Unit) {
                val index = fonts.indexOf(selectedFont)
                if (index > 0) listState.scrollToItem((index - 1).coerceAtLeast(0))
            }
            LazyRow(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.plusLockedContent(locked),
            ) {
                itemsIndexed(fonts, key = { _, font -> font.name }) { _, font ->
                    FontTile(
                        font = font,
                        isSelected = !locked && font == selectedFont,
                        onClick = {
                            haptics.toggle()
                            if (locked) onLocked() else if (font != selectedFont) onSelect(font)
                        },
                    )
                }
            }
        }
    }
}

private val PosterHeight = 204.dp

/** The specimen poster: catalogue number, a reading, a drink and a line of text, all in [font]. */
@Composable
private fun FontPoster(font: AppFont, number: Int, total: Int, modifier: Modifier = Modifier) {
    val enterFade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val exitFade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val enterSlide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    Surface(
        modifier = modifier.fillMaxWidth().height(PosterHeight),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        AnimatedContent(
            targetState = font,
            transitionSpec = {
                (fadeIn(enterFade) + slideInVertically(enterSlide) { it / 12 }) togetherWith fadeOut(exitFade)
            },
            // The poster never changes size: fonts differ in line height, the card must not.
            contentAlignment = Alignment.TopStart,
            label = "font_poster",
        ) { shown ->
            val roles = remember(shown) { fontRolesFor(shown) }
            val type = MaterialTheme.typography
            val ink = MaterialTheme.colorScheme.onPrimaryContainer
            Box(modifier = Modifier.fillMaxWidth().height(PosterHeight)) {
                // The art: a giant "Ag" in the heading face, cropped by the poster's corner.
                Text(
                    text = "Ag",
                    style = TextStyle(
                        fontFamily = roles.display,
                        fontWeight = roles.headingWeight ?: FontWeight.Bold,
                        fontSize = type.displayLarge.fontSize * 3.2f,
                        lineHeight = 1.em,
                    ),
                    color = ink.copy(alpha = 0.10f),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 28.dp, y = 36.dp),
                )
                Column(
                    modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(shown.labelRes()).uppercase(),
                            style = type.labelMedium.copy(fontFamily = roles.label, letterSpacing = 0.18.em),
                            color = ink.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.appearance_font_number_format, number, total),
                            style = type.labelMedium.copy(fontFamily = roles.label),
                            color = ink.copy(alpha = 0.6f),
                        )
                    }
                    Text(
                        text = stringResource(R.string.caffeine_mg, 128),
                        style = type.displayMedium.copy(
                            fontFamily = roles.display,
                            fontWeight = roles.headingWeight ?: type.displayMedium.fontWeight,
                        ),
                        maxLines = 1,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    Text(
                        text = stringResource(R.string.appearance_font_preview_title),
                        style = type.titleLarge.copy(fontFamily = roles.title),
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(shown.summaryRes()),
                        style = type.bodyMedium.copy(fontFamily = roles.body),
                        color = ink.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp).fillMaxWidth(0.8f),
                    )
                }
            }
        }
    }
}

/**
 * One font in the strip: "Aa" in its heading face over its short name, on a raised tile.
 * Choosing it pours the primary colour in from the bottom like a cup filling, with a ripple on
 * the surface that settles flat as the tile fills; the glyph gives a small spring bump.
 */
@Composable
private fun FontTile(font: AppFont, isSelected: Boolean, onClick: () -> Unit) {
    val roles = remember(font) { fontRolesFor(font) }
    val colors = MaterialTheme.colorScheme
    val fill by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "font_tile_fill",
    )
    val bump by animateFloatAsState(
        targetValue = if (isSelected) 1.12f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "font_tile_bump",
    )
    val inkColor by animateColorAsState(
        targetValue = if (isSelected) colors.onPrimary else colors.onSurface,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "font_tile_ink",
    )
    val labelColor by animateColorAsState(
        targetValue = if (isSelected) colors.onPrimary.copy(alpha = 0.9f) else colors.onSurfaceVariant,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "font_tile_label",
    )
    val pour = colors.primary
    val wavePath = remember { Path() }
    Surface(
        modifier = Modifier
            .width(88.dp)
            .semantics { selected = isSelected },
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerHighest,
        shadowElevation = 2.dp,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .clickable(role = Role.RadioButton, onClick = onClick)
                .drawBehind {
                    val level = fill.coerceIn(0f, 1f)
                    if (level <= 0f) return@drawBehind
                    val top = size.height * (1f - level)
                    // Ripple height peaks mid-pour and is gone once the tile is full.
                    val amplitude = 7.dp.toPx() * sin(PI.toFloat() * level)
                    val phase = level * 3f * PI.toFloat()
                    wavePath.reset()
                    wavePath.moveTo(0f, size.height)
                    wavePath.lineTo(0f, top)
                    val steps = 24
                    for (i in 0..steps) {
                        val x = size.width * i / steps
                        val y = top + amplitude * sin(phase + 2f * PI.toFloat() * i / steps)
                        wavePath.lineTo(x, y)
                    }
                    wavePath.lineTo(size.width, size.height)
                    wavePath.close()
                    drawPath(wavePath, pour)
                }
                .padding(top = 14.dp, bottom = 12.dp, start = 6.dp, end = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Aa",
                style = TextStyle(
                    fontFamily = roles.headline,
                    fontWeight = roles.headingWeight ?: FontWeight.SemiBold,
                    fontSize = MaterialTheme.typography.headlineMedium.fontSize,
                ),
                color = inkColor,
                maxLines = 1,
                modifier = Modifier
                    .height(48.dp)
                    .wrapContentHeight(Alignment.CenterVertically)
                    .graphicsLayer { scaleX = bump; scaleY = bump },
            )
            Text(
                text = stringResource(font.shortLabelRes()),
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = roles.label),
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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

/** Tile names: the full name where it fits, a short one where the tile would cut it off. */
@StringRes
private fun AppFont.shortLabelRes(): Int = when (this) {
    AppFont.SANS_FLEX -> R.string.appearance_font_sans_flex_short
    AppFont.SPACE_GROTESK -> R.string.appearance_font_space_grotesk_short
    else -> labelRes()
}

@StringRes
private fun AppFont.summaryRes(): Int = when (this) {
    AppFont.MIXED -> R.string.appearance_font_mixed_summary
    AppFont.CLASSIC -> R.string.appearance_font_classic_summary
    AppFont.SYSTEM -> R.string.appearance_font_system_summary
    AppFont.MONTSERRAT, AppFont.INTER, AppFont.SANS_FLEX,
    AppFont.ROBOTO_FLEX, AppFont.SPACE_GROTESK -> R.string.appearance_font_single_summary
}
