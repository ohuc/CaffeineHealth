package com.uc.caffeine.util

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IntakeSeriesTest {
    private fun day(date: String, vararg sources: Pair<String, Double>) =
        DailyCaffeineIntake(LocalDate.parse(date), sources.toMap())

    @Test
    fun dailySeriesPreservesMissingDaysAndExplicitZero() {
        val points = buildIntakeSeries(listOf(
            day("2026-04-01", "coffee" to 150.0, "tea" to 30.0),
            day("2026-04-02"),
            day("2026-04-03", "tea" to 0.0),
        ), IntakeAggregation.DAY)
        assertEquals(3, points.size)
        assertEquals(180.0, points[0].averageMg!!, 1e-9)
        assertNull(points[1].averageMg)
        assertEquals(0.0, points[2].averageMg!!, 1e-9)
    }

    @Test
    fun weeklySeriesUsesCommonLoggedDayDenominatorAndMondayBoundary() {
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
        assertEquals(mapOf("coffee" to 90.0, "pill" to 30.0, "__other__" to 15.0), points[0].sourceAverageMg)
        assertEquals(135.0, points[0].averageMg!!, 1e-9)
        assertEquals(40.0, points[1].averageMg!!, 1e-9)
    }

    @Test
    fun monthlySeriesHandlesLeapDayAndYearBoundary() {
        val points = buildIntakeSeries(listOf(
            day("2027-12-31", "coffee" to 90.0),
            day("2028-01-01", "tea" to 20.0),
            day("2028-02-28", "coffee" to 100.0),
            day("2028-02-29", "coffee" to 101.0),
            day("2028-03-01"),
        ), IntakeAggregation.MONTH)
        assertEquals(4, points.size)
        assertEquals(100.5, points[2].averageMg!!, 1e-9)
        assertNull(points[3].averageMg)
        assertEquals(LocalDate.parse("2028-02-29"), points[2].endDate)
    }

    @Test
    fun emptyWindowHasNoPoints() {
        assertEquals(emptyList<IntakePoint>(), buildIntakeSeries(emptyList(), IntakeAggregation.DAY))
    }
}
