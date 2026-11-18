package com.uc.caffeine.ui.screens.analytics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import com.uc.caffeine.ui.components.segmentedListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import com.uc.caffeine.R
import com.uc.caffeine.ui.components.CaffeineScreenScaffold
import com.uc.caffeine.ui.components.RollingNumberText
import com.uc.caffeine.ui.components.frostedGlass
import com.uc.caffeine.ui.components.rememberAppHaptics
import com.uc.caffeine.util.AnalyticsRange
import com.uc.caffeine.util.AnalyticsUiState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.roundToInt

private data class AnalyticsNavItem(
    val title: String,
    val summary: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AnalyticsMainPage(
    uiState: AnalyticsUiState,
    expressiveBlur: Boolean,
    onRangeSelected: (AnalyticsRange) -> Unit,
    onTrendsClick: () -> Unit,
    onSourcesClick: () -> Unit,
    onBedtimeClick: () -> Unit,
    onTimeOfDayClick: () -> Unit,
) {
    val haptics = rememberAppHaptics()

    CaffeineScreenScaffold(
        title = stringResource(R.string.analytics_title),
    ) { bottomPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(bottom = bottomPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "range") {
                AnalyticsRangePicker(
                    selectedRange = uiState.selectedRange,
                    onRangeSelected = { range ->
                        haptics.toggle()
                        onRangeSelected(range)
                    },
                )
            }

            if (uiState.hasData) {
                item(key = "summary") {
                    AnalyticsSummaryCard(
                        uiState = uiState,
                        expressiveBlur = expressiveBlur,
                        modifier = Modifier.animateItem(),
                    )
                }
                item(key = "nav") {
                    AnalyticsNavCard(
                        onTrendsClick = {
                            haptics.navigation()
                            onTrendsClick()
                        },
                        onSourcesClick = {
                            haptics.navigation()
                            onSourcesClick()
                        },
                        onBedtimeClick = {
                            haptics.navigation()
                            onBedtimeClick()
                        },
                        onTimeOfDayClick = {
                            haptics.navigation()
                            onTimeOfDayClick()
                        },
                        modifier = Modifier.animateItem(),
                    )
                }
            } else {
                item(key = "empty") {
                    AnalyticsEmptyState(
                        selectedRange = uiState.selectedRange,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AnalyticsNavCard(
    onTrendsClick: () -> Unit,
    onSourcesClick: () -> Unit,
    onBedtimeClick: () -> Unit,
    onTimeOfDayClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = listOf(
        AnalyticsNavItem(
            title = stringResource(R.string.analytics_trends),
            summary = stringResource(R.string.analytics_trends_summary),
            icon = Icons.AutoMirrored.Rounded.ShowChart,
            onClick = onTrendsClick,
        ),
        AnalyticsNavItem(
            title = stringResource(R.string.analytics_caffeine_by_source),
            summary = stringResource(R.string.analytics_caffeine_by_source_summary),
            icon = Icons.Rounded.PieChart,
            onClick = onSourcesClick,
        ),
        AnalyticsNavItem(
            title = stringResource(R.string.analytics_bedtime_impact),
            summary = stringResource(R.string.analytics_bedtime_impact_summary),
            icon = Icons.Rounded.Bedtime,
            onClick = onBedtimeClick,
        ),
        AnalyticsNavItem(
            title = stringResource(R.string.analytics_when_you_drink),
            summary = stringResource(R.string.analytics_when_you_drink_summary),
            icon = Icons.Rounded.Schedule,
            onClick = onTimeOfDayClick,
        ),
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items.forEachIndexed { index, item ->
            SegmentedListItem(
                onClick = item.onClick,
                leadingContent = {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                    )
                },
                content = {
                    Text(text = item.title)
                },
                supportingContent = {
                    // One line, like the Settings navigation rows (see SettingsNavGroup).
                    Text(text = item.summary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                trailingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                    )
                },
                verticalAlignment = Alignment.CenterVertically,
                shapes = segmentedListItemShapes(index, items.size),
                colors = ListItemDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            )
        }
    }
}

/**
 * The range dashboard. Switching ranges recolors it to that range's accent, rolls the figures
 * digit by digit and slides the labels, rather than snapping to the new values. With expressive
 * blur on, its morphing shapes glow through the same frosted glass as the floating toolbar.
 */
@Composable
private fun AnalyticsSummaryCard(
    uiState: AnalyticsUiState,
    expressiveBlur: Boolean,
    modifier: Modifier = Modifier,
) {
    val rangeColors = uiState.selectedRange.colors()
    val colorSpec = MaterialTheme.motionScheme.slowEffectsSpec<Color>()
    val containerColor by animateColorAsState(rangeColors.container, colorSpec, label = "dashboardContainer")
    val contentColor by animateColorAsState(rangeColors.onContainer, colorSpec, label = "dashboardContent")
    val glowColor by animateColorAsState(rangeColors.glow, colorSpec, label = "dashboardGlow")
    val glassState = rememberHazeState()

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = AnalyticsCardShape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (expressiveBlur) {
                // The shapes are drawn on an opaque copy of the container so the blurred layer
                // fully covers them, leaving no sharp edges showing through.
                DecorativeShapesBackground(
                    color = glowColor,
                    shapeAlpha = 0.9f,
                    modifier = Modifier
                        .matchParentSize()
                        .clip(AnalyticsCardShape)
                        .hazeSource(glassState)
                        .background(containerColor),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(AnalyticsCardShape)
                        .frostedGlass(glassState, containerColor),
                )
            } else {
                DecorativeShapesBackground(
                    color = contentColor,
                    shapeAlpha = 0.07f,
                    modifier = Modifier
                        .matchParentSize()
                        .clip(AnalyticsCardShape),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AnimatedContent(
                        targetState = uiState.selectedRange,
                        transitionSpec = { rangeSwapTransform() },
                        label = "dashboardHeadline",
                    ) { range ->
                        Text(
                            text = stringResource(headlineResForRange(range)),
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor.copy(alpha = 0.8f),
                        )
                    }
                    RollingNumberText(
                        text = stringResource(R.string.analytics_value_mg, uiState.totalCaffeineMg),
                        style = MaterialTheme.typography.displaySmallEmphasized.copy(color = contentColor),
                        labelPrefix = "dashboard_total",
                    )
                    Text(
                        text = stringResource(R.string.analytics_total_caffeine_logged),
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor.copy(alpha = 0.82f),
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    maxItemsInEachRow = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) 1 else 2,
                ) {
                    SummaryMetric(
                        label = stringResource(R.string.analytics_average_per_logged_day),
                        value = stringResource(R.string.analytics_value_mg, uiState.averageCaffeinePerDayMg),
                        modifier = Modifier.weight(1f),
                        contentColor = contentColor,
                    )
                    SummaryMetric(
                        label = stringResource(R.string.analytics_safe_nights),
                        value = stringResource(R.string.analytics_safe_nights_value, uiState.safeNights, uiState.totalNights),
                        modifier = Modifier.weight(1f),
                        contentColor = contentColor,
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    maxItemsInEachRow = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) 1 else 2,
                ) {
                    SummaryMetric(
                        label = stringResource(R.string.analytics_top_source),
                        value = uiState.topSourceLabel,
                        modifier = Modifier.weight(1f),
                        contentColor = contentColor,
                        rollDigits = false,
                    )
                    SummaryMetric(
                        label = stringResource(R.string.analytics_sleep_threshold),
                        value = stringResource(R.string.analytics_value_mg, uiState.sleepThresholdMg.roundToInt()),
                        modifier = Modifier.weight(1f),
                        contentColor = contentColor,
                    )
                }
            }
        }
    }
}

/** Later ranges slide in from below, earlier ones from above. */
private fun AnimatedContentTransitionScope<AnalyticsRange>.rangeSwapTransform(): ContentTransform {
    val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
    return (slideInVertically { height -> height * direction / 2 } + fadeIn()) togetherWith
        (slideOutVertically { height -> -height * direction / 2 } + fadeOut()) using
        SizeTransform(clip = false)
}

/**
 * A labelled dashboard figure. Numbers roll digit by digit like everywhere else in the app; text
 * values such as the top source slide and cross-fade instead.
 */
@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    contentColor: Color,
    modifier: Modifier = Modifier,
    rollDigits: Boolean = true,
) {
    val valueStyle = MaterialTheme.typography.titleMediumEmphasized.copy(color = contentColor)

    Column(
        modifier = modifier.padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor.copy(alpha = 0.72f),
        )
        if (rollDigits) {
            RollingNumberText(
                text = value,
                style = valueStyle,
                labelPrefix = "dashboard_metric",
            )
        } else {
            AnimatedContent(
                targetState = value,
                transitionSpec = {
                    (slideInVertically { height -> height / 2 } + fadeIn()) togetherWith
                        (slideOutVertically { height -> -height / 2 } + fadeOut()) using
                        SizeTransform(clip = false)
                },
                label = "dashboardTextMetric",
            ) { text ->
                Text(
                    text = text,
                    style = valueStyle,
                )
            }
        }
    }
}

@Composable
private fun DecorativeShapesBackground(
    color: Color,
    shapeAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "morphShapes")

    // ─── Shape definitions ───────────────────────────────────────────────
    // Each decorative element morphs between two polygon forms instead of
    // drifting its offset position (which caused pixel-by-pixel jank).

    // Shape 1 — top-right, 12-sided polygon ↔ 12-pointed star
    val morph1 = remember {
        Morph(
            start = RoundedPolygon(numVertices = 12, rounding = CornerRounding(0.15f)),
            end = RoundedPolygon.star(numVerticesPerRadius = 12, rounding = CornerRounding(0.1f)),
        )
    }
    val progress1 by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Reverse),
        label = "morph1",
    )
    val rotation1 by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(24000, easing = LinearEasing), RepeatMode.Restart),
        label = "rot1",
    )

    // Shape 2 — bottom-left, 6-sided polygon ↔ 6-pointed star
    val morph2 = remember {
        Morph(
            start = RoundedPolygon(numVertices = 6, rounding = CornerRounding(0.2f)),
            end = RoundedPolygon.star(numVerticesPerRadius = 6, rounding = CornerRounding(0.12f)),
        )
    }
    val progress2 by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing), RepeatMode.Reverse),
        label = "morph2",
    )
    val rotation2 by transition.animateFloat(
        initialValue = 0f, targetValue = -360f,
        animationSpec = infiniteRepeatable(tween(28000, easing = LinearEasing), RepeatMode.Restart),
        label = "rot2",
    )

    // Shape 3 — top-left, 5-sided polygon ↔ 8-sided polygon
    val morph3 = remember {
        Morph(
            start = RoundedPolygon(numVertices = 5, rounding = CornerRounding(0.25f)),
            end = RoundedPolygon(numVertices = 8, rounding = CornerRounding(0.15f)),
        )
    }
    val progress3 by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5000, easing = LinearEasing), RepeatMode.Reverse),
        label = "morph3",
    )
    val rotation3 by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(20000, easing = LinearEasing), RepeatMode.Restart),
        label = "rot3",
    )

    // Shape 4 — bottom-right, 9-sided polygon ↔ 4-sided polygon
    val morph4 = remember {
        Morph(
            start = RoundedPolygon(numVertices = 9, rounding = CornerRounding(0.18f)),
            end = RoundedPolygon(numVertices = 4, rounding = CornerRounding(0.3f)),
        )
    }
    val progress4 by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Reverse),
        label = "morph4",
    )
    val rotation4 by transition.animateFloat(
        initialValue = 0f, targetValue = -360f,
        animationSpec = infiniteRepeatable(tween(32000, easing = LinearEasing), RepeatMode.Restart),
        label = "rot4",
    )

    // ─── Drawing ─────────────────────────────────────────────────────────
    // All shapes are drawn in a single drawWithCache pass — no per-frame
    // layout recomposition, just GPU path rendering.
    Box(
        modifier = modifier
            .clearAndSetSemantics {}
            .drawWithCache {
                val morphColor = color.copy(alpha = shapeAlpha)

                // Pre-compute morph paths for each shape
                val path1 = buildMorphPath(morph1, progress1, rotation1, 110.dp.toPx())
                val path2 = buildMorphPath(morph2, progress2, rotation2, 90.dp.toPx())
                val path3 = buildMorphPath(morph3, progress3, rotation3, 70.dp.toPx())
                val path4 = buildMorphPath(morph4, progress4, rotation4, 75.dp.toPx())

                onDrawBehind {
                    // Top-right — pulled left & down so it doesn't clip into the rounded corner
                    translate(left = size.width - 110.dp.toPx() + 10.dp.toPx(), top = -10.dp.toPx()) {
                        drawPath(path1, morphColor)
                    }
                    // Bottom-left — pulled right & up
                    translate(left = 5.dp.toPx(), top = size.height - 90.dp.toPx() + 5.dp.toPx()) {
                        drawPath(path2, morphColor)
                    }
                    // Top-left — pulled right & down
                    translate(left = 10.dp.toPx(), top = 5.dp.toPx()) {
                        drawPath(path3, morphColor)
                    }
                    // Bottom-right — pulled well away from the corner
                    translate(left = size.width - 75.dp.toPx() + 10.dp.toPx(), top = size.height - 75.dp.toPx() + 5.dp.toPx()) {
                        drawPath(path4, morphColor)
                    }
                }
            },
    )
}

/**
 * Build a Compose [Path] from a [Morph] at the given [progress] and [rotation],
 * scaled to fit within [sizePx] × [sizePx].
 */
private fun buildMorphPath(
    morph: Morph,
    progress: Float,
    rotation: Float,
    sizePx: Float,
): androidx.compose.ui.graphics.Path {
    val matrix = Matrix()
    matrix.scale(sizePx / 2f, sizePx / 2f)
    matrix.translate(1f, 1f)
    matrix.rotateZ(rotation)
    val path = morph.toPath(progress = progress).asComposePath()
    path.transform(matrix)
    return path
}

private fun headlineResForRange(range: AnalyticsRange): Int = when (range) {
    AnalyticsRange.TODAY -> R.string.analytics_headline_today
    AnalyticsRange.YESTERDAY -> R.string.analytics_headline_yesterday
    AnalyticsRange.LAST_7_DAYS -> R.string.analytics_headline_last_7
    AnalyticsRange.LAST_30_DAYS -> R.string.analytics_headline_last_30
    AnalyticsRange.LAST_90_DAYS -> R.string.analytics_headline_last_90
    AnalyticsRange.CUSTOM -> R.string.analytics_headline_custom
}

