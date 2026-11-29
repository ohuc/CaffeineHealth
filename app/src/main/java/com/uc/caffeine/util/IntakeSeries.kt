package com.uc.caffeine.util

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** An empty map represents an unlogged day, counted as zero for chart averages. */
data class DailyCaffeineIntake(
    val date: LocalDate,
    val sourceMg: Map<String, Double>,
    val toleranceMg: Double? = null,
    val aboveToleranceHours: Double? = null,
    val meanActiveMg: Double? = null,
)

internal enum class IntakeAggregation { DAY, WEEK, MONTH }

internal data class IntakePoint(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val loggedDays: Int,
    val sourceAverageMg: Map<String, Double>,
    val toleranceMg: Double? = null,
    val aboveToleranceHours: Double? = null,
    val meanActiveMg: Double? = null,
) {
    val averageMg: Double get() = sourceAverageMg.values.sum()
}

/** Input contains every calendar day in the selected window, in chronological order. */
internal fun buildIntakeSeries(
    days: List<DailyCaffeineIntake>,
    aggregation: IntakeAggregation,
): List<IntakePoint> = days.groupBy { day ->
    when (aggregation) {
        IntakeAggregation.DAY -> day.date
        IntakeAggregation.WEEK -> day.date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        IntakeAggregation.MONTH -> day.date.withDayOfMonth(1)
    }
}.values.map { bucket ->
    val loggedDays = bucket.count { it.sourceMg.isNotEmpty() }
    val totals = mutableMapOf<String, Double>()
    bucket.forEach { day ->
        day.sourceMg.forEach { (key, mg) -> totals[key] = (totals[key] ?: 0.0) + mg }
    }
    IntakePoint(
        startDate = bucket.first().date,
        endDate = bucket.last().date,
        loggedDays = loggedDays,
        sourceAverageMg = totals.mapValues { it.value / bucket.size },
        toleranceMg = bucket.mapNotNull { it.toleranceMg }.takeIf { it.isNotEmpty() }?.average(),
        aboveToleranceHours = bucket.mapNotNull { it.aboveToleranceHours }.takeIf { it.isNotEmpty() }?.average(),
        meanActiveMg = bucket.mapNotNull { it.meanActiveMg }.takeIf { it.isNotEmpty() }?.average(),
    )
}

/** End-aligned pages keep the latest dates together; selection always remains visible. */
internal fun intakePageForSelection(pointCount: Int, selectedIndex: Int, pageSize: Int): IntRange {
    require(pointCount > 0 && selectedIndex in 0 until pointCount && pageSize > 0)
    val end = pointCount - 1 - ((pointCount - 1 - selectedIndex) / pageSize) * pageSize
    return maxOf(0, end - pageSize + 1)..end
}

/** Integer axis labels and a scale that contains all plotted values, including tolerance. */
internal fun intakeAxisStep(maxMg: Double): Double {
    val target = (maxMg / 4.0).coerceAtLeast(5.0)
    val magnitude = Math.pow(10.0, kotlin.math.floor(kotlin.math.log10(target)))
    return listOf(1.0, 2.0, 2.5, 5.0, 10.0)
        .map { kotlin.math.ceil(it * magnitude) }
        .first { it >= target }
}
