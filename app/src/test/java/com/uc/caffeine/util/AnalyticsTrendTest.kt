package com.uc.caffeine.util

import com.uc.caffeine.data.UserSettings
import com.uc.caffeine.data.model.ConsumptionEntry
import com.uc.caffeine.data.model.DrinkPreset
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Time series in Analytics (#66): average mg per day over time, split by source. */
class AnalyticsTrendTest {

    private val utc = UserSettings(timeZoneId = "UTC", useSystemTimeZone = false)
    private val presets = listOf(
        DrinkPreset(itemId = "coffee-1", name = "Coffee", category = "coffee"),
        DrinkPreset(itemId = "tea-1", name = "Tea", category = "tea"),
        DrinkPreset(itemId = "energy-1", name = "Energy", category = "energy_drink"),
    )

    @Test
    fun uiState_trendDaysStartAtTheFirstLogAndKeepEmptyDaysAsZero() {
        val uiState = buildAnalyticsUiState(
            entries = listOf(
                entry(1, "2026-04-05T09:00:00Z", 100, "coffee-1"),
                entry(2, "2026-04-05T15:00:00Z", 40, "tea-1"),
                entry(3, "2026-04-07T09:00:00Z", 80, "coffee-1"),
            ),
            presets = presets,
            settings = utc,
            selectedRange = AnalyticsRange.LAST_7_DAYS,
            nowMillis = Instant.parse("2026-04-08T12:00:00Z").toEpochMilli(),
            locale = Locale.US,
        )

        // The 7-day window opens on April 2, but nothing was logged before April 5.
        assertEquals(
            listOf("2026-04-05", "2026-04-06", "2026-04-07", "2026-04-08").map(LocalDate::parse),
            uiState.trendDays.map(TrendDay::date),
        )
        assertEquals(mapOf("coffee" to 100.0, "tea" to 40.0), uiState.trendDays[0].mgByCategory)
        assertEquals(0.0, uiState.trendDays[1].totalMg, 0.0)
        assertEquals(80.0, uiState.trendDays[2].totalMg, 0.0)
    }

    @Test
    fun uiState_firstLogBeforeTheWindowKeepsTheWholeWindow() {
        val uiState = buildAnalyticsUiState(
            entries = listOf(
                entry(1, "2026-03-01T09:00:00Z", 100, "coffee-1"),
                entry(2, "2026-04-07T09:00:00Z", 80, "coffee-1"),
            ),
            presets = presets,
            settings = utc,
            selectedRange = AnalyticsRange.LAST_7_DAYS,
            nowMillis = Instant.parse("2026-04-08T12:00:00Z").toEpochMilli(),
            locale = Locale.US,
        )

        assertEquals(7, uiState.trendDays.size)
        assertEquals(LocalDate.parse("2026-04-02"), uiState.trendDays.first().date)
    }

    @Test
    fun uiState_noDataMeansNoTrend() {
        val uiState = buildAnalyticsUiState(
            entries = emptyList(),
            presets = presets,
            settings = utc,
            selectedRange = AnalyticsRange.LAST_7_DAYS,
            nowMillis = Instant.parse("2026-04-08T12:00:00Z").toEpochMilli(),
            locale = Locale.US,
        )

        assertTrue(uiState.trendDays.isEmpty())
    }

    @Test
    fun dailyTrend_hasOnePointPerDay() {
        val trend = buildAnalyticsTrend(
            days = listOf(
                day("2026-04-05", "coffee" to 100.0, "tea" to 40.0),
                day("2026-04-06"),
                day("2026-04-07", "coffee" to 80.0),
            ),
            granularity = TrendGranularity.DAY,
            firstDayOfWeek = DayOfWeek.MONDAY,
        )

        assertEquals(listOf(140.0, 0.0, 80.0), trend.buckets.map(TrendBucket::averageMgPerDay))
        assertEquals(LocalDate.parse("2026-04-06"), trend.buckets[1].startDate)
        assertEquals(LocalDate.parse("2026-04-06"), trend.buckets[1].endDate)
    }

    @Test
    fun weeklyTrend_averagesOverTheDaysOfEachWeekInsideTheRange() {
        // Wednesday April 1 to Tuesday April 7, weeks starting on Monday.
        val trend = buildAnalyticsTrend(
            days = listOf(
                day("2026-04-01", "coffee" to 100.0),
                day("2026-04-02"),
                day("2026-04-03", "coffee" to 200.0),
                day("2026-04-04"),
                day("2026-04-05", "tea" to 50.0),
                day("2026-04-06", "coffee" to 90.0),
                day("2026-04-07", "coffee" to 30.0),
            ),
            granularity = TrendGranularity.WEEK,
            firstDayOfWeek = DayOfWeek.MONDAY,
        )

        assertEquals(2, trend.buckets.size)
        assertEquals(LocalDate.parse("2026-04-01"), trend.buckets[0].startDate)
        assertEquals(LocalDate.parse("2026-04-05"), trend.buckets[0].endDate)
        assertEquals(350.0 / 5, trend.buckets[0].averageMgPerDay, 1e-9)
        assertEquals(LocalDate.parse("2026-04-06"), trend.buckets[1].startDate)
        assertEquals(60.0, trend.buckets[1].averageMgPerDay, 1e-9)
    }

    @Test
    fun weeklyTrend_followsTheLocaleWeekStart() {
        val days = listOf(day("2026-04-04", "coffee" to 10.0), day("2026-04-05", "coffee" to 20.0))

        // April 5, 2026 is a Sunday: it starts a new week in the US, but not in Europe.
        assertEquals(2, buildAnalyticsTrend(days, TrendGranularity.WEEK, DayOfWeek.SUNDAY).buckets.size)
        assertEquals(1, buildAnalyticsTrend(days, TrendGranularity.WEEK, DayOfWeek.MONDAY).buckets.size)
    }

    @Test
    fun monthlyTrend_groupsByCalendarMonth() {
        val trend = buildAnalyticsTrend(
            days = listOf(
                day("2026-10-30", "coffee" to 100.0),
                day("2026-10-31", "coffee" to 50.0),
                day("2026-11-01"),
                day("2026-11-02", "tea" to 40.0),
            ),
            granularity = TrendGranularity.MONTH,
            firstDayOfWeek = DayOfWeek.MONDAY,
        )

        assertEquals(listOf(75.0, 20.0), trend.buckets.map(TrendBucket::averageMgPerDay))
        assertEquals(LocalDate.parse("2026-11-01"), trend.buckets[1].startDate)
    }

    @Test
    fun sourceSplit_usesTheAppCategoryOrderAndAddsUpToTheAverage() {
        val trend = buildAnalyticsTrend(
            days = listOf(
                day("2026-04-01", OtherCategoryKey to 10.0, "tea" to 30.0, "coffee" to 100.0),
                day("2026-04-02", "energy_drink" to 160.0),
            ),
            granularity = TrendGranularity.WEEK,
            firstDayOfWeek = DayOfWeek.MONDAY,
        )

        assertEquals(listOf("coffee", "energy_drink", "tea", OtherCategoryKey), trend.categoryKeys)
        val bucket = trend.buckets.single()
        assertEquals(listOf(50.0, 80.0, 15.0, 5.0), bucket.categoryAveragesMgPerDay)
        assertEquals(bucket.averageMgPerDay, bucket.categoryAveragesMgPerDay.sum(), 1e-9)
    }

    @Test
    fun defaultStep_keepsTheChartReadable() {
        assertEquals(TrendGranularity.DAY, defaultTrendGranularity(dayCount = 7))
        assertEquals(TrendGranularity.DAY, defaultTrendGranularity(dayCount = 31))
        assertEquals(TrendGranularity.WEEK, defaultTrendGranularity(dayCount = 90))
        assertEquals(TrendGranularity.MONTH, defaultTrendGranularity(dayCount = 365))
    }

    private fun day(date: String, vararg mg: Pair<String, Double>) =
        TrendDay(date = LocalDate.parse(date), mgByCategory = mapOf(*mg))

    private fun entry(id: Int, startedAt: String, caffeineMg: Int, presetItemId: String) =
        ConsumptionEntry(
            id = id,
            drinkName = "Drink $id",
            caffeineMg = caffeineMg,
            emoji = "☕",
            presetItemId = presetItemId,
            startedAtMillis = Instant.parse(startedAt).toEpochMilli(),
        )
}
