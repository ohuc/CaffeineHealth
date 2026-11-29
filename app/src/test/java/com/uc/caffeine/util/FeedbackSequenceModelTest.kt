package com.uc.caffeine.util

import com.uc.caffeine.data.UserSettings
import com.uc.caffeine.data.model.ConsumptionEntry
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class FeedbackSequenceModelTest {
    private val start = Instant.parse("2026-04-01T00:00:00Z").toEpochMilli()
    private val hour = 3_600_000L
    private val zone = ZoneId.of("UTC")

    @Test fun codecPreservesOldAndNewObservations() {
        val old = ExposureFeedback(start, -1)
        val new = ExposureFeedback(start + 24 * hour, 0, 0, 2, 1, 0,
            start + 16 * hour, 0, 45, effectObserved = false, legacy = false)
        assertEquals(old, ExposureFeedback.decode("$start:-1").single())
        assertEquals(listOf(old, new), ExposureFeedback.decode(ExposureFeedback.encode(listOf(old, new))))
        assertEquals(-1, ExposureFeedback.decode("$start:0:999").single().alertness)
    }

    @Test fun insufficientOrNeutralFeedbackDoesNotActivateLearning() {
        val net = FeedbackSequenceModel(zone)
        repeat(30) { i -> net.observe(ExposureFeedback(start + i * hour, 0, effectObserved = i < 7), 100.0, 50.0) }
        assertFalse(net.learned)
        assertEquals(0.0, net.correctionAt(start + 31 * hour), 0.0)
        val constant = FeedbackSequenceModel(zone)
        repeat(60) { i -> constant.observe(ExposureFeedback(start + i * hour, 0), 100.0, 50.0) }
        assertFalse(constant.learned)
    }

    @Test fun syntheticPredictableSequenceLearnsAndCorrectionDecays() {
        val net = FeedbackSequenceModel(zone)
        val duplicate = FeedbackSequenceModel(zone)
        repeat(160) { i ->
            val y = if (i % 2 == 0) -1 else 1
            val item = ExposureFeedback(start + i * 12 * hour, y, alertness = y + 1, legacy = false)
            val active = if (y < 0) 10.0 else 200.0
            net.observe(item, active, 60.0); duplicate.observe(item, active, 60.0)
        }
        val time = start + 159 * 12 * hour + 2 * hour
        assertTrue(net.learned)
        assertEquals(net.correctionAt(time), duplicate.correctionAt(time), 0.0)
        assertTrue(net.correctionAt(time) in -0.2..0.2)
        assertTrue(kotlin.math.abs(net.correctionAt(time)) > 0.001)
        assertTrue(kotlin.math.abs(net.correctionAt(time + 120L * 24 * hour)) < 0.001)
    }

    @Test fun sleepEvidenceRequiresBothExposureGroups() {
        val model = SleepFeedbackModel()
        repeat(3) { i ->
            val t = start + (i + 1) * 24 * hour
            model.observe(ExposureFeedback(t, 0, sleepStartMillis = t - 8 * hour, sleepQuality = 0), 80.0)
        }
        assertEquals(1.0, model.factorAt(start + 4 * 24 * hour), 0.0)
        repeat(3) { i ->
            val t = start + (i + 4) * 24 * hour
            model.observe(ExposureFeedback(t, 0, sleepStartMillis = t - 8 * hour, sleepQuality = 2), 1.0)
        }
        val end = start + 6 * 24 * hour
        assertEquals(1.0, model.factorAt(end), 0.0)
        val factor = model.factorAt(end + 4 * hour)
        assertTrue(factor in 0.5..0.999)
        assertTrue(ExposureFeedback.sleepReference(20.0, 1000.0, factor) < 20.0)
        assertTrue(model.factorAt(end + 120L * 24 * hour) > factor)
    }

    @Test fun referencesAgreeBetweenHomeCoachAnalyticsAndSettings() {
        val now = start + 9 * hour
        val settings = UserSettings(useSystemTimeZone = false, timeZoneId = "UTC", coachToleranceEnabled = true, sleepThresholdMg = 15)
        val entries = listOf(ConsumptionEntry(drinkName = "Coffee", caffeineMg = 100, emoji = "", startedAtMillis = start + 8 * hour))
        val home = ChartDataGenerator.generateChartData(entries, settings, now, includeTolerance = true)
        val review = ExposureReview.forecast(entries, settings, now, home.bedtimeMillis)
        val analytics = buildAnalyticsUiState(entries, emptyList(), settings, AnalyticsRange.TODAY, now, includeTolerance = true)
        assertEquals(home.thresholdLevel, AdaptiveSleepReference.at(entries, settings, home.bedtimeMillis, now), 1e-9)
        assertEquals(home.thresholdLevel, review.sleepReferenceMg, 1e-9)
        assertEquals(home.thresholdLevel, analytics.sleepThresholdMg, 1e-9)
        assertEquals(home.thresholdLevel, analytics.bedtimeDailyStats.values.single().referenceMg, 1e-9)
        assertEquals(home.thresholdLevel, AdaptiveSleepReference.at(entries, settings.copy(coachToleranceEnabled = false, sleepThresholdMg = 60), home.bedtimeMillis, now), 0.0)
        assertEquals(home.thresholdLevel, AdaptiveSleepReference.at(entries, settings.copy(sleepThresholdMg = 5), home.bedtimeMillis, now), 0.0)
    }

    @Test fun futureFeedbackCannotChangeForecast() {
        val now = start + 10 * hour
        val future = ExposureFeedback(now + hour, -1)
        val settings = UserSettings(useSystemTimeZone = false, timeZoneId = "UTC", coachToleranceEnabled = true, coachToleranceSeedMg = 200)
        val base = ChartDataGenerator.generateChartData(emptyList(), settings, now, includeTolerance = true)
        val changed = ChartDataGenerator.generateChartData(emptyList(), settings.copy(exposureFeedback = ExposureFeedback.encode(listOf(future))), now, includeTolerance = true)
        assertEquals(base.toleranceMg, changed.toleranceMg)
        assertEquals(base.adaptiveSleepMg, changed.adaptiveSleepMg)
    }
}
