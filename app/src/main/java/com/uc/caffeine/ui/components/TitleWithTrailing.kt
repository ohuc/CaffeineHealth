package com.uc.caffeine.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Where [TitleWithTrailing] puts its trailing control. */
internal enum class TrailingFit { Inline, InlineCompact, Below }

/**
 * Keeps the trailing control on the title's line whenever it fits: first in its full form, then
 * in its short form ([compactWidth], null when there is none), and only then below the title.
 */
internal fun chooseTrailingFit(
    maxWidth: Int,
    titleWidth: Int,
    gap: Int,
    fullWidth: Int,
    compactWidth: Int?,
): TrailingFit {
    if (fullWidth == 0 || titleWidth + gap + fullWidth <= maxWidth) return TrailingFit.Inline
    if (compactWidth != null && compactWidth > 0 && titleWidth + gap + compactWidth <= maxWidth) {
        return TrailingFit.InlineCompact
    }
    return TrailingFit.Below
}

/**
 * A section title with a control at the end of its line (Home's "My Consumptions" + Coach pill).
 *
 * Window widths differ a lot between phones at their default display and font sizes (many Samsung
 * phones report 360-384 dp where Pixels report 412 dp or more), so the row does not assume the
 * pair fits: it measures the title and the full control, falls back to the control's short form
 * on the same line, and wraps the full control under the title only when even that would not fit.
 * Nothing is truncated. The minimum height constraint (for pane header alignment) is honoured.
 */
@Composable
fun TitleWithTrailing(
    title: @Composable () -> Unit,
    trailing: @Composable (compact: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    hasCompactForm: Boolean = true,
    gap: Dp = 12.dp,
    lineSpacing: Dp = 8.dp,
) {
    SubcomposeLayout(modifier) { constraints ->
        val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else Constraints.Infinity
        val loose = Constraints(maxWidth = maxWidth)
        val gapPx = gap.roundToPx()

        val titlePlaceables = subcompose(Slot.Title, title).map { it.measure(loose) }
        val fullPlaceables = subcompose(Slot.Full) { trailing(false) }.map { it.measure(loose) }
        val titleWidth = titlePlaceables.maxWidth()
        val fullWidth = fullPlaceables.maxWidth()

        val needsCompact = maxWidth != Constraints.Infinity && hasCompactForm &&
            fullWidth > 0 && titleWidth + gapPx + fullWidth > maxWidth
        val compactPlaceables = if (needsCompact) {
            subcompose(Slot.Compact) { trailing(true) }.map { it.measure(loose) }
        } else emptyList()

        val fit = if (maxWidth == Constraints.Infinity) TrailingFit.Inline else chooseTrailingFit(
            maxWidth = maxWidth,
            titleWidth = titleWidth,
            gap = gapPx,
            fullWidth = fullWidth,
            compactWidth = if (needsCompact) compactPlaceables.maxWidth() else null,
        )
        val trailingPlaceables = if (fit == TrailingFit.InlineCompact) compactPlaceables else fullPlaceables
        val trailingWidth = trailingPlaceables.maxWidth()
        val titleHeight = titlePlaceables.maxHeight()
        val trailingHeight = trailingPlaceables.maxHeight()

        val width = if (maxWidth == Constraints.Infinity) titleWidth + gapPx + trailingWidth else maxWidth
        if (fit == TrailingFit.Below) {
            val spacing = if (trailingHeight > 0) lineSpacing.roundToPx() else 0
            val height = maxOf(constraints.minHeight, titleHeight + spacing + trailingHeight)
            layout(width, height) {
                titlePlaceables.forEach { it.placeRelative(0, 0) }
                trailingPlaceables.forEach { it.placeRelative(0, titleHeight + spacing) }
            }
        } else {
            val height = maxOf(constraints.minHeight, titleHeight, trailingHeight)
            layout(width, height) {
                titlePlaceables.forEach { it.placeRelative(0, (height - it.height) / 2) }
                trailingPlaceables.forEach { it.placeRelative(width - it.width, (height - it.height) / 2) }
            }
        }
    }
}

private enum class Slot { Title, Full, Compact }

private fun List<Placeable>.maxWidth() = maxOfOrNull { it.width } ?: 0
private fun List<Placeable>.maxHeight() = maxOfOrNull { it.height } ?: 0
