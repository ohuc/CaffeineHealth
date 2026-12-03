@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.uc.caffeine.ui.screens.settings

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import com.uc.caffeine.R
import com.uc.caffeine.data.AppFont
import com.uc.caffeine.monetization.plusLockedContent
import com.uc.caffeine.monetization.plusLockedSemantics
import com.uc.caffeine.ui.components.rememberAppHaptics
import com.uc.caffeine.ui.theme.CaffeineSurfaceDefaults
import com.uc.caffeine.ui.theme.FontRoles
import com.uc.caffeine.ui.theme.fontRolesFor

/**
 * App font, laid out like a type specimen sheet: a poster that sets a slice of the app in the
 * chosen font (an oversized "Ag" bleeding off the edge behind it), then a strip of "Aa" tiles,
 * each drawn in the font it picks. The chosen tile's glyph sits on a circle that blooms into a
 * cookie. Locked Plus fonts use the same strip below the Plus divider, without the poster.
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

/** The specimen poster: catalogue number, a reading, a drink and a line of text, all in [font]. */
@Composable
private fun FontPoster(font: AppFont, number: Int, total: Int, modifier: Modifier = Modifier) {
    val enterFade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val exitFade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val enterScale = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        AnimatedContent(
            targetState = font,
            transitionSpec = {
                (fadeIn(enterFade) + scaleIn(enterScale, initialScale = 0.94f)) togetherWith fadeOut(exitFade)
            },
            label = "font_poster",
        ) { shown ->
            val roles = remember(shown) { fontRolesFor(shown) }
            val type = MaterialTheme.typography
            val ink = MaterialTheme.colorScheme.onPrimaryContainer
            Box(modifier = Modifier.fillMaxWidth().heightIn(min = 196.dp)) {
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

/** One font in the strip: "Aa" in its heading face over its name. Selection blooms a cookie. */
@Composable
private fun FontTile(font: AppFont, isSelected: Boolean, onClick: () -> Unit) {
    val roles = remember(font) { fontRolesFor(font) }
    val colors = MaterialTheme.colorScheme
    val bloom by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "font_tile_bloom",
    )
    val tileColor by animateColorAsState(
        targetValue = if (isSelected) colors.secondaryContainer else colors.surfaceContainerHigh,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "font_tile_color",
    )
    val glyphColor by animateColorAsState(
        targetValue = if (isSelected) colors.onPrimary else colors.onSurface,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "font_tile_glyph",
    )
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    Column(
        modifier = Modifier
            .width(88.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(tileColor)
            .semantics { selected = isSelected }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(top = 12.dp, bottom = 10.dp, start = 6.dp, end = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(modifier = Modifier.size(60.dp), contentAlignment = Alignment.Center) {
            // The cookie grows out of nothing and keeps a slight twist as it settles.
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .graphicsLayer {
                        scaleX = bloom
                        scaleY = bloom
                        rotationZ = (1f - bloom) * -60f
                    }
                    .background(colors.primary, MorphShape(morph, bloom.coerceIn(0f, 1f))),
            )
            Text(
                text = "Aa",
                style = TextStyle(
                    fontFamily = roles.headline,
                    fontWeight = roles.headingWeight ?: FontWeight.SemiBold,
                    fontSize = MaterialTheme.typography.headlineSmall.fontSize,
                ),
                color = glyphColor,
                maxLines = 1,
            )
        }
        Text(
            text = stringResource(font.labelRes()),
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = roles.label),
            color = if (isSelected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Draws [morph] at [progress], scaled to the layout size. */
private class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress = progress).asComposePath()
        path.transform(Matrix().apply { scale(size.width, size.height) })
        return Outline.Generic(path)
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
