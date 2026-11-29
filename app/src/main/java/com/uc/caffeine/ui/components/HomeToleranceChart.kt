package com.uc.caffeine.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.uc.caffeine.R
import com.uc.caffeine.util.DailyCaffeineIntake
import com.uc.caffeine.util.IntakeAggregation
import com.uc.caffeine.util.buildIntakeSeries
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun ToleranceLegend(label: String, color: Color = MaterialTheme.colorScheme.tertiary) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.size(width = 24.dp, height = 12.dp)) {
            drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2),
                strokeWidth = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx())))
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A separate scale avoids suggesting the tolerance baseline (mg/day) is active caffeine (mg). */
@Composable
internal fun HomeToleranceChart(days: List<DailyCaffeineIntake>, modifier: Modifier = Modifier) {
    val points = remember(days) { buildIntakeSeries(days, IntakeAggregation.DAY) }
    if (points.isEmpty()) return
    val dates = remember(points) { points.map { it.startDate } }
    var selected by remember(dates) { mutableStateOf(points.lastIndex) }
    val point = points[selected]
    val numbers = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
    val haptics = rememberAppHaptics()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val plotHeight = (maxHeight - 130.dp).coerceIn(70.dp, 150.dp)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(point.startDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.analytics_intake_value, numbers.format(point.toleranceMgPerDay ?: 0.0)),
                        style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.tertiary)
                }
                IconButton(enabled = selected > 0, onClick = { haptics.toggle(); selected-- }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.analytics_intake_earlier))
                }
                IconButton(enabled = selected < points.lastIndex, onClick = { haptics.toggle(); selected++ }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, stringResource(R.string.analytics_intake_later))
                }
            }
            IntakePlot(points, selected, points.maxOf { it.toleranceMgPerDay ?: 0.0 }, IntakeAggregation.DAY,
                stacked = false, categories = emptyList(), colors = emptyList(),
                onSelect = { if (selected != it) haptics.toggle(); selected = it },
                description = stringResource(R.string.home_tolerance_chart_description),
                showIntake = false, showTolerance = true, plotHeight = plotHeight)
            ToleranceLegend(stringResource(R.string.home_tolerance_explanation))
        }
    }
}
