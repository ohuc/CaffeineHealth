package com.uc.caffeine.ui.screens.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.uc.caffeine.R
import com.uc.caffeine.ui.components.AdaptiveConnectedButtonGroup
import com.uc.caffeine.ui.components.IntakePlot
import com.uc.caffeine.ui.components.ToleranceLegend
import com.uc.caffeine.ui.components.rememberAppHaptics
import com.uc.caffeine.util.AnalyticsUiState
import com.uc.caffeine.util.CategoryUtils
import com.uc.caffeine.util.IntakeAggregation
import com.uc.caffeine.util.IntakePoint
import com.uc.caffeine.util.OtherCategoryKey
import com.uc.caffeine.util.buildIntakeSeries
import com.uc.caffeine.util.intakePageForSelection
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AnalyticsIntakeChart(uiState: AnalyticsUiState) {
    var aggregation by rememberSaveable { mutableStateOf(IntakeAggregation.WEEK) }
    var stacked by rememberSaveable { mutableStateOf(false) }
    var showValues by rememberSaveable { mutableStateOf(false) }
    var showTolerance by rememberSaveable { mutableStateOf(true) }
    val haptics = rememberAppHaptics()
    val points = remember(uiState.dailyIntake, aggregation) {
        buildIntakeSeries(uiState.dailyIntake, aggregation)
    }
    // Keep selection when the ticker updates values, reset when the date range changes.
    val dateKeys = remember(points) { points.map { it.startDate to it.endDate } }
    var selectedIndex by remember(dateKeys, aggregation) { mutableStateOf(points.lastIndex) }
    val toleranceAvailable = points.any { it.toleranceMg != null }
    val toleranceVisible = toleranceAvailable && showTolerance
    val toleranceColor = MaterialTheme.colorScheme.tertiary
    val categories = uiState.sourceCategoryKeys
    val colors = categories.map { sourceColor(it) }
    val labels = categories.map {
        if (it == OtherCategoryKey) stringResource(R.string.analytics_intake_other)
        else CategoryUtils.getCategoryDisplayName(it)
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = AnalyticsCardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.analytics_intake_title), style = MaterialTheme.typography.titleLarge)
            AdaptiveConnectedButtonGroup(itemCount = 2) { index, shapes ->
                ToggleButton(checked = stacked == (index == 1), shapes = shapes,
                    onCheckedChange = { if (it) { haptics.toggle(); stacked = index == 1 } }) {
                    Text(stringResource(if (index == 0) R.string.analytics_intake_line else R.string.analytics_intake_sources))
                }
            }
            AdaptiveConnectedButtonGroup(itemCount = IntakeAggregation.entries.size) { index, shapes ->
                val option = IntakeAggregation.entries[index]
                ToggleButton(checked = aggregation == option, shapes = shapes,
                    onCheckedChange = { if (it) { haptics.toggle(); aggregation = option } }) {
                    Text(stringResource(when (option) {
                        IntakeAggregation.DAY -> R.string.analytics_intake_day
                        IntakeAggregation.WEEK -> R.string.analytics_intake_week
                        IntakeAggregation.MONTH -> R.string.analytics_intake_month
                    }))
                }
            }
            if (toleranceAvailable) {
                FilterChip(selected = showTolerance, onClick = { haptics.toggle(); showTolerance = !showTolerance },
                    label = { Text(stringResource(R.string.analytics_tolerance_show)) })
            }
            if (points.isEmpty()) {
                Text(stringResource(R.string.analytics_intake_empty), style = MaterialTheme.typography.bodyMedium)
            } else {
                val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                val numbers = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
                fun dateLabel(point: IntakePoint): String {
                    val start = point.startDate.format(dateFormat)
                    val end = point.endDate.format(dateFormat)
                    return if (start == end) start else "$start – $end"
                }
                val selected = points[selectedIndex]
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(dateLabel(selected), style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(stringResource(R.string.analytics_intake_value, numbers.format(selected.averageMg)),
                            style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.analytics_intake_unit), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (selected.loggedDays == 0) {
                            Text(stringResource(R.string.analytics_intake_no_logs), style = MaterialTheme.typography.bodySmall)
                        } else {
                            val calendarDays = ChronoUnit.DAYS.between(selected.startDate, selected.endDate).toInt() + 1
                            Text(stringResource(R.string.analytics_intake_logged_days, selected.loggedDays, calendarDays),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                // Keep the most recent page visible by default. Page size responds to screen width
                // and font scale; only visible buckets are drawn, even for long histories.
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                    val pageSize = ((maxWidth.value - 44f * fontScale) / (44f * fontScale))
                        .toInt().coerceIn(1, 12)
                    val page = intakePageForSelection(points.size, selectedIndex, pageSize)
                    val visible = points.subList(page.first, page.last + 1)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        IntakePlot(
                            points = visible,
                            selectedIndex = selectedIndex - page.first,
                            maxMg = points.maxOf { it.averageMg },
                            aggregation = aggregation,
                            stacked = stacked,
                            categories = categories,
                            colors = colors,
                            onSelect = { if (selectedIndex != page.first + it) haptics.toggle(); selectedIndex = page.first + it },
                            description = stringResource(R.string.analytics_intake_plot_description),
                            showTolerance = false,
                        )
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(enabled = page.first > 0, onClick = { selectedIndex = page.first - 1 }) {
                                Text(stringResource(R.string.analytics_intake_earlier))
                            }
                            Text(stringResource(R.string.analytics_intake_page, page.first + 1, page.last + 1, points.size),
                                style = MaterialTheme.typography.labelSmall)
                            TextButton(enabled = page.last < points.lastIndex, onClick = {
                                selectedIndex = minOf(points.lastIndex, page.last + pageSize)
                            }) {
                                Text(stringResource(R.string.analytics_intake_later))
                            }
                        }
                        if (stacked && categories.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                labels.forEachIndexed { index, label ->
                                    Row(verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Box(Modifier.size(10.dp).background(colors[index],
                                            shape = androidx.compose.foundation.shape.CircleShape))
                                        val value = numbers.format(selected.sourceAverageMg[categories[index]] ?: 0.0)
                                        Text("$label: $value", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                        if (toleranceAvailable) {
                            Text(stringResource(R.string.analytics_above_title), style = MaterialTheme.typography.titleMedium)
                            selected.aboveToleranceHours?.let { value ->
                                Text(stringResource(R.string.analytics_above_value, numbers.format(value)),
                                    style = MaterialTheme.typography.titleLarge, color = toleranceColor)
                            }
                            val maxHours = points.maxOf { it.aboveToleranceHours ?: 0.0 }
                            IntakePlot(points = visible, selectedIndex = selectedIndex - page.first,
                                maxMg = maxHours, aggregation = aggregation, stacked = false,
                                categories = emptyList(), colors = emptyList(),
                                onSelect = { if (selectedIndex != page.first + it) haptics.toggle(); selectedIndex = page.first + it },
                                description = stringResource(R.string.analytics_above_description),
                                valueOf = { it.aboveToleranceHours }, axisStep = if (maxHours <= 24.0) 6.0 else kotlin.math.ceil(maxHours / 4.0),
                                curveColor = toleranceColor, plotHeight = 150.dp)
                            Text(stringResource(R.string.analytics_above_explanation),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (toleranceVisible) {
                            // Daily intake (mg/day) and mean active mass (mg) are different quantities.
                            Text(stringResource(R.string.analytics_exposure_title), style = MaterialTheme.typography.titleMedium)
                            selected.meanActiveMg?.let { value ->
                                Text(stringResource(R.string.analytics_exposure_value, numbers.format(value)),
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            selected.toleranceMg?.let { value ->
                                ToleranceLegend(stringResource(R.string.analytics_tolerance_value, numbers.format(value)), toleranceColor)
                            }
                            IntakePlot(points = visible, selectedIndex = selectedIndex - page.first,
                                maxMg = points.maxOf { maxOf(it.meanActiveMg ?: 0.0, it.toleranceMg ?: 0.0) },
                                aggregation = aggregation, stacked = false, categories = emptyList(), colors = emptyList(),
                                onSelect = { if (selectedIndex != page.first + it) haptics.toggle(); selectedIndex = page.first + it },
                                description = stringResource(R.string.analytics_exposure_title),
                                valueOf = { it.meanActiveMg }, showTolerance = true, plotHeight = 150.dp)
                            ToleranceLegend(stringResource(R.string.analytics_tolerance_explanation), toleranceColor)
                        }
                        Text(stringResource(R.string.analytics_intake_explanation),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { showValues = !showValues }) {
                            Text(stringResource(if (showValues) R.string.analytics_intake_hide_values else R.string.analytics_intake_show_values))
                        }
                        if (showValues) {
                            visible.forEachIndexed { index, point ->
                                val active = page.first + index == selectedIndex
                                Row(Modifier.fillMaxWidth()
                                    .background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                        shape = MaterialTheme.shapes.small)
                                    .semantics { this.selected = active }
                                    .clickable { selectedIndex = page.first + index }
                                    .padding(horizontal = 12.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(dateLabel(point), modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodySmall)
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(stringResource(R.string.analytics_intake_value, numbers.format(point.averageMg)),
                                            style = MaterialTheme.typography.bodyMedium)
                                        point.aboveToleranceHours?.let { value ->
                                            Text(stringResource(R.string.analytics_above_value, numbers.format(value)),
                                                style = MaterialTheme.typography.labelSmall, color = toleranceColor)
                                        }
                                        if (toleranceVisible) point.toleranceMg?.let { value ->
                                            Text(stringResource(R.string.analytics_tolerance_value, numbers.format(value)),
                                                style = MaterialTheme.typography.labelSmall, color = toleranceColor)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
