package com.uc.caffeine.util

import com.uc.caffeine.data.UserSettings
import com.uc.caffeine.data.HormonalStatus
import com.uc.caffeine.data.model.ConsumptionEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class HalfLifeModelSelectionTest {
    private val start = Instant.parse("2026-04-01T00:00:00Z").toEpochMilli()
    private val hour = 3_600_000L
    @Test fun priorIgnoresManualLegacyFieldsAndInsufficientEvidence() {
        val settings = UserSettings(halfLifeMinutes = 720, sleepThresholdMg = 1, coachToleranceEnabled = true)
        assertEquals(300, HalfLifeModelSelection.resolve(settings, emptyList(), start).effectiveHalfLifeMinutes)
        assertEquals(AdaptiveSleepReference.initialMg(settings.bodyWeightKg), AdaptiveSleepReference.at(emptyList(), settings, start, start), 0.0)
    }
    @Test fun validationRejectsTuningWinnerWithoutTryingRunnerUp() {
        val scores = HalfLifeModelSelection.candidates.associateWith { HalfLifeModelSelection.Score(5.0, 5.0, 5.0) }.toMutableMap()
        scores[180] = HalfLifeModelSelection.Score(1.0, 5.0, 5.0)
        scores[240] = HalfLifeModelSelection.Score(2.0, 1.0, 5.0)
        assertEquals(300, HalfLifeModelSelection.choose(scores))
        scores[180] = HalfLifeModelSelection.Score(1.0, 1.0, 5.0)
        assertEquals(180, HalfLifeModelSelection.choose(scores))
        scores[180] = HalfLifeModelSelection.Score(1.0, 1.0, 0.0)
        assertEquals(300, HalfLifeModelSelection.choose(scores))
    }
    @Test fun specialContextDoesNotInferClearanceFromOrdinaryAdultGrid() {
        val settings = UserSettings(coachToleranceEnabled = true, hormonalStatus = HormonalStatus.PREGNANT_SECOND)
        val entry = ConsumptionEntry(drinkName = "Coffee", caffeineMg = 50, emoji = "", startedAtMillis = start)
        val observations = List(48) { ExposureFeedback(start + (it+1)*24*hour, if (it%2 == 0) 1 else -1, legacy = false) }
        assertEquals(300, HalfLifeModelSelection.select(settings, listOf(entry), observations))
    }
    @Test fun fullCandidateEvaluationRejectsUninformativeFeedback() {
        val settings = UserSettings(coachToleranceEnabled = true)
        val entries = List(25) { ConsumptionEntry(drinkName = "Coffee", caffeineMg = 50, emoji = "", startedAtMillis = start + it*24*hour) }
        val observations = List(25) { ExposureFeedback(start + it*24*hour + hour, 0, legacy = false) }
        assertEquals(300, HalfLifeModelSelection.select(settings, entries, observations))
    }
    @Test fun weightNormalizesEqualRelativeExposure() {
        val a = FeedbackSequenceModel(ZoneId.of("UTC"), 60.0)
        val b = FeedbackSequenceModel(ZoneId.of("UTC"), 120.0)
        repeat(40) { i ->
            val f = ExposureFeedback(start + i*24*hour, if (i%2 == 0) -1 else 1, legacy = false)
            assertEquals(a.observe(f, 80.0, 40.0), b.observe(f, 160.0, 80.0), 1e-12)
        }
        assertTrue(AdaptiveSleepReference.initialMg(50.0) < AdaptiveSleepReference.initialMg(70.0))
        assertEquals(AdaptiveSleepReference.initialMg(70.0), AdaptiveSleepReference.initialMg(100.0), 0.0)
    }
    @Test fun contextFieldsRoundTripAndLegacyDefaults() {
        val feedback = ExposureFeedback(start + 10*hour, 1, sleepStartMillis = start, sleepDurationMinutes = 420,
            recentAlcohol = 1, medicationChange = 0, sleepDurationFromHealthConnect = true, legacy = false)
        assertEquals(feedback, ExposureFeedback.decode(ExposureFeedback.encode(listOf(feedback))).single())
        val old = ExposureFeedback.decode("$start:1").single()
        assertEquals(-1, old.sleepDurationMinutes)
        assertEquals(-1, old.recentAlcohol)
    }
    @Test fun confoundedNightsDoNotTightenReference() {
        val model = SleepFeedbackModel()
        repeat(12) { i ->
            val time = start+(i+1)*24*hour
            model.observe(ExposureFeedback(time, 0, sleepStartMillis = time-8*hour,
                sleepQuality = if (i<6) 0 else 2, recentAlcohol = if (i<6) 1 else 0), if (i<6) 80.0 else 1.0)
        }
        assertEquals(1.0, model.factorAt(start+13*24*hour), 0.0)
    }
    @Test fun futureObservationsAreExcludedFromSelection() {
        val settings = UserSettings(coachToleranceEnabled = true, exposureFeedback = ExposureFeedback.encode(
            List(40) { ExposureFeedback(start+(it+1)*24*hour, if (it%2 == 0) 1 else -1, legacy = false) }))
        val entry = ConsumptionEntry(drinkName = "Coffee", caffeineMg = 50, emoji = "", startedAtMillis = start)
        assertEquals(300, HalfLifeModelSelection.resolve(settings, listOf(entry), start).effectiveHalfLifeMinutes)
    }
}
