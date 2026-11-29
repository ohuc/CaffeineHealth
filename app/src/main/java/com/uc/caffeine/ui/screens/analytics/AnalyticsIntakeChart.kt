package com.uc.caffeine.ui.screens.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberScrollableState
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
import kotlin.math.floor
import kotlin.math.ceil
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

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
    var bucketsFromEnd by remember(dateKeys, aggregation) { mutableStateOf(0f) }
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
            Text(stringResource(R.string.analytics_intake_title), style = MaterialTheme.typography.titleMedium)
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
                val massNumbers = NumberFormat.getNumberInstance().apply { maximumFractionDigits = if (uiState.displayMgPerKg) 2 else 1 }
                fun mass(value: Double) = massNumbers.format(value / uiState.graphMassDivisor)
                val intakeLabel = if (uiState.displayMgPerKg) R.string.model_intake_mgkg else R.string.analytics_intake_value
                val activeLabel = if (uiState.displayMgPerKg) R.string.model_active_mgkg else R.string.analytics_exposure_value
                val toleranceLabel = if (uiState.displayMgPerKg) R.string.model_tolerance_mgkg else R.string.analytics_tolerance_value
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
                        Text(stringResource(intakeLabel, mass(selected.averageMg)),
                            style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)

                    }
                }

                // A shared virtual viewport drives all three plots. Only visible points are drawn.
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val density = LocalDensity.current
                    val fontScale = density.fontScale.coerceAtLeast(1f)
                    val axisWidth = (60f * fontScale).dp.coerceAtMost(maxWidth / 3)
                    val pageSize = ((maxWidth.value - axisWidth.value) / (48f * fontScale))
                        .toInt().coerceIn(1, 12).coerceAtMost(points.size)
                    val slotPx = with(density) { (maxWidth - axisWidth).toPx() / pageSize }.coerceAtLeast(1f)
                    val maxOffset = (points.size - pageSize).toFloat()
                    val offset = maxOffset - bucketsFromEnd.coerceIn(0f, maxOffset)
                    val first = floor(offset).toInt()
                    val last = (ceil(offset + pageSize).toInt() - 1).coerceIn(first, points.lastIndex)
                    val page = first..last
                    val visible = points.subList(first, last + 1)
                    val scrollState = rememberScrollableState { delta ->
                        val old = bucketsFromEnd.coerceIn(0f, maxOffset)
                        val next = (old + delta / slotPx).coerceIn(0f, maxOffset)
                        bucketsFromEnd = next
                        if (next != old) selectedIndex = floor(maxOffset - next + pageSize - 0.5f).toInt()
                            .coerceIn(0, points.lastIndex)
                        (next - old) * slotPx
                    }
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
                            showTolerance = false, scrollState = scrollState, viewportSlots = pageSize,
                            firstSlotOffset = offset - first, fixedAxisWidth = axisWidth, massDivisor = uiState.graphMassDivisor,
                        )
                        if (stacked && categories.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                labels.forEachIndexed { index, label ->
                                    Row(verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Box(Modifier.size(10.dp).background(colors[index],
                                            shape = androidx.compose.foundation.shape.CircleShape))
                                        val value = mass(selected.sourceAverageMg[categories[index]] ?: 0.0)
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
                                curveColor = toleranceColor, plotHeight = 150.dp, scrollState = scrollState,
                                viewportSlots = pageSize, firstSlotOffset = offset - first, fixedAxisWidth = axisWidth)
                        }
                        if (toleranceVisible) {
                            // Daily intake (mg/day) and mean active mass (mg) are different quantities.
                            Text(stringResource(R.string.analytics_exposure_title), style = MaterialTheme.typography.titleMedium)
                            selected.meanActiveMg?.let { value ->
                                Text(stringResource(activeLabel, mass(value)),
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            selected.toleranceMg?.let { value ->
                                ToleranceLegend(stringResource(toleranceLabel, mass(value)), toleranceColor)
                            }
                            IntakePlot(points = visible, selectedIndex = selectedIndex - page.first,
                                maxMg = points.maxOf { maxOf(it.meanActiveMg ?: 0.0, it.toleranceMg ?: 0.0) },
                                aggregation = aggregation, stacked = false, categories = emptyList(), colors = emptyList(),
                                onSelect = { if (selectedIndex != page.first + it) haptics.toggle(); selectedIndex = page.first + it },
                                description = stringResource(R.string.analytics_exposure_title),
                                valueOf = { it.meanActiveMg }, showTolerance = true, plotHeight = 150.dp, scrollState = scrollState,
                                viewportSlots = pageSize, firstSlotOffset = offset - first, fixedAxisWidth = axisWidth, massDivisor = uiState.graphMassDivisor)
                        }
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
                                        Text(stringResource(intakeLabel, mass(point.averageMg)),
                                            style = MaterialTheme.typography.bodyMedium)
                                        point.aboveToleranceHours?.let { value ->
                                            Text(stringResource(R.string.analytics_above_value, numbers.format(value)),
                                                style = MaterialTheme.typography.labelSmall, color = toleranceColor)
                                        }
                                        if (toleranceVisible) point.toleranceMg?.let { value ->
                                            Text(stringResource(toleranceLabel, mass(value)),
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
