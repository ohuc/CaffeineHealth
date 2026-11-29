package com.uc.caffeine.util

import com.uc.caffeine.data.UserSettings
import com.uc.caffeine.data.model.ConsumptionEntry
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainedModelArchiveTest {
    private val start = Instant.parse("2026-04-01T00:00:00Z").toEpochMilli()
    private val hour = 3_600_000L
    @Test fun repeatedResponsesAndLongHistoriesArePreserved() {
        val first = ExposureFeedback(start, -1, legacy = false)
        val repeated = ExposureFeedback.append(listOf(first), first.copy(strength = 1))
        assertEquals(2, ExposureFeedback.countOnDay(repeated, start, ZoneId.of("UTC")))
        assertEquals(start + 1, repeated.last().timeMillis)
        val many = (0 until 800).map { first.copy(timeMillis = start + it * hour) }
        assertEquals(many, ExposureFeedback.decode(ExposureFeedback.encode(many)))
    }

    @Test fun mergePreservesCollisionsAndIsIdempotent() {
        val first = ExposureFeedback(start, -1, legacy = false)
        val other = first.copy(strength = 1)
        val merged = ExposureFeedback.merge(listOf(first), listOf(other))
        assertEquals(2, merged.size)
        assertEquals(merged, ExposureFeedback.merge(merged, listOf(other)))
        assertEquals(listOf(first), ExposureFeedback.merge(listOf(first.copy(legacy = true)), listOf(first)))
    }

    @Test fun checkpointContainsBothTrainedReadoutsAndReplaysDeterministically() {
        val entries = (0 until 12).map { i -> ConsumptionEntry(drinkName = "Coffee", caffeineMg = 80, emoji = "", startedAtMillis = start + (24L*i+7)*hour) }
        val feedback = (0 until 12).flatMap { i -> listOf(
            ExposureFeedback(start + (24L*i+9)*hour, if (i%2==0) 1 else -1, legacy = false),
            ExposureFeedback(start + (24L*i+19)*hour, -1, legacy = false,
                sleepStartMillis = start + (24L*i+1)*hour, sleepQuality = if (i%2==0) 0 else 2)) }
        val now = start + 12*24*hour
        val settings = UserSettings(coachToleranceEnabled = true, useSystemTimeZone = false, timeZoneId = "UTC",
            exposureFeedback = ExposureFeedback.encode(feedback))
        val snapshot = TrainedModelArchive.capture(entries, settings, now)
        val state = snapshot["state"] as Map<*, *>
        val effect = state["effect"] as Map<*, *>
        val sleep = state["sleep"] as Map<*, *>
        val sleepRecurrent = sleep["recurrent"] as Map<*, *>
        assertEquals(24, effect["count"])
        assertEquals(12, sleepRecurrent["count"])
        assertTrue((effect["readout"] as List<*>).any { it != 0.0 })
        assertTrue((sleepRecurrent["readout"] as List<*>).any { it != 0.0 })
        assertEquals(8, (effect["hidden"] as List<*>).size)
        assertEquals(9, (effect["readout"] as List<*>).size)
        TrainedModelArchive.capture(emptyList(), UserSettings(), now)
        assertEquals(snapshot, TrainedModelArchive.capture(entries.reversed().mapIndexed { i, e -> e.copy(id = i+1) }, settings, now))
        val future = ExposureFeedback(now + hour, 1, legacy = false)
        assertEquals(snapshot, TrainedModelArchive.capture(entries, settings.copy(exposureFeedback = ExposureFeedback.encode(feedback + future)), now))
    }
}
