package com.uc.caffeine.util

import com.uc.caffeine.data.UserSettings
import com.uc.caffeine.data.model.ConsumptionEntry
import com.uc.caffeine.data.model.DrinkPreset
import java.time.Instant
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyticsUtilsTest {

    @Test
    fun buildAnalyticsUiState_weekRangeHonorsLocalDayBoundaries() {
        val settings = UserSettings(timeZoneId = "America/Los_Angeles", useSystemTimeZone = false)
        val presets = listOf(testPreset(itemId = "coffee-1", category = "coffee"))
        val entries = listOf(
            testEntry(
                id = 1,
                startedAt = "2026-04-03T06:30:00Z",
                caffeineMg = 110,
                presetItemId = "coffee-1",
            ),
            testEntry(
                id = 2,
                startedAt = "2026-04-03T07:30:00Z",
                caffeineMg = 90,
                presetItemId = "coffee-1",
            ),
        )

        val uiState = buildAnalyticsUiState(
            entries = entries,
            presets = presets,
            settings = settings,
            selectedRange = AnalyticsRange.LAST_30_DAYS,
            nowMillis = Instant.parse("2026-04-09T20:00:00Z").toEpochMilli(),
            locale = Locale.US,
        )

        assertEquals(200, uiState.totalCaffeineMg)
        assertEquals(listOf("Coffee"), uiState.sourceAxisLabels)
        assertEquals(30, uiState.dailyIntake.size)
        val logged = uiState.dailyIntake.filter { it.sourceMg.isNotEmpty() }
        assertEquals(listOf("2026-04-02", "2026-04-03"), logged.map { it.date.toString() })
        assertEquals(listOf(110.0, 90.0), logged.map { it.sourceMg.getValue("coffee") })
    }

    @Test
    fun buildAnalyticsUiState_usesOtherBucketWhenPresetMappingIsMissing() {
        val uiState = buildAnalyticsUiState(
            entries = listOf(
                testEntry(
                    id = 1,
                    startedAt = "2026-04-08T10:00:00Z",
                    caffeineMg = 80,
                    presetItemId = "",
                ),
            ),
            presets = emptyList(),
            settings = UserSettings(timeZoneId = "UTC", useSystemTimeZone = false),
            selectedRange = AnalyticsRange.LAST_30_DAYS,
            nowMillis = Instant.parse("2026-04-09T12:00:00Z").toEpochMilli(),
            locale = Locale.US,
        )

        assertEquals("Other", uiState.topSourceLabel)
        assertEquals(listOf("Other"), uiState.sourceAxisLabels)
        assertEquals(listOf(OtherCategoryKey), uiState.sourceCategoryKeys)
        assertEquals(mapOf(OtherCategoryKey to 80.0), uiState.dailyIntake.single { it.sourceMg.isNotEmpty() }.sourceMg)
    }

    @Test
    fun buildAnalyticsUiState_preservesSingleCategorySeries() {
        val uiState = buildAnalyticsUiState(
            entries = listOf(
                testEntry(
                    id = 1,
                    startedAt = "2026-04-08T10:00:00Z",
                    caffeineMg = 95,
                    presetItemId = "coffee-1",
                ),
            ),
            presets = listOf(testPreset(itemId = "coffee-1", category = "coffee")),
            settings = UserSettings(timeZoneId = "UTC", useSystemTimeZone = false),
            selectedRange = AnalyticsRange.LAST_30_DAYS,
            nowMillis = Instant.parse("2026-04-09T12:00:00Z").toEpochMilli(),
            locale = Locale.US,
        )

        assertTrue(uiState.hasData)
        assertEquals(listOf("Coffee"), uiState.sourceAxisLabels)
        assertEquals(listOf("coffee"), uiState.sourceCategoryKeys)
        assertEquals(listOf(95.0), uiState.sourceValues)
    }

    @Test
    fun buildAnalyticsUiState_assignsConsumptionIntoTimeOfDayBuckets() {
        val presets = listOf(testPreset(itemId = "coffee-1", category = "coffee"))
        val entries = listOf(
            testEntry(id = 1, startedAt = "2026-04-09T01:00:00Z", caffeineMg = 25, presetItemId = "coffee-1"),
            testEntry(id = 2, startedAt = "2026-04-09T08:00:00Z", caffeineMg = 50, presetItemId = "coffee-1"),
            testEntry(id = 3, startedAt = "2026-04-09T13:00:00Z", caffeineMg = 75, presetItemId = "coffee-1"),
            testEntry(id = 4, startedAt = "2026-04-09T17:00:00Z", caffeineMg = 100, presetItemId = "coffee-1"),
        )

        val uiState = buildAnalyticsUiState(
            entries = entries,
            presets = presets,
            settings = UserSettings(timeZoneId = "UTC", useSystemTimeZone = false),
            selectedRange = AnalyticsRange.LAST_30_DAYS,
            nowMillis = Instant.parse("2026-04-09T22:00:00Z").toEpochMilli(),
            locale = Locale.US,
        )

        assertEquals(listOf(25.0, 50.0, 75.0, 100.0), uiState.timeOfDayValues)
    }

    @Test
    fun buildAnalyticsUiState_totalsConsumptionPerHourOfDay() {
        val presets = listOf(testPreset(itemId = "coffee-1", category = "coffee"))
        val entries = listOf(
            testEntry(id = 1, startedAt = "2026-04-08T08:10:00Z", caffeineMg = 60, presetItemId = "coffee-1"),
            testEntry(id = 2, startedAt = "2026-04-09T08:50:00Z", caffeineMg = 40, presetItemId = "coffee-1"),
            testEntry(id = 3, startedAt = "2026-04-09T23:30:00Z", caffeineMg = 30, presetItemId = "coffee-1"),
        )

        val uiState = buildAnalyticsUiState(
            entries = entries,
            presets = presets,
            settings = UserSettings(timeZoneId = "UTC", useSystemTimeZone = false),
            selectedRange = AnalyticsRange.LAST_30_DAYS,
            nowMillis = Instant.parse("2026-04-09T23:45:00Z").toEpochMilli(),
            locale = Locale.US,
        )

        assertEquals(24, uiState.timeOfDayHourlyValues.size)
        assertEquals(100.0, uiState.timeOfDayHourlyValues[8], 0.0)
        assertEquals(30.0, uiState.timeOfDayHourlyValues[23], 0.0)
        assertEquals(130.0, uiState.timeOfDayHourlyValues.sum(), 0.0)
        assertEquals(timeOfDayBucketIndexForHour(23), timeOfDayBucketIndexForHour(2))
    }

    @Test
    fun buildAnalyticsUiState_buildsExpectedBedtimeSeriesLengthsForEachRange() {
        val presets = listOf(testPreset(itemId = "coffee-1", category = "coffee"))
        val entries = listOf(
            testEntry(
                id = 1,
                startedAt = "2026-04-09T09:00:00Z",
                caffeineMg = 95,
                presetItemId = "coffee-1",
            ),
        )
        val nowMillis = Instant.parse("2026-04-09T12:00:00Z").toEpochMilli()
        val settings = UserSettings(timeZoneId = "UTC", useSystemTimeZone = false)

        val todayUiState = buildAnalyticsUiState(
            entries = entries,
            presets = presets,
            settings = settings,
            selectedRange = AnalyticsRange.TODAY,
            nowMillis = nowMillis,
            locale = Locale.US,
        )
        val last30UiState = buildAnalyticsUiState(
            entries = entries,
            presets = presets,
            settings = settings,
            selectedRange = AnalyticsRange.LAST_30_DAYS,
            nowMillis = nowMillis,
            locale = Locale.US,
        )
        val last90UiState = buildAnalyticsUiState(
            entries = entries,
            presets = presets,
            settings = settings,
            selectedRange = AnalyticsRange.LAST_90_DAYS,
            nowMillis = nowMillis,
            locale = Locale.US,
        )

        assertEquals(1, todayUiState.bedtimeValues.size)
        assertEquals(5, last30UiState.bedtimeValues.size)
        assertEquals(4, last90UiState.bedtimeValues.size)
    }

    @Test
    fun buildAnalyticsUiState_countsSafeNightsAgainstSleepThreshold() {
        val presets = listOf(testPreset(itemId = "energy-1", category = "energy_drink"))
        val uiState = buildAnalyticsUiState(
            entries = listOf(
                testEntry(
                    id = 1,
                    startedAt = "2026-04-08T22:30:00Z",
                    caffeineMg = 200,
                    presetItemId = "energy-1",
                    absorptionRate = 30,
                ),
            ),
            presets = presets,
            settings = UserSettings(
                selectedHalfLifeMinutes = 180,
                sleepThresholdMg = 60, // legacy field ignored
                sleepTimeHour = 23,
                sleepTimeMinute = 0,
                timeZoneId = "UTC", useSystemTimeZone = false,
            ),
            selectedRange = AnalyticsRange.LAST_30_DAYS,
            nowMillis = Instant.parse("2026-04-09T12:00:00Z").toEpochMilli(),
            locale = Locale.US,
        )

        assertEquals(29, uiState.safeNights)
        assertEquals(30, uiState.totalNights)
    }

    @Test
    fun buildAnalyticsUiState_returnsEmptyStateForZeroDataRange() {
        val uiState = buildAnalyticsUiState(
            entries = emptyList(),
            presets = emptyList(),
            settings = UserSettings(timeZoneId = "UTC", useSystemTimeZone = false),
            selectedRange = AnalyticsRange.LAST_30_DAYS,
            nowMillis = Instant.parse("2026-04-09T12:00:00Z").toEpochMilli(),
            locale = Locale.US,
        )

        assertFalse(uiState.hasData)
        assertEquals(0, uiState.totalCaffeineMg)
        assertTrue(uiState.sourceAxisLabels.isEmpty())
        assertTrue(uiState.bedtimeAxisLabels.isEmpty())
    }

    @Test
    fun buildAnalyticsUiState_averagePerDayIgnoresDaysWithNothingLogged() {
        // 3 entries over 2 distinct days inside a 30-day window → 300 mg / 2 days, not / 30.
        val uiState = buildAnalyticsUiState(
            entries = listOf(
                testEntry(id = 1, startedAt = "2026-04-02T08:00:00Z", caffeineMg = 100, presetItemId = "c"),
                testEntry(id = 2, startedAt = "2026-04-02T14:00:00Z", caffeineMg = 50, presetItemId = "c"),
                testEntry(id = 3, startedAt = "2026-04-08T09:00:00Z", caffeineMg = 150, presetItemId = "c"),
            ),
            presets = emptyList(),
            settings = UserSettings(timeZoneId = "UTC", useSystemTimeZone = false),
            selectedRange = AnalyticsRange.LAST_30_DAYS,
            nowMillis = Instant.parse("2026-04-09T12:00:00Z").toEpochMilli(),
            locale = Locale.US,
        )

        assertEquals(300, uiState.totalCaffeineMg)
        assertEquals(150, uiState.averageCaffeinePerDayMg)
    }

    @Test
    fun buildAnalyticsUiState_averagePerDayIsZeroWithoutEntries() {
        val uiState = buildAnalyticsUiState(
            entries = emptyList(),
            presets = emptyList(),
            settings = UserSettings(timeZoneId = "UTC", useSystemTimeZone = false),
            selectedRange = AnalyticsRange.LAST_90_DAYS,
            nowMillis = Instant.parse("2026-04-09T12:00:00Z").toEpochMilli(),
            locale = Locale.US,
        )

        assertEquals(0, uiState.averageCaffeinePerDayMg)
    }

    @Test
    fun toleranceUsesHistoryBeforeSelectedWindowAndRespectsAccess() {
        val entries = listOf(
            testEntry(1, "2026-04-01T10:00:00Z", 400, "coffee"),
            testEntry(2, "2026-04-09T08:00:00Z", 900, "coffee"),
        )
        val settings = UserSettings(timeZoneId = "UTC", useSystemTimeZone = false,
            coachToleranceEnabled = true, coachToleranceSeedMg = 100)
        val now = Instant.parse("2026-04-09T12:00:00Z").toEpochMilli()
        val zone = java.time.ZoneId.of("UTC")
        val date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val expected = CaffeineExposureTolerance.timeline(entries, zone, settings.effectiveHalfLifeMinutes, 100,
            date.atStartOfDay(zone).toInstant().toEpochMilli(), now).day(date, zone, now)!!
        val state = buildAnalyticsUiState(entries, emptyList(), settings, AnalyticsRange.TODAY, now, includeTolerance = true)
        assertEquals(expected.meanReferenceMg, state.dailyIntake.single().toleranceMg!!, 1e-10)
        assertEquals(expected.aboveHours, state.dailyIntake.single().aboveToleranceHours!!, 1e-10)
        assertEquals(expected.meanActiveMg, state.dailyIntake.single().meanActiveMg!!, 1e-10)
        val home = ChartDataGenerator.generateChartData(entries, settings, now, includeTolerance = true)
        assertEquals(expected.aboveHours, home.toleranceDays.getValue(date).aboveHours, 1e-9)
        assertEquals(home.dataPoints.size, home.toleranceMg.size)
        assertTrue(ChartDataGenerator.generateChartData(entries, settings, now).toleranceMg.isEmpty())
        assertEquals(900.0, state.dailyIntake.single().sourceMg.values.sum(), 0.0)
        assertEquals(null, buildAnalyticsUiState(entries, emptyList(), settings, AnalyticsRange.TODAY, now).dailyIntake.single().toleranceMg)
        assertEquals(null, buildAnalyticsUiState(entries, emptyList(), settings.copy(coachToleranceEnabled = false),
            AnalyticsRange.TODAY, now, includeTolerance = true).dailyIntake.single().toleranceMg)
    }

    @Test
    fun noLogsInRangeStillProducesZeroSeriesAndNoFutureChartDates() {
        val now = Instant.parse("2026-04-09T12:00:00Z").toEpochMilli()
        val state = buildAnalyticsUiState(emptyList(), emptyList(),
            UserSettings(timeZoneId = "UTC", useSystemTimeZone = false), AnalyticsRange.CUSTOM, now,
            customStartDate = java.time.LocalDate.parse("2026-04-07"),
            customEndDate = java.time.LocalDate.parse("2026-04-11"))
        assertFalse(state.hasData)
        assertEquals(3, state.dailyIntake.size)
        assertEquals(listOf(0.0, 0.0, 0.0), buildIntakeSeries(state.dailyIntake, IntakeAggregation.DAY).map { it.averageMg })
    }

    private fun testPreset(
        itemId: String,
        category: String,
    ): DrinkPreset {
        return DrinkPreset(
            itemId = itemId,
            name = itemId,
            category = category,
            defaultCaffeineMg = 95,
        )
    }

    private fun testEntry(
        id: Int,
        startedAt: String,
        caffeineMg: Int = 95,
        presetItemId: String,
        absorptionRate: Int = 45,
    ): ConsumptionEntry {
        return ConsumptionEntry(
            id = id,
            drinkName = "Drink $id",
            caffeineMg = caffeineMg,
            emoji = "\u2615",
            presetItemId = presetItemId,
            absorptionRate = absorptionRate,
            startedAtMillis = Instant.parse(startedAt).toEpochMilli(),
        )
    }
}
