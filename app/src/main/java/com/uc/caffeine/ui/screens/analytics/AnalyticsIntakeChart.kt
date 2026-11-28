package com.uc.caffeine.ui.screens.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.uc.caffeine.R
import com.uc.caffeine.util.AnalyticsUiState
import com.uc.caffeine.util.CategoryUtils
import com.uc.caffeine.util.IntakeAggregation
import com.uc.caffeine.util.IntakePoint
import com.uc.caffeine.util.OtherCategoryKey
import com.uc.caffeine.util.buildIntakeSeries
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.ceil

@Composable
internal fun AnalyticsIntakeChart(uiState: AnalyticsUiState) {
    var aggregation by rememberSaveable { mutableStateOf(IntakeAggregation.WEEK) }
    var stacked by rememberSaveable { mutableStateOf(false) }
    var showValues by rememberSaveable { mutableStateOf(false) }
    val points = remember(uiState.dailyIntake, aggregation) {
        buildIntakeSeries(uiState.dailyIntake, aggregation)
    }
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
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.analytics_intake_title), style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !stacked, onClick = { stacked = false }, label = {
                    Text(stringResource(R.string.analytics_intake_line))
                })
                FilterChip(selected = stacked, onClick = { stacked = true }, label = {
                    Text(stringResource(R.string.analytics_intake_sources))
                })
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntakeAggregation.entries.forEach { option ->
                    FilterChip(selected = aggregation == option, onClick = { aggregation = option }, label = {
                        Text(stringResource(when (option) {
                            IntakeAggregation.DAY -> R.string.analytics_intake_day
                            IntakeAggregation.WEEK -> R.string.analytics_intake_week
                            IntakeAggregation.MONTH -> R.string.analytics_intake_month
                        }))
                    })
                }
            }
            Text(stringResource(R.string.analytics_intake_unit), style = MaterialTheme.typography.labelMedium)
            if (points.isNotEmpty()) {
                IntakePlot(points, aggregation, stacked, categories, colors)
            }
            if (stacked) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    labels.forEachIndexed { index, label ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(12.dp).background(colors[index]))
                            Text(label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            Text(stringResource(R.string.analytics_intake_explanation), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { showValues = !showValues }) {
                Text(stringResource(if (showValues) R.string.analytics_intake_hide_values else R.string.analytics_intake_show_values))
            }
            if (showValues) {
                val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                val numbers = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
                points.forEach { point ->
                    val start = point.startDate.format(dateFormat)
                    val end = point.endDate.format(dateFormat)
                    val date = if (start == end) start else "$start – $end"
                    val total = point.averageMg
                    val value = if (total == null) stringResource(R.string.analytics_intake_no_logs) else numbers.format(total)
                    Text("$date: $value", style = MaterialTheme.typography.bodyMedium)
                    if (stacked && total != null) {
                        Text(categories.mapIndexed { index, key ->
                            "${labels[index]}: ${numbers.format(point.sourceAverageMg[key] ?: 0.0)}"
                        }.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun IntakePlot(
    points: List<IntakePoint>,
    aggregation: IntakeAggregation,
    stacked: Boolean,
    categories: List<String>,
    colors: List<Color>,
) {
    // Same scale and slot geometry for both chart modes. Missing points break the line.
    val maxMg = (points.mapNotNull { it.averageMg }.maxOrNull() ?: 0.0).coerceAtLeast(0.0)
    val tick = (ceil(maxMg / 4.0 / 25.0) * 25.0).coerceAtLeast(25.0)
    val upper = tick * 4.0
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val textMeasurer = rememberTextMeasurer()
    val numberFormat = NumberFormat.getIntegerInstance()
    val dateFormat = DateTimeFormatter.ofPattern(if (aggregation == IntakeAggregation.MONTH) "MMM yy" else "MMM d")
    val axisLabels = (0..4).map { textMeasurer.measure(numberFormat.format(tick * it), style = labelStyle) }
    val xLabels = points.map { point ->
        textMeasurer.measure(point.startDate.format(dateFormat), style = labelStyle)
    }
    val axisWidth = with(LocalDensity.current) {
        (axisLabels.maxOf { it.size.width }.toDp() + 8.dp)
    }
    val slotWidth = with(LocalDensity.current) {
        maxOf(44.dp, xLabels.maxOf { it.size.width }.toDp() + 12.dp)
    }
    val axisInset = with(LocalDensity.current) {
        axisLabels.maxOf { it.size.height }.toDp() / 2 + 4.dp
    }
    val chartHeight = 208.dp + axisInset * 2
    val labelHeight = with(LocalDensity.current) {
        xLabels.maxOf { it.size.height }.toDp() + 8.dp
    }
    val scroll = rememberScrollState()
    Row(Modifier.fillMaxWidth()) {
        Canvas(Modifier.width(axisWidth).height(chartHeight + labelHeight)) {
            val top = axisInset.toPx()
            val bottom = chartHeight.toPx() - axisInset.toPx()
            axisLabels.forEachIndexed { index, label ->
                val y = bottom - (bottom - top) * index / 4f
                drawText(label, topLeft = Offset(size.width - label.size.width - 6.dp.toPx(), y - label.size.height / 2f))
            }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val plotWidth = maxOf(maxWidth, slotWidth * points.size)
            Box(Modifier.horizontalScroll(scroll)) {
                Canvas(Modifier.width(plotWidth).height(chartHeight + labelHeight)) {
                    val top = axisInset.toPx()
                    val bottom = chartHeight.toPx() - axisInset.toPx()
                    val slot = size.width / points.size
                    fun y(mg: Double): Float = bottom - (bottom - top) * (mg / upper).toFloat()
                    for (i in 0..4) {
                        drawLine(gridColor, Offset(0f, y(tick * i)), Offset(size.width, y(tick * i)), strokeWidth = 1.dp.toPx())
                    }
                    var previous: Offset? = null
                    points.forEachIndexed { index, point ->
                        val x = (index + 0.5f) * slot
                        val value = point.averageMg
                        if (value == null) {
                            previous = null
                        } else if (stacked) {
                            var sum = 0.0
                            val barWidth = minOf(slot * 0.7f, 40.dp.toPx())
                            categories.forEachIndexed { categoryIndex, key ->
                                val mg = point.sourceAverageMg[key] ?: 0.0
                                if (mg > 0) {
                                    drawRect(colors[categoryIndex], Offset(x - barWidth / 2, y(sum + mg)), Size(barWidth, y(sum) - y(sum + mg)))
                                }
                                sum += mg
                            }
                            if (value == 0.0) drawLine(lineColor, Offset(x - barWidth / 2, bottom), Offset(x + barWidth / 2, bottom), 2.dp.toPx())
                        } else {
                            val position = Offset(x, y(value))
                            previous?.let { drawLine(lineColor, it, position, strokeWidth = 2.dp.toPx()) }
                            drawCircle(lineColor, radius = 3.dp.toPx(), center = position)
                            previous = position
                        }
                        val label = xLabels[index]
                        drawText(label, topLeft = Offset(x - label.size.width / 2f, chartHeight.toPx()))
                    }
                }
            }
        }
    }
}
