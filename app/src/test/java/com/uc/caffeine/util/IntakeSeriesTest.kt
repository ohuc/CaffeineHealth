package com.uc.caffeine.util

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class IntakeSeriesTest {
    private fun day(date: String, vararg sources: Pair<String, Double>) =
        DailyCaffeineIntake(LocalDate.parse(date), sources.toMap())

    @Test
    fun dailySeriesCountsMissingDaysAsZero() {
        val points = buildIntakeSeries(listOf(
            day("2026-04-01", "coffee" to 150.0, "tea" to 30.0),
            day("2026-04-02"),
            day("2026-04-03", "tea" to 0.0),
        ), IntakeAggregation.DAY)
        assertEquals(3, points.size)
        assertEquals(180.0, points[0].averageMg, 1e-9)
        assertEquals(0.0, points[1].averageMg, 1e-9)
        assertEquals(0.0, points[2].averageMg, 1e-9)
    }

    @Test
    fun weeklySeriesUsesCalendarDayDenominatorAndMondayBoundary() {
        val points = buildIntakeSeries(listOf(
            day("2026-04-03", "coffee" to 120.0, "pill" to 60.0),
            day("2026-04-04", "coffee" to 60.0, "__other__" to 30.0),
            day("2026-04-05"),
            day("2026-04-06", "tea" to 40.0),
        ), IntakeAggregation.WEEK)
        assertEquals(2, points.size)
        assertEquals(LocalDate.parse("2026-04-03"), points[0].startDate)
        assertEquals(LocalDate.parse("2026-04-05"), points[0].endDate)
        assertEquals(2, points[0].loggedDays)
        assertEquals(mapOf("coffee" to 60.0, "pill" to 20.0, "__other__" to 10.0), points[0].sourceAverageMg)
        assertEquals(90.0, points[0].averageMg, 1e-9)
        assertEquals(40.0, points[1].averageMg, 1e-9)
    }

    @Test
    fun monthlySeriesHandlesLeapDayAndYearBoundary() {
        val logged = mapOf(
            LocalDate.parse("2027-12-31") to mapOf("coffee" to 90.0),
            LocalDate.parse("2028-01-01") to mapOf("tea" to 20.0),
            LocalDate.parse("2028-02-28") to mapOf("coffee" to 100.0),
            LocalDate.parse("2028-02-29") to mapOf("coffee" to 101.0),
        )
        val first = LocalDate.parse("2027-12-31")
        val last = LocalDate.parse("2028-03-01")
        val days = generateSequence(first) { date -> date.plusDays(1).takeUnless { it > last } }
            .map { DailyCaffeineIntake(it, logged[it].orEmpty()) }.toList()
        val points = buildIntakeSeries(days, IntakeAggregation.MONTH)
        assertEquals(4, points.size)
        assertEquals(201.0 / 29.0, points[2].averageMg, 1e-9)
        assertEquals(20.0 / 31.0, points[1].averageMg, 1e-9)
        assertEquals(0.0, points[3].averageMg, 1e-9)
        assertEquals(LocalDate.parse("2028-02-29"), points[2].endDate)
    }

    @Test
    fun emptyWeekAndPartialMonthIncludeZeroDays() {
        val first = LocalDate.parse("2026-04-06")
        val days = (0L..13L).map { offset ->
            DailyCaffeineIntake(first.plusDays(offset), if (offset == 7L) mapOf("coffee" to 140.0) else emptyMap())
        }
        val weeks = buildIntakeSeries(days, IntakeAggregation.WEEK)
        assertEquals(0.0, weeks[0].averageMg, 1e-9)
        assertEquals(20.0, weeks[1].averageMg, 1e-9)
        assertEquals(10.0, buildIntakeSeries(days, IntakeAggregation.MONTH).single().averageMg, 1e-9)
    }

    @Test
    fun pagesAreAlignedToLatestDateAndContainSelection() {
        assertEquals(7..11, intakePageForSelection(12, 11, 5))
        assertEquals(2..6, intakePageForSelection(12, 6, 5))
        assertEquals(0..1, intakePageForSelection(12, 0, 5))
        assertEquals(0..0, intakePageForSelection(1, 0, 5))
        for (index in 0 until 12) {
            check(index in intakePageForSelection(12, index, 5))
        }
    }

    @Test
    fun toleranceIsAveragedSeparatelyFromIntakeIncludingZeroLogDays() {
        val days = listOf(
            day("2026-04-06", "coffee" to 180.0).copy(toleranceMg = 100.0, aboveToleranceHours = 12.0, meanActiveMg = 90.0),
            day("2026-04-07").copy(toleranceMg = 120.0, aboveToleranceHours = 3.0, meanActiveMg = 60.0),
            day("2026-04-08").copy(toleranceMg = 80.0, aboveToleranceHours = 0.0, meanActiveMg = 30.0),
        )
        for (aggregation in listOf(IntakeAggregation.WEEK, IntakeAggregation.MONTH)) {
            val point = buildIntakeSeries(days, aggregation).single()
            assertEquals(60.0, point.averageMg, 1e-9)
            assertEquals(100.0, point.toleranceMg!!, 1e-9)
            assertEquals(5.0, point.aboveToleranceHours!!, 1e-9)
            assertEquals(60.0, point.meanActiveMg!!, 1e-9)
        }
        assertEquals(null, buildIntakeSeries(listOf(day("2026-04-07")), IntakeAggregation.DAY).single().toleranceMg)
    }

    @Test
    fun axisAlwaysContainsTheHighestValue() {
        for (value in listOf(0.0, 0.1, 5.0, 23.0, 100.0, 275.0, 999.0, 1500.0)) {
            val step = intakeAxisStep(value)
            check(step >= 5.0 && step * 4 >= value && step % 1.0 == 0.0)
        }
    }

    @Test
    fun emptyWindowHasNoPoints() {
        assertEquals(emptyList<IntakePoint>(), buildIntakeSeries(emptyList(), IntakeAggregation.DAY))
    }
}
