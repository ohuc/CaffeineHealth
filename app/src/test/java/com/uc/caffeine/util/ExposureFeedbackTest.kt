package com.uc.caffeine.util

import com.uc.caffeine.data.UserSettings
import com.uc.caffeine.data.model.ConsumptionEntry
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExposureFeedbackTest {
    private val start = Instant.parse("2026-04-01T00:00:00Z").toEpochMilli()
    private val hour = 3_600_000L
    private val zone = ZoneId.of("UTC")

    @Test fun codecRejectsInvalidAndRoundTrips() {
        val input = listOf(ExposureFeedback(start, -1), ExposureFeedback(start + hour, 1))
        assertEquals(input, ExposureFeedback.decode(ExposureFeedback.encode(input)))
        assertEquals(input, ExposureFeedback.decode("bad;-1:1;0:0;${start}:9;" + ExposureFeedback.encode(input)))
        assertEquals(emptyList<ExposureFeedback>(), ExposureFeedback.decode(""))
    }

    @Test fun feedbackIsCausalBoundedAndDecays() {
        val weak = listOf(ExposureFeedback(start, -1))
        val strong = listOf(ExposureFeedback(start, 1))
        assertEquals(1.0, ExposureFeedback.multiplier(weak, start), 0.0)
        assertEquals(1.0, ExposureFeedback.multiplier(weak, start - 1), 0.0)
        assertTrue(ExposureFeedback.multiplier(weak, start + 2 * hour) > 1.0)
        assertTrue(ExposureFeedback.multiplier(strong, start + 2 * hour) < 1.0)
        val many = (0..100).map { ExposureFeedback(start + it * 1000, -1) }
        assertEquals(1.2, ExposureFeedback.multiplier(many, start + 6 * hour), 1e-12)
        assertTrue(ExposureFeedback.multiplier(weak, start + 100L * 24 * hour) < 1.001)
    }

    @Test fun offGridFeedbackDoesNotAlterEarlierSamples() {
        val event = start + 3 * 60_000L
        val baseline = CaffeineExposureTolerance.timeline(emptyList(), zone, 300, 240, start, start + hour)
        val revised = CaffeineExposureTolerance.timeline(emptyList(), zone, 300, 240, start, start + hour,
            listOf(ExposureFeedback(event, -1)))
        assertEquals(baseline.at(event - 1).referenceMg, revised.at(event - 1).referenceMg, 1e-9)
        assertTrue(revised.at(start + hour).referenceMg > baseline.at(start + hour).referenceMg)
        assertEquals(baseline.at(start + hour).activeMg, revised.at(start + hour).activeMg, 0.0)
    }

    @Test fun sleepReferenceNeverExceedsEitherCap() {
        assertEquals(60.0, ExposureFeedback.sleepReference(60.0, null), 0.0)
        assertEquals(10.0, ExposureFeedback.sleepReference(10.0, 1000.0), 0.0)
        assertEquals(ExposureFeedback.sleepAnchorMg, ExposureFeedback.sleepReference(60.0, 1000.0), 1e-9)
        assertEquals(ExposureFeedback.sleepReference(60.0, 0.0), ExposureFeedback.sleepReference(60.0, 20.0), 0.0)
        assertEquals(0.0, ExposureFeedback.sleepReference(0.0, 20.0), 0.0)
    }

    @Test fun optimisticBoundAndDailyCeilingDoNotRecommendDoses() {
        val settings = UserSettings(useSystemTimeZone = false, timeZoneId = "UTC", coachToleranceSeedMg = 300,
            coachDailyCeilingMg = 100)
        val entry = ConsumptionEntry(drinkName = "Coffee", caffeineMg = 100, emoji = "", startedAtMillis = start + 8 * hour)
        val future = entry.copy(startedAtMillis = start + 23 * hour, caffeineMg = 500)
        val now = start + 20 * hour
        val review = ExposureReview.forecast(listOf(entry, future), settings, now, start + 22 * hour)
        assertEquals(100L, review.loggedMg)
        assertTrue(review.ceilingReached)
        assertTrue(review.targetInfeasible)
        assertEquals(review.hoursAbove, review.optimisticHours, 1e-8)
        assertEquals(review, ExposureReview.forecast(listOf(entry), settings, now, start + 22 * hour))
    }

    @Test fun upperBoundGrowsWithHypotheticalBudget() {
        val model = CaffeineExposureTolerance.timeline(emptyList(), zone, 300, 200, start, start + 24 * hour)
        assertEquals(0.0, model.optimisticAboveHours(start, start + 24 * hour, 0.0), 0.0)
        assertEquals(24.0, model.optimisticAboveHours(start, start + 24 * hour, 400.0), 1e-9)
    }
    @Test fun chartAndCoachUseSameSleepReference() {
        val settings = UserSettings(useSystemTimeZone = false, timeZoneId = "UTC", coachToleranceSeedMg = 150,
            coachToleranceEnabled = true, exposureFeedback = ExposureFeedback.encode(listOf(ExposureFeedback(start + hour, 1))))
        val now = start + 10 * hour
        val entry = ConsumptionEntry(drinkName = "Coffee", caffeineMg = 100, emoji = "", startedAtMillis = start + 8 * hour)
        val chart = ChartDataGenerator.generateChartData(listOf(entry), settings, now, includeTolerance = true)
        val review = ExposureReview.forecast(listOf(entry), settings, now, chart.bedtimeMillis)
        assertEquals(chart.thresholdLevel, review.sleepReferenceMg, 1e-9)
        assertEquals(chart.dataPoints.size, chart.adaptiveSleepMg.size)
        assertTrue(chart.adaptiveSleepMg.all { it <= ExposureFeedback.sleepAnchorMg })
    }

}
