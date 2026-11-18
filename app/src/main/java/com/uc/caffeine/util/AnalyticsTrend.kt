package com.uc.caffeine.util

import androidx.annotation.StringRes
import com.uc.caffeine.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** How the Analytics trend groups days on the time axis (#66). */
enum class TrendGranularity(@param:StringRes val labelRes: Int) {
    DAY(R.string.analytics_trend_step_day),
    WEEK(R.string.analytics_trend_step_week),
    MONTH(R.string.analytics_trend_step_month),
}

/** Caffeine logged on one calendar day, by category key ([OtherCategoryKey] for unknown drinks). */
data class TrendDay(
    val date: LocalDate,
    val mgByCategory: Map<String, Double>,
) {
    val totalMg: Double get() = mgByCategory.values.sum()
}

/** One point of the trend: a day, week or month, clipped to the analytics range. */
data class TrendBucket(
    val startDate: LocalDate,
    /** Last day of the bucket inside the range (a week can be cut short by the range). */
    val endDate: LocalDate,
    /** Average mg per calendar day in the bucket; days with nothing logged count as 0. */
    val averageMgPerDay: Double,
    /** The same average split by category, aligned with [AnalyticsTrend.categoryKeys]. */
    val categoryAveragesMgPerDay: List<Double>,
)

data class AnalyticsTrend(
    val buckets: List<TrendBucket>,
    /** Categories that appear anywhere in the trend, in the app's category order with Other last. */
    val categoryKeys: List<String>,
)

/**
 * Groups [days] (consecutive, oldest first) into [granularity] buckets and averages each one per
 * calendar day, so the day, week and month views of the same period agree with each other.
 */
fun buildAnalyticsTrend(
    days: List<TrendDay>,
    granularity: TrendGranularity,
    firstDayOfWeek: DayOfWeek,
): AnalyticsTrend {
    val categoryKeys = days.flatMap { it.mgByCategory.keys }
        .distinct()
        .sortedWith(compareBy({ trendCategorySortOrder(it) }, { it }))

    val buckets = days
        .groupBy { day -> bucketStart(day.date, granularity, firstDayOfWeek) }
        .map { (start, bucketDays) ->
            val dayCount = bucketDays.size.toDouble()
            TrendBucket(
                startDate = maxOf(start, bucketDays.first().date),
                endDate = bucketDays.last().date,
                averageMgPerDay = bucketDays.sumOf(TrendDay::totalMg) / dayCount,
                categoryAveragesMgPerDay = categoryKeys.map { key ->
                    bucketDays.sumOf { it.mgByCategory[key] ?: 0.0 } / dayCount
                },
            )
        }

    return AnalyticsTrend(buckets = buckets, categoryKeys = categoryKeys)
}

/** A step that keeps the chart to roughly a month of points at most. */
fun defaultTrendGranularity(dayCount: Int): TrendGranularity = when {
    dayCount <= 31 -> TrendGranularity.DAY
    dayCount <= 182 -> TrendGranularity.WEEK
    else -> TrendGranularity.MONTH
}

private fun bucketStart(
    date: LocalDate,
    granularity: TrendGranularity,
    firstDayOfWeek: DayOfWeek,
): LocalDate = when (granularity) {
    TrendGranularity.DAY -> date
    TrendGranularity.WEEK -> date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
    TrendGranularity.MONTH -> date.withDayOfMonth(1)
}

private fun trendCategorySortOrder(key: String): Int =
    if (key == OtherCategoryKey) Int.MAX_VALUE else CategoryUtils.getCategorySortOrder(key)
