package com.uc.caffeine.util

import androidx.annotation.StringRes
import com.uc.caffeine.R
import com.uc.caffeine.data.UserSettings
import com.uc.caffeine.data.model.ConsumptionEntry
import com.uc.caffeine.data.model.DrinkPreset
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

enum class AnalyticsRange(@param:StringRes val labelRes: Int) {
    TODAY(R.string.analytics_range_today),
    YESTERDAY(R.string.analytics_range_yesterday),
    LAST_7_DAYS(R.string.analytics_range_7_days),
    LAST_30_DAYS(R.string.analytics_range_30_days),
    LAST_90_DAYS(R.string.analytics_range_90_days),
    CUSTOM(R.string.analytics_range_custom),
}

data class SourceItemEntry(
    val name: String,
    val emoji: String,
    val imageName: String,
    val totalCaffeineMg: Int,
    val count: Int,
)

data class AnalyticsUiState(
    val selectedRange: AnalyticsRange = AnalyticsRange.LAST_30_DAYS,
    val hasData: Boolean = false,
    val totalCaffeineMg: Int = 0,
    val averageCaffeinePerDayMg: Int = 0,
    val safeNights: Int = 0,
    val totalNights: Int = 0,
    val topSourceLabel: String = "No data yet",
    /** Category keys behind [sourceAxisLabels], so each category keeps its own color and icon. */
    val sourceCategoryKeys: List<String> = emptyList(),
    val sourceAxisLabels: List<String> = emptyList(),
    val sourceValues: List<Double> = emptyList(),
    val sourceItemEntries: List<SourceItemEntry> = emptyList(),
    val bedtimeAxisLabels: List<String> = emptyList(),
    val bedtimeValues: List<Double> = emptyList(),
    val timeOfDayAxisLabels: List<String> = TimeOfDayBucket.axisLabels,
    val timeOfDayValues: List<Double> = List(TimeOfDayBucket.entries.size) { 0.0 },
    /** Caffeine logged in each hour of the day, indexed 0..23 in the user's time zone. */
    val timeOfDayHourlyValues: List<Double> = List(HOURS_PER_DAY) { 0.0 },
    val sleepThresholdMg: Double = 0.0,
    val currentSleepStreak: Int = 0,
    val bedtimeDailyStats: Map<LocalDate, DailyBedtimeStat> = emptyMap(),
    val customStartDate: java.time.LocalDate? = null,
    val customEndDate: java.time.LocalDate? = null,
    /**
     * Each day of the range from the first day anything was ever logged, by category, for the
     * Trends page (#66). Days before the first log are left out so a new user's 90-day view
     * doesn't open with weeks of zeros; later empty days stay in as 0 mg.
     */
    val trendDays: List<TrendDay> = emptyList(),
)

internal const val OtherCategoryKey = "__other__"
private const val HOURS_PER_DAY = 24
private const val OtherCategoryLabel = "Other"

private data class AnalyticsWindow(
    val startDate: LocalDate,
    val endDate: LocalDate,
)

data class DailyBedtimeStat(
    val date: LocalDate,
    val caffeineMg: Double,
    val isSafe: Boolean,
)

private enum class TimeOfDayBucket(val label: String) {
    NIGHT("Night"),
    MORNING("Morning"),
    AFTERNOON("Afternoon"),
    EVENING("Evening"),
    ;

    companion object {
        val axisLabels: List<String> = entries.map(TimeOfDayBucket::label)

        fun fromHour(hour: Int): TimeOfDayBucket = when {
            hour in 5..11 -> MORNING
            hour in 12..14 -> AFTERNOON
            hour in 15..18 -> EVENING
            else -> NIGHT  // 0..4 and 19..23
        }
    }
}

/** Index into [AnalyticsUiState.timeOfDayValues] of the part of the day that [hour] falls in. */
fun timeOfDayBucketIndexForHour(hour: Int): Int = TimeOfDayBucket.fromHour(hour).ordinal

fun buildAnalyticsUiState(
    entries: List<ConsumptionEntry>,
    presets: List<DrinkPreset>,
    settings: UserSettings,
    selectedRange: AnalyticsRange,
    nowMillis: Long = System.currentTimeMillis(),
    locale: Locale = Locale.getDefault(),
    customStartDate: LocalDate? = null,
    customEndDate: LocalDate? = null,
    includeExtendedHistory: Boolean = true,
): AnalyticsUiState {
    val zoneId = settings.resolvedZoneId()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    val window = resolveAnalyticsWindow(range = selectedRange, today = today, customStartDate = customStartDate, customEndDate = customEndDate)
    val datesInWindow = datesInWindow(window.startDate, window.endDate)
    val entriesInRange = entries.filter { entry ->
        val localDate = Instant.ofEpochMilli(entry.startedAtMillis).atZone(zoneId).toLocalDate()
        !localDate.isBefore(window.startDate) && !localDate.isAfter(window.endDate)
    }
    val dailyBedtimeStats = datesInWindow.map { date ->
        buildDailyBedtimeStat(
            date = date,
            entries = entries,
            settings = settings,
        )
    }
    val allDatesWithEntries = (if (includeExtendedHistory) entries else entriesInRange)
        .map { entry -> Instant.ofEpochMilli(entry.startedAtMillis).atZone(zoneId).toLocalDate() }
        .toSortedSet()
    val allBedtimeDailyStats = allDatesWithEntries.associateWith { date ->
        buildDailyBedtimeStat(date = date, entries = entries, settings = settings)
    }
    val sourceTotals = buildSourceTotals(entriesInRange = entriesInRange, presets = presets)
    val sortedSourceTotals = sourceTotals.entries.sortedWith(
        compareBy<Map.Entry<String, Double>>(
            { categorySortOrder(it.key) },
            { displayLabelForCategoryKey(it.key) },
        ),
    )
    val sourceItemEntries = buildItemTotals(entriesInRange = entriesInRange)
    val bedtimeSeries = buildBedtimeSeries(
        selectedRange = selectedRange,
        dailyBedtimeStats = dailyBedtimeStats,
        locale = locale,
    )
    val totalCaffeineMg = entriesInRange.sumOf(ConsumptionEntry::caffeineMg)
    // Average over days that actually have a log entry — days with nothing logged would
    // otherwise drag the figure down (e.g. 3 coffees in a 30-day window ≠ "10 mg/day").
    val daysWithEntries = entriesInRange
        .map { entry -> Instant.ofEpochMilli(entry.startedAtMillis).atZone(zoneId).toLocalDate() }
        .distinct()
        .size
    val averageCaffeinePerDayMg = if (daysWithEntries > 0) {
        (totalCaffeineMg.toDouble() / daysWithEntries.toDouble()).roundToInt()
    } else {
        0
    }
    val hourlyValues = buildHourlyValues(entriesInRange = entriesInRange, zoneId = zoneId)
    val hasData = entriesInRange.isNotEmpty()
    val trendDays = if (hasData) {
        buildTrendDays(
            datesInWindow = datesInWindow,
            firstLoggedDate = entries.minOf { it.startedAtMillis }
                .let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() },
            entriesInRange = entriesInRange,
            presets = presets,
            zoneId = zoneId,
        )
    } else {
        emptyList()
    }

    return AnalyticsUiState(
        selectedRange = selectedRange,
        hasData = hasData,
        totalCaffeineMg = totalCaffeineMg,
        averageCaffeinePerDayMg = averageCaffeinePerDayMg,
        safeNights = dailyBedtimeStats.count(DailyBedtimeStat::isSafe),
        totalNights = dailyBedtimeStats.size,
        topSourceLabel = sortedSourceTotals
            .maxByOrNull { it.value }
            ?.let { displayLabelForCategoryKey(it.key) }
            ?: "No data yet",
        sourceCategoryKeys = if (hasData) sortedSourceTotals.map { it.key } else emptyList(),
        sourceAxisLabels = if (hasData) {
            sortedSourceTotals.map { entry ->
                chartLabelForCategoryKey(entry.key)
            }
        } else {
            emptyList()
        },
        sourceValues = if (hasData) {
            sortedSourceTotals.map(Map.Entry<String, Double>::value)
        } else {
            emptyList()
        },
        sourceItemEntries = if (hasData) sourceItemEntries else emptyList(),
        bedtimeAxisLabels = if (hasData) bedtimeSeries.first else emptyList(),
        bedtimeValues = if (hasData) bedtimeSeries.second else emptyList(),
        timeOfDayAxisLabels = TimeOfDayBucket.axisLabels,
        timeOfDayValues = bucketHourlyValues(hourlyValues),
        timeOfDayHourlyValues = hourlyValues,
        sleepThresholdMg = settings.sleepThresholdMg.toDouble(),
        currentSleepStreak = computeCurrentStreak(allBedtimeDailyStats, today),
        bedtimeDailyStats = allBedtimeDailyStats,
        customStartDate = customStartDate,
        customEndDate = customEndDate,
        trendDays = trendDays,
    )
}

private fun buildTrendDays(
    datesInWindow: List<LocalDate>,
    firstLoggedDate: LocalDate,
    entriesInRange: List<ConsumptionEntry>,
    presets: List<DrinkPreset>,
    zoneId: java.time.ZoneId,
): List<TrendDay> {
    val categoryOf = presetCategoryResolver(presets)
    val mgByDate = entriesInRange
        .groupBy { entry -> Instant.ofEpochMilli(entry.startedAtMillis).atZone(zoneId).toLocalDate() }
        .mapValues { (_, dayEntries) ->
            dayEntries.groupBy(categoryOf).mapValues { (_, group) -> group.sumOf { it.caffeineMg.toDouble() } }
        }
    return datesInWindow
        .filter { !it.isBefore(firstLoggedDate) }
        .map { date -> TrendDay(date = date, mgByCategory = mgByDate[date].orEmpty()) }
}

/** Maps an entry to its preset's normalized category key, or [OtherCategoryKey]. */
private fun presetCategoryResolver(presets: List<DrinkPreset>): (ConsumptionEntry) -> String {
    val presetByItemId = presets
        .filter { it.itemId.isNotBlank() }
        .associateBy(DrinkPreset::itemId)
    return { entry ->
        presetByItemId[entry.presetItemId]?.category?.let(::normalizeCategoryKey) ?: OtherCategoryKey
    }
}

private fun buildItemTotals(
    entriesInRange: List<ConsumptionEntry>,
): List<SourceItemEntry> {
    if (entriesInRange.isEmpty()) return emptyList()
    return entriesInRange
        .groupBy { it.drinkName }
        .map { (name, group) ->
            SourceItemEntry(
                name = name,
                emoji = group.first().emoji,
                imageName = group.first().imageName,
                totalCaffeineMg = group.sumOf { it.caffeineMg },
                count = group.size,
            )
        }
        .sortedByDescending { it.totalCaffeineMg }
}

private fun buildSourceTotals(
    entriesInRange: List<ConsumptionEntry>,
    presets: List<DrinkPreset>,
): Map<String, Double> {
    if (entriesInRange.isEmpty()) return emptyMap()

    return entriesInRange
        .groupBy(presetCategoryResolver(presets))
        .mapValues { (_, groupedEntries) ->
            groupedEntries.sumOf { it.caffeineMg.toDouble() }
        }
}

private fun buildHourlyValues(
    entriesInRange: List<ConsumptionEntry>,
    zoneId: java.time.ZoneId,
): List<Double> {
    val totals = DoubleArray(HOURS_PER_DAY)
    entriesInRange.forEach { entry ->
        val hour = Instant.ofEpochMilli(entry.startedAtMillis).atZone(zoneId).hour
        totals[hour] += entry.caffeineMg.toDouble()
    }
    return totals.toList()
}

private fun bucketHourlyValues(hourlyValues: List<Double>): List<Double> {
    val totals = DoubleArray(TimeOfDayBucket.entries.size)
    hourlyValues.forEachIndexed { hour, value ->
        totals[TimeOfDayBucket.fromHour(hour).ordinal] += value
    }
    return totals.toList()
}

private fun buildBedtimeSeries(
    selectedRange: AnalyticsRange,
    dailyBedtimeStats: List<DailyBedtimeStat>,
    locale: Locale,
): Pair<List<String>, List<Double>> {
    if (dailyBedtimeStats.isEmpty()) return emptyList<String>() to emptyList()

    val dayCount = dailyBedtimeStats.size
    return when {
        dayCount <= 2 -> {
            val formatter = DateTimeFormatter.ofPattern("EEE", locale)
            dailyBedtimeStats.map { it.date.format(formatter) } to
                dailyBedtimeStats.map(DailyBedtimeStat::caffeineMg)
        }
        dayCount <= 35 -> {
            if (dayCount <= 7) {
                val formatter = DateTimeFormatter.ofPattern("EEE", locale)
                dailyBedtimeStats.map { it.date.format(formatter) } to
                    dailyBedtimeStats.map(DailyBedtimeStat::caffeineMg)
            } else {
                val formatter = DateTimeFormatter.ofPattern("MMM d", locale)
                val chunks = dailyBedtimeStats.chunked(size = 7)
                chunks.map { bucket -> bucket.last().date.format(formatter) } to
                    chunks.map { bucket -> bucket.map(DailyBedtimeStat::caffeineMg).average() }
            }
        }
        else -> {
            val formatter = DateTimeFormatter.ofPattern("MMM", locale)
            val months = dailyBedtimeStats.groupBy { stat -> YearMonth.from(stat.date) }
                .toSortedMap()
            months.keys.map { month -> month.format(formatter) } to
                months.values.map { bucket -> bucket.map(DailyBedtimeStat::caffeineMg).average() }
        }
    }
}

private fun buildDailyBedtimeStat(
    date: LocalDate,
    entries: List<ConsumptionEntry>,
    settings: UserSettings,
): DailyBedtimeStat {
    val zoneId = settings.resolvedZoneId()
    val middayAnchorMillis = ZonedDateTime.of(date, LocalTime.NOON, zoneId)
        .toInstant()
        .toEpochMilli()
    val bedtimeMillis = calculateNextBedtimeMillis(
        currentTimeMillis = middayAnchorMillis,
        settings = settings,
    )
    val caffeineMg = CaffeineCalculator.calculateCurrentLevel(
        entries = entries,
        currentTimeMillis = bedtimeMillis,
        halfLifeMinutes = settings.effectiveHalfLifeMinutes,
    )

    return DailyBedtimeStat(
        date = date,
        caffeineMg = caffeineMg,
        isSafe = caffeineMg <= settings.sleepThresholdMg.toDouble(),
    )
}

private fun computeCurrentStreak(
    allBedtimeDailyStats: Map<LocalDate, DailyBedtimeStat>,
    today: LocalDate,
): Int {
    if (allBedtimeDailyStats.isEmpty()) return 0
    val earliestDate = allBedtimeDailyStats.keys.minOrNull() ?: return 0
    var streak = 0
    var date = today.minusDays(1)
    while (!date.isBefore(earliestDate)) {
        val isSafe = allBedtimeDailyStats[date]?.isSafe ?: true
        if (isSafe) {
            streak++
            date = date.minusDays(1)
        } else {
            break
        }
    }
    return streak
}

private fun resolveAnalyticsWindow(
    range: AnalyticsRange,
    today: LocalDate,
    customStartDate: LocalDate? = null,
    customEndDate: LocalDate? = null,
): AnalyticsWindow {
    return when (range) {
        AnalyticsRange.TODAY -> AnalyticsWindow(
            startDate = today,
            endDate = today,
        )
        AnalyticsRange.YESTERDAY -> AnalyticsWindow(
            startDate = today.minusDays(1),
            endDate = today.minusDays(1),
        )
        AnalyticsRange.LAST_7_DAYS -> AnalyticsWindow(
            startDate = today.minusDays(6),
            endDate = today,
        )
        AnalyticsRange.LAST_30_DAYS -> AnalyticsWindow(
            startDate = today.minusDays(29),
            endDate = today,
        )
        AnalyticsRange.LAST_90_DAYS -> AnalyticsWindow(
            startDate = today.minusDays(89),
            endDate = today,
        )
        AnalyticsRange.CUSTOM -> AnalyticsWindow(
            startDate = customStartDate ?: today.minusDays(29),
            endDate = customEndDate ?: today,
        )
    }
}

private fun datesInWindow(
    startDate: LocalDate,
    endDate: LocalDate,
): List<LocalDate> {
    return buildList {
        var date = startDate
        while (!date.isAfter(endDate)) {
            add(date)
            date = date.plusDays(1)
        }
    }
}

private fun normalizeCategoryKey(category: String): String {
    return CategoryUtils.normalizeCategoryKey(category) ?: OtherCategoryKey
}

private fun categorySortOrder(categoryKey: String): Int {
    return if (categoryKey == OtherCategoryKey) {
        Int.MAX_VALUE
    } else {
        CategoryUtils.getCategorySortOrder(categoryKey)
    }
}

private fun displayLabelForCategoryKey(categoryKey: String): String {
    return if (categoryKey == OtherCategoryKey) {
        OtherCategoryLabel
    } else {
        CategoryUtils.getCategoryDisplayName(categoryKey)
    }
}

internal fun chartLabelForCategoryKey(categoryKey: String): String {
    return CategoryUtils.getCategoryButtonLabel(displayLabelForCategoryKey(categoryKey))
}
