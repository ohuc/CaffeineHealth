package com.uc.caffeine.util

import com.uc.caffeine.data.model.ConsumptionEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.math.ln

class CaffeineExposureToleranceTest {
    private val zone = ZoneId.of("UTC")
    private fun ts(s: String) = Instant.parse(s).toEpochMilli()
    private fun entry(s: String, mg: Int = 200) = ConsumptionEntry(
        drinkName = "Coffee", caffeineMg = mg, emoji = "", startedAtMillis = ts(s), durationMinutes = 1,
    )

    @Test fun constantInputHasAnalyticSolution() {
        val week = 7L * 24 * 3600 * 1000
        assertEquals(100.0 * (1 - exp(-1.0)), CaffeineExposureTolerance.advance(0.0, 100.0, 100.0, week), 1e-9)
        assertEquals(100.0 * exp(-1.0), CaffeineExposureTolerance.advance(100.0, 0.0, 0.0, week), 1e-9)
        assertEquals(100.0 * exp(-1.0), CaffeineExposureTolerance.advance(0.0, 0.0, 100.0, week), 1e-9)
    }

    @Test fun crossingFractionCountsBothDirectionsAndTies() {
        assertEquals(0.25, CaffeineExposureTolerance.aboveFraction(1.0, -3.0), 1e-12)
        assertEquals(0.25, CaffeineExposureTolerance.aboveFraction(-3.0, 1.0), 1e-12)
        assertEquals(0.0, CaffeineExposureTolerance.aboveFraction(0.0, 0.0), 0.0)
        assertEquals(1.0, CaffeineExposureTolerance.aboveFraction(0.0, 1.0), 0.0)
    }

    @Test fun noHistoryUsesSeedInMassUnitsAndNoExposure() {
        val from = ts("2026-04-01T00:00:00Z")
        val now = ts("2026-04-01T12:00:00Z")
        val model = CaffeineExposureTolerance.timeline(emptyList(), zone, 300, 240, from, now)
        val expected = 240.0 * 300 / (1440 * ln(2.0))
        val daily = model.day(LocalDate.parse("2026-04-01"), zone, now)!!
        assertEquals(expected, daily.meanReferenceMg, 1e-9)
        assertEquals(0.0, daily.aboveHours, 0.0)
        assertEquals(12.0, daily.atOrBelowHours, 1e-9)
    }

    @Test fun futureLogsCannotChangePastAndOvernightExposureCounts() {
        val from = ts("2026-04-01T00:00:00Z")
        val now = ts("2026-04-02T06:00:00Z")
        val log = entry("2026-04-01T23:00:00Z")
        val model = CaffeineExposureTolerance.timeline(listOf(log), zone, 300, 100, from, now)
        val day = LocalDate.parse("2026-04-02")
        val daily = model.day(day, zone, now)!!
        assertTrue(daily.aboveHours > 0.0)
        assertTrue(daily.meanActiveMg > 0.0)
        assertEquals(6.0, daily.aboveHours + daily.atOrBelowHours, 1e-9)
        val withFuture = CaffeineExposureTolerance.timeline(listOf(log, entry("2026-04-02T18:00:00Z", 900)), zone, 300, 100, from, now)
        assertEquals(daily, withFuture.day(day, zone, now))
    }

    @Test fun nonGridFutureDoseDoesNotLeakBackwards() {
        val start = ts("2026-04-01T00:00:00Z")
        val now = ts("2026-04-01T00:02:00Z")
        val future = entry("2026-04-01T00:03:00Z", 200)
        val model = CaffeineExposureTolerance.timeline(listOf(future), zone, 300, 0, start, now)
        val day = model.day(LocalDate.parse("2026-04-01"), zone, now)!!
        assertEquals(0.0, model.at(now).activeMg, 0.0)
        assertEquals(0.0, day.aboveHours, 0.0)
        assertEquals(0.0, day.meanReferenceMg, 0.0)
    }

    @Test fun localDayLengthHandlesDstAndMidnight() {
        val local = ZoneId.of("Europe/Rome")
        for ((date, hours) in listOf("2026-03-29" to 23.0, "2026-10-25" to 25.0)) {
            val day = LocalDate.parse(date)
            val start = day.atStartOfDay(local).toInstant().toEpochMilli()
            val end = day.plusDays(1).atStartOfDay(local).toInstant().toEpochMilli()
            val model = CaffeineExposureTolerance.timeline(emptyList(), local, 300, 0, start, end)
            val daily = model.day(day, local, end)!!
            assertEquals(hours, daily.atOrBelowHours, 1e-9)
            assertEquals(0.0, daily.aboveHours, 0.0)
            assertEquals(0.0, model.day(day, local, start)!!.atOrBelowHours, 0.0)
            assertEquals(null, model.day(day.plusDays(1), local, start))
        }
    }

    @Test fun afterLoggingStartsBaselineDecaysDuringAbstinence() {
        val start = ts("2026-04-01T00:00:00Z")
        val end = ts("2026-04-08T00:00:00Z")
        val model = CaffeineExposureTolerance.timeline(listOf(entry("2026-04-01T00:00:00Z", 0)), zone, 300, 200, start, end)
        assertEquals(model.at(start).referenceMg * exp(-1.0), model.at(end).referenceMg, 1e-8)
    }
}
