package com.uc.caffeine.ui.screens.analytics

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChart
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLineComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.columnSeries
import com.patrykandpatrick.vico.compose.cartesian.data.lineSeries
import com.patrykandpatrick.vico.compose.cartesian.layer.CartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerController
import com.patrykandpatrick.vico.compose.cartesian.marker.ColumnCartesianLayerMarkerTarget
import com.patrykandpatrick.vico.compose.cartesian.marker.DefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.LineCartesianLayerMarkerTarget
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.Insets
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.common.component.ShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
import com.uc.caffeine.R
import com.uc.caffeine.ui.components.AdaptiveConnectedButtonGroup
import com.uc.caffeine.ui.components.SettingsPageScaffold
import com.uc.caffeine.ui.components.rememberAppHaptics
import com.uc.caffeine.ui.theme.CaffeineSurfaceDefaults
import com.uc.caffeine.util.AnalyticsRange
import com.uc.caffeine.util.AnalyticsTrend
import com.uc.caffeine.util.AnalyticsUiState
import com.uc.caffeine.util.TrendBucket
import com.uc.caffeine.util.TrendGranularity
import com.uc.caffeine.util.buildAnalyticsTrend
import com.uc.caffeine.util.chartLabelForCategoryKey
import com.uc.caffeine.util.defaultTrendGranularity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Points drawn on the line only while they are far enough apart to read as dots. */
private const val MaxBucketsWithPoints = 16

/** Roughly how many dates fit under a chart on a phone. */
private const val TargetAxisLabels = 5

/**
 * Average caffeine per day over time (#66): a line of the daily average, then the same average as
 * bars stacked by source. Day, week or month steps average over the calendar days of each step, so
 * the three views agree; empty days count as 0 mg.
 */
@Composable
internal fun AnalyticsTrendsPage(
    uiState: AnalyticsUiState,
    onRangeSelected: (AnalyticsRange) -> Unit,
    onCustomRange: (LocalDate, LocalDate) -> Unit,
    onBack: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    var showRangeSheet by rememberSaveable { mutableStateOf(false) }
    // A new range starts from the step that suits its length; a picked step holds until then.
    var granularity by rememberSaveable(uiState.selectedRange, uiState.customStartDate, uiState.customEndDate) {
        mutableStateOf(defaultTrendGranularity(uiState.trendDays.size))
    }
    val locale = LocalConfiguration.current.locales[0]
    val firstDayOfWeek = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
    val trend = remember(uiState.trendDays, granularity, firstDayOfWeek) {
        buildAnalyticsTrend(uiState.trendDays, granularity, firstDayOfWeek)
    }
    val labels = rememberTrendLabels(trend, granularity, locale)

    SettingsPageScaffold(
        title = stringResource(R.string.analytics_trends),
        showBackButton = true,
        onBack = onBack,
    ) { bottomPadding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = bottomPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "range") {
                AnalyticsRangeButton(
                    selectedRange = uiState.selectedRange,
                    customStartDate = uiState.customStartDate,
                    customEndDate = uiState.customEndDate,
                    onClick = { showRangeSheet = true },
                )
            }

            if (uiState.hasData) {
                item(key = "step") {
                    TrendStepPicker(
                        selected = granularity,
                        onSelect = { step ->
                            haptics.toggle()
                            granularity = step
                        },
                        modifier = Modifier.animateItem(),
                    )
                }
                if (trend.buckets.size < 2) {
                    item(key = "need_more") {
                        TrendNeedMoreCard(modifier = Modifier.animateItem())
                    }
                } else {
                    item(key = "average") {
                        TrendAverageCard(
                            buckets = trend.buckets,
                            labels = labels,
                            modifier = Modifier.animateItem(),
                        )
                    }
                    item(key = "sources") {
                        TrendSourcesCard(
                            trend = trend,
                            labels = labels,
                            modifier = Modifier.animateItem(),
                        )
                    }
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

    if (showRangeSheet) {
        AnalyticsRangeBottomSheet(
            selectedRange = uiState.selectedRange,
            onRangeSelected = { range ->
                haptics.toggle()
                onRangeSelected(range)
            },
            onCustomRange = { start, end ->
                haptics.toggle()
                onCustomRange(start, end)
            },
            onDismiss = { showRangeSheet = false },
        )
    }
}

@Composable
private fun TrendStepPicker(
    selected: TrendGranularity,
    onSelect: (TrendGranularity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val steps = TrendGranularity.entries
    AdaptiveConnectedButtonGroup(
        itemCount = steps.size,
        modifier = modifier.fillMaxWidth(),
    ) { index, shapes ->
        val step = steps[index]
        ToggleButton(
            checked = selected == step,
            onCheckedChange = { checked -> if (checked && selected != step) onSelect(step) },
            shapes = shapes,
        ) {
            Text(stringResource(step.labelRes), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Short labels under the axis and the longer ones the tap marker shows, one of each per bucket. */
private class TrendLabels(val axis: List<String>, val marker: List<String>)

@Composable
private fun rememberTrendLabels(
    trend: AnalyticsTrend,
    granularity: TrendGranularity,
    locale: Locale,
): TrendLabels {
    val weekOf = stringResource(R.string.analytics_trend_week_of)
    return remember(trend, granularity, locale, weekOf) {
        fun pattern(skeleton: String) =
            DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)

        val starts = trend.buckets.map(TrendBucket::startDate)
        val spansYears = starts.map(LocalDate::getYear).distinct().size > 1
        when (granularity) {
            TrendGranularity.DAY -> {
                val axis = pattern(if (starts.size <= 7) "EEE" else "MMMd")
                val marker = pattern(if (spansYears) "EEEMMMdyyyy" else "EEEMMMd")
                TrendLabels(starts.map { it.format(axis) }, starts.map { it.format(marker) })
            }
            TrendGranularity.WEEK -> {
                val format = pattern(if (spansYears) "MMMdyy" else "MMMd")
                TrendLabels(
                    axis = starts.map { it.format(format) },
                    marker = starts.map { String.format(locale, weekOf, it.format(format)) },
                )
            }
            TrendGranularity.MONTH -> {
                val axis = pattern(if (spansYears) "MMMyy" else "MMM")
                val marker = pattern("MMMMyyyy")
                TrendLabels(starts.map { it.format(axis) }, starts.map { it.format(marker) })
            }
        }
    }
}

@Composable
private fun TrendAverageCard(
    buckets: List<TrendBucket>,
    labels: TrendLabels,
    modifier: Modifier = Modifier,
) {
    val modelProducer = remember { CartesianChartModelProducer() }
    val values = remember(buckets) { buckets.map(TrendBucket::averageMgPerDay) }
    LaunchedEffect(values) {
        modelProducer.runTransaction { lineSeries { series(values) } }
    }

    val lineColor = MaterialTheme.colorScheme.primary
    val showPoints = buckets.size <= MaxBucketsWithPoints
    val lineProvider = remember(lineColor, showPoints) {
        LineCartesianLayer.LineProvider.series(
            LineCartesianLayer.Line(
                fill = LineCartesianLayer.LineFill.single(Fill(lineColor)),
                stroke = LineCartesianLayer.LineStroke.Continuous(thickness = 3.dp),
                areaFill = LineCartesianLayer.AreaFill.single(
                    Fill(Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.32f), Color.Transparent))),
                ),
                pointProvider = if (showPoints) {
                    LineCartesianLayer.PointProvider.single(
                        LineCartesianLayer.Point(ShapeComponent(Fill(lineColor), CircleShape), size = 8.dp),
                    )
                } else {
                    null
                },
            ),
        )
    }
    val layer = rememberLineCartesianLayer(
        lineProvider = lineProvider,
        rangeProvider = remember { CartesianLayerRangeProvider.fixed(minY = 0.0) },
    )

    TrendChartCard(
        title = stringResource(R.string.analytics_trend_average_title),
        supportingText = stringResource(R.string.analytics_trend_average_supporting),
        modifier = modifier,
    ) {
        TrendChart(layer = layer, modelProducer = modelProducer, labels = labels)
    }
}

@Composable
private fun TrendSourcesCard(
    trend: AnalyticsTrend,
    labels: TrendLabels,
    modifier: Modifier = Modifier,
) {
    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(trend) {
        if (trend.categoryKeys.isEmpty()) return@LaunchedEffect
        modelProducer.runTransaction {
            columnSeries {
                trend.categoryKeys.indices.forEach { index ->
                    series(trend.buckets.map { it.categoryAveragesMgPerDay[index] })
                }
            }
        }
    }

    // Each category keeps the color it has on the By source page.
    val colors = trend.categoryKeys.map { sourceColor(it) }
    val columns = remember(colors) {
        colors.map { color ->
            LineComponent(fill = Fill(color), thickness = 12.dp, shape = RoundedCornerShape(3.dp))
        }
    }
    val layer = rememberColumnCartesianLayer(
        columnProvider = remember(columns) { ColumnCartesianLayer.ColumnProvider.series(columns) },
        columnCollectionSpacing = 6.dp,
        mergeMode = { ColumnCartesianLayer.MergeMode.Stacked },
    )

    TrendChartCard(
        title = stringResource(R.string.analytics_trend_sources_title),
        supportingText = stringResource(R.string.analytics_trend_sources_supporting),
        modifier = modifier,
    ) {
        if (columns.isNotEmpty()) {
            TrendChart(layer = layer, modelProducer = modelProducer, labels = labels)
        }
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            trend.categoryKeys.forEachIndexed { index, key ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(colors[index])
                            .clearAndSetSemantics {},
                    )
                    Text(
                        text = chartLabelForCategoryKey(key),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The shared axes, tap marker and fit-to-width zoom of both trend charts. */
@Composable
private fun TrendChart(
    layer: CartesianLayer<*>,
    modelProducer: CartesianChartModelProducer,
    labels: TrendLabels,
) {
    val scheme = MaterialTheme.colorScheme
    val axisLabel = rememberTextComponent(
        style = MaterialTheme.typography.labelSmall.copy(color = scheme.onSurfaceVariant),
    )
    val amountFormatter = remember {
        CartesianValueFormatter { _, value, _ ->
            // A zero-width space keeps the baseline unlabelled without collapsing the axis.
            if (value.roundToInt() == 0) "​" else value.roundToInt().toString()
        }
    }
    val dateFormatter = remember(labels) {
        CartesianValueFormatter { _, value, _ -> labels.axis.getOrNull(value.roundToInt()) ?: "​" }
    }
    val labelSpacing = remember(labels) {
        ceil(labels.axis.size / TargetAxisLabels.toDouble()).toInt().coerceAtLeast(1)
    }

    val resources = LocalResources.current
    val markerLabel = rememberTextComponent(
        style = MaterialTheme.typography.labelLarge.copy(color = scheme.inverseOnSurface),
        padding = Insets(start = 12.dp, top = 6.dp, end = 12.dp, bottom = 6.dp),
        margins = Insets(bottom = 6.dp),
        background = remember(scheme.inverseSurface) {
            ShapeComponent(fill = Fill(scheme.inverseSurface), shape = CircleShape)
        },
    )
    val markerFormatter = remember(labels, resources) {
        DefaultCartesianMarker.ValueFormatter { _, targets ->
            val target = targets.firstOrNull() ?: return@ValueFormatter ""
            val mgPerDay = when (target) {
                is LineCartesianLayerMarkerTarget -> target.points.sumOf { it.entry.y }
                is ColumnCartesianLayerMarkerTarget -> target.columns.sumOf { it.entry.y }
                else -> return@ValueFormatter ""
            }
            resources.getString(
                R.string.analytics_trend_marker,
                labels.marker.getOrElse(target.x.roundToInt()) { "" },
                mgPerDay.roundToInt(),
            )
        }
    }

    val chart: CartesianChart = rememberCartesianChart(
        layer,
        startAxis = VerticalAxis.rememberStart(
            line = null,
            label = axisLabel,
            valueFormatter = amountFormatter,
            tick = null,
            guideline = rememberAxisGuidelineComponent(fill = Fill(scheme.outlineVariant)),
            itemPlacer = remember { VerticalAxis.ItemPlacer.count(count = { 4 }) },
        ),
        bottomAxis = HorizontalAxis.rememberBottom(
            line = rememberAxisLineComponent(fill = Fill(scheme.outlineVariant)),
            label = axisLabel,
            valueFormatter = dateFormatter,
            tick = null,
            guideline = null,
            itemPlacer = remember(labelSpacing) { HorizontalAxis.ItemPlacer.aligned(spacing = { labelSpacing }) },
        ),
        marker = rememberDefaultCartesianMarker(
            label = markerLabel,
            valueFormatter = markerFormatter,
            guideline = rememberAxisGuidelineComponent(fill = Fill(scheme.outline)),
        ),
        markerController = CartesianMarkerController.rememberToggleOnTap(),
    )

    // Scrolling off and zoomed to fit: the whole range is always in view, however many points.
    CartesianChartHost(
        chart = chart,
        modelProducer = modelProducer,
        scrollState = rememberVicoScrollState(scrollEnabled = false),
        zoomState = rememberVicoZoomState(
            zoomEnabled = false,
            initialZoom = Zoom.Content,
            minZoom = Zoom.Content,
            maxZoom = Zoom.Content,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .height(200.dp),
    )
}

@Composable
private fun TrendChartCard(
    title: String,
    supportingText: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = AnalyticsCardShape,
        colors = CardDefaults.cardColors(containerColor = CaffeineSurfaceDefaults.chartContainerColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMediumEmphasized)
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            content()
        }
    }
}

@Composable
private fun TrendNeedMoreCard(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = AnalyticsCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                contentDescription = null,
                modifier = Modifier.size(54.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.analytics_trend_need_more_title),
                style = MaterialTheme.typography.headlineSmallEmphasized,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.analytics_trend_need_more_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
