package com.uc.caffeine.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.uc.caffeine.util.IntakeAggregation
import com.uc.caffeine.util.IntakePoint
import com.uc.caffeine.util.intakeAxisStep
import java.text.NumberFormat
import java.time.format.DateTimeFormatter

@Composable
internal fun IntakePlot(
    points: List<IntakePoint>,
    selectedIndex: Int,
    maxMg: Double,
    aggregation: IntakeAggregation,
    stacked: Boolean,
    categories: List<String>,
    colors: List<Color>,
    onSelect: (Int) -> Unit,
    description: String,
    showIntake: Boolean = true,
    showTolerance: Boolean = false,
    plotHeight: Dp = 192.dp,
    valueOf: (IntakePoint) -> Double? = { it.averageMg },
    axisStep: Double? = null,
    curveColor: Color? = null,
    scrollState: ScrollableState? = null,
    viewportSlots: Int = points.size,
    firstSlotOffset: Float = 0f,
    fixedAxisWidth: Dp? = null,
    massDivisor: Double = 1.0,

) {
    // Same scale and slot geometry for both modes, including zero-log days.
    val tick = axisStep ?: intakeAxisStep(maxMg)
    val upper = tick * 4.0
    val lineColor = curveColor ?: MaterialTheme.colorScheme.primary
    val toleranceColor = MaterialTheme.colorScheme.tertiary
    val latestOnSelect by rememberUpdatedState(onSelect)
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val baselineColor = MaterialTheme.colorScheme.outline
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val textMeasurer = rememberTextMeasurer()
    val numberFormat = NumberFormat.getNumberInstance().apply { maximumFractionDigits = if (massDivisor == 1.0) 0 else 2 }
    val dateFormat = DateTimeFormatter.ofPattern(if (aggregation == IntakeAggregation.MONTH) "MMM yy" else "MMM d")
    val axisLabels = (0..4).map { textMeasurer.measure(numberFormat.format(tick * it / massDivisor), style = labelStyle) }
    val xLabels = points.map { point ->
        textMeasurer.measure(point.startDate.format(dateFormat), style = labelStyle)
    }
    val axisWidth = fixedAxisWidth ?: with(LocalDensity.current) {
        (axisLabels.maxOf { it.size.width }.toDp() + 8.dp)
    }
    val axisInset = with(LocalDensity.current) {
        axisLabels.maxOf { it.size.height }.toDp() / 2 + 4.dp
    }
    val chartHeight = plotHeight + axisInset * 2
    val labelHeight = with(LocalDensity.current) {
        xLabels.maxOf { it.size.height }.toDp() + 8.dp
    }
    Row(Modifier.fillMaxWidth().semantics { contentDescription = description }) {
        Canvas(Modifier.width(axisWidth).height(chartHeight + labelHeight)) {
            val top = axisInset.toPx()
            val bottom = chartHeight.toPx() - axisInset.toPx()
            axisLabels.forEachIndexed { index, label ->
                val y = bottom - (bottom - top) * index / 4f
                drawText(label, topLeft = Offset(size.width - label.size.width - 6.dp.toPx(), y - label.size.height / 2f))
            }
        }
        Canvas(Modifier.weight(1f).height(chartHeight + labelHeight).clipToBounds()
            .then(if (scrollState != null) Modifier.scrollable(scrollState, Orientation.Horizontal) else Modifier)
            .pointerInput(points, viewportSlots, firstSlotOffset) {
                detectTapGestures { position ->
                    if (size.width > 0) {
                        latestOnSelect((position.x / size.width * viewportSlots + firstSlotOffset).toInt().coerceIn(points.indices))
                    }
                }
            }) {
            val top = axisInset.toPx()
            val bottom = chartHeight.toPx() - axisInset.toPx()
            val slot = size.width / viewportSlots.coerceAtLeast(1)
            fun x(index: Int) = (index + 0.5f - firstSlotOffset) * slot
            fun y(mg: Double): Float = bottom - (bottom - top) * (mg / upper).toFloat()
            val selectedX = x(selectedIndex)
            val selectionDash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
            drawLine(baselineColor.copy(alpha = 0.6f), Offset(selectedX, top), Offset(selectedX, bottom),
                strokeWidth = 1.dp.toPx(), pathEffect = selectionDash)
            for (i in 0..4) {
                drawLine(if (i == 0) baselineColor else gridColor,
                    Offset(0f, y(tick * i)), Offset(size.width, y(tick * i)),
                    strokeWidth = if (i == 0) 1.dp.toPx() else 0.5.dp.toPx())
            }
            if (showIntake && !stacked && points.size > 1) {
                // Match Home's fading area fill; linear interpolation avoids inventing overshoot.
                val area = Path()
                var last: Int? = null
                points.forEachIndexed { index, point ->
                    val value = valueOf(point)
                    if (value == null) {
                        last?.let { area.lineTo(x(it), bottom); area.close() }
                        last = null
                    } else {
                        if (last == null) area.moveTo(x(index), bottom)
                        area.lineTo(x(index), y(value))
                        last = index
                    }
                }
                last?.let { area.lineTo(x(it), bottom); area.close() }
                drawPath(area, Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.40f), Color.Transparent),
                    startY = top, endY = bottom))
            }
            var previous: Offset? = null
            if (showIntake) points.forEachIndexed { index, point ->
                val centerX = x(index)
                val value = valueOf(point)
                if (value == null) { previous = null; return@forEachIndexed }
                if (stacked) {
                    var sum = 0.0
                    val barWidth = minOf(slot * 0.64f, 40.dp.toPx())
                    categories.forEachIndexed { categoryIndex, key ->
                        val mg = point.sourceAverageMg[key] ?: 0.0
                        if (mg > 0) {
                            drawRect(colors[categoryIndex], Offset(centerX - barWidth / 2, y(sum + mg)),
                                Size(barWidth, y(sum) - y(sum + mg)))
                        }
                        sum += mg
                    }
                    if (value == 0.0) drawLine(baselineColor, Offset(centerX - barWidth / 2, bottom),
                        Offset(centerX + barWidth / 2, bottom), 2.dp.toPx(), cap = StrokeCap.Round)
                } else {
                    val position = Offset(centerX, y(value))
                    previous?.let { drawLine(lineColor, it, position, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round) }
                    if (index == selectedIndex) {
                        drawCircle(lineColor.copy(alpha = 0.20f), radius = 8.dp.toPx(), center = position)
                    }
                    drawCircle(lineColor, radius = if (index == selectedIndex) 4.5.dp.toPx() else 2.5.dp.toPx(), center = position)
                    previous = position
                }
            }
            if (showTolerance) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                var last: Offset? = null
                points.forEachIndexed { index, point ->
                    val value = point.toleranceMg
                    if (value == null) {
                        last = null // never connect across an unavailable estimate
                    } else {
                        val position = Offset(x(index), y(value))
                        last?.let { drawLine(toleranceColor, it, position, strokeWidth = 2.dp.toPx(), pathEffect = dash) }
                        if (index == selectedIndex || last == null && (points.getOrNull(index + 1)?.toleranceMg == null)) {
                            drawCircle(toleranceColor, radius = 4.dp.toPx(), center = position)
                        }
                        last = position
                    }
                }
            }
            // Avoid overlapping labels at large accessibility font scales or narrow widths.
            var lastLabelRight = -1f
            points.indices.forEach { index ->
                if (x(index) < 0f || x(index) > size.width) return@forEach
                val label = xLabels[index]
                val left = (x(index) - label.size.width / 2f).coerceIn(0f, (size.width - label.size.width).coerceAtLeast(0f))
                val lastLabel = xLabels.last()
                val lastLeft = (x(points.lastIndex) - lastLabel.size.width / 2f)
                    .coerceIn(0f, (size.width - lastLabel.size.width).coerceAtLeast(0f))
                val fitsBeforeLast = index == points.lastIndex || left + label.size.width + 3.dp.toPx() < lastLeft
                if (index == 0 || (left > lastLabelRight + 3.dp.toPx() && fitsBeforeLast)) {
                    drawText(label, topLeft = Offset(left, chartHeight.toPx()))
                    lastLabelRight = left + label.size.width
                }
            }
        }
    }
}
