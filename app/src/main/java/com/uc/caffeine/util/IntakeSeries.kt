package com.uc.caffeine.util

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** An empty map means no log exists for this day, not measured zero intake. */
data class DailyCaffeineIntake(
    val date: LocalDate,
    val sourceMg: Map<String, Double>,
)

internal enum class IntakeAggregation { DAY, WEEK, MONTH }

internal data class IntakePoint(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val loggedDays: Int,
    val sourceAverageMg: Map<String, Double>,
) {
    val averageMg: Double? get() = if (loggedDays == 0) null else sourceAverageMg.values.sum()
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
        sourceAverageMg = if (loggedDays == 0) emptyMap() else totals.mapValues { it.value / loggedDays },
    )
}
