package com.uc.caffeine.util

import com.uc.caffeine.data.model.ConsumptionEntry
import com.uc.caffeine.data.UserSettings
import java.time.Instant

/** Descriptive no-additional-dose scenario. Not an alertness or dosing optimiser. */
data class ExposureReview(val hoursAbove: Double, val bedtimeMg: Double, val sleepReferenceMg: Double,
    val loggedMg: Long, val ceilingMg: Int, val optimisticHours: Double, val timeWindowHours: Double) {
    val targetMet get() = hoursAbove >= 12.0
    val ceilingReached get() = loggedMg >= ceilingMg
    // A generous relaxation: no absorption delay or elimination of hypothetical remaining mass,
    // and no increase in adaptation or sleep constraint. Failure is meaningful; success is not.
    val targetInfeasible get() = optimisticHours < 12.0 - 1e-6
    val budgetLimited get() = targetInfeasible && timeWindowHours >= 12.0
    val bedtimeAboveReference get() = bedtimeMg > sleepReferenceMg
    companion object {
        fun forecast(entries: List<ConsumptionEntry>, settings: UserSettings, now: Long, bedtime: Long): ExposureReview {
            val zone = settings.resolvedZoneId()
            val date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val observed = entries.filter { it.startedAtMillis <= now }
            val model = CaffeineExposureTolerance.timeline(observed, zone, settings.effectiveHalfLifeMinutes,
                settings.coachToleranceSeedMg, start, maxOf(end, bedtime),
                ExposureFeedback.decode(settings.exposureFeedback).filter { it.timeMillis <= now })
            val sample = model.at(bedtime)
            val logged = observed.filter { it.startedAtMillis >= start }.sumOf { it.caffeineMg.toLong().coerceAtLeast(0) }
            val ceiling = settings.coachDailyCeilingMg.coerceIn(0, 400)
            val remaining = (ceiling.toLong() - logged).coerceAtLeast(0).toDouble()
            val elapsed = model.day(date, zone, now)?.aboveHours ?: 0.0
            val optimistic = elapsed + model.optimisticAboveHours(now, end, remaining)
            return ExposureReview(model.day(date, zone, end)?.aboveHours ?: 0.0, sample.activeMg,
                ExposureFeedback.sleepReference(settings.sleepThresholdMg.toDouble(), sample.referenceMg),
                logged, ceiling, optimistic, elapsed + (end - now).coerceAtLeast(0L) / 3_600_000.0)
        }
    }
}
