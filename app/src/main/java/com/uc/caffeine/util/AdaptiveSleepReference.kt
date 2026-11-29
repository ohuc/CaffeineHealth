package com.uc.caffeine.util

import com.uc.caffeine.data.UserSettings
import com.uc.caffeine.data.model.ConsumptionEntry

/** Single source of truth for all sleep comparisons. The legacy stored threshold is ignored. */
object AdaptiveSleepReference {
    /** Fixed population anchor, normalized conservatively for smaller body mass.
     * 70 kg is an engineering reference, not a measured weight of the study cohort. */
    fun initialMg(weightKg: Double): Double = ExposureFeedback.sleepAnchorMg *
        (weightKg.coerceIn(30.0, 220.0) / 70.0).coerceAtMost(1.0)

    internal fun timeline(entries: List<ConsumptionEntry>, settings: UserSettings, from: Long, through: Long,
        observedThrough: Long): CaffeineExposureTolerance.Timeline? {
        val feedback = ExposureFeedback.decode(settings.exposureFeedback).filter { it.timeMillis <= observedThrough }
        if (!settings.coachToleranceEnabled && feedback.none { it.sleepStartMillis > 0 }) return null
        return CaffeineExposureTolerance.timeline(entries.filter { it.startedAtMillis <= observedThrough },
            settings.resolvedZoneId(), settings.effectiveHalfLifeMinutes, settings.coachToleranceSeedMg,
            from, through, feedback, settings.bodyWeightKg)
    }
    internal fun at(settings: UserSettings, sample: CaffeineExposureTolerance.Sample?): Double =
        initialMg(settings.bodyWeightKg) * (sample?.sleepFactor ?: 1.0).coerceIn(0.5, 1.0)

    fun at(entries: List<ConsumptionEntry>, settings: UserSettings, time: Long,
        observedThrough: Long = System.currentTimeMillis()): Double =
        at(settings, timeline(entries, settings, time, time, observedThrough)?.at(time))
}
