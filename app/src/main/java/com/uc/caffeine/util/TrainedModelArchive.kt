package com.uc.caffeine.util

import com.uc.caffeine.data.UserSettings
import com.uc.caffeine.data.model.ConsumptionEntry

/** Versioned, deterministic checkpoint. Replay is also needed to reconstruct historical charts.
 * No imported arbitrary weights are executed; verified observations reconstruct the same state. */
internal object TrainedModelArchive {
    const val ALGORITHM = "pk-reservoir-v1"

    fun capture(entries: List<ConsumptionEntry>, settings: UserSettings, asOf: Long): Map<String, Any> {
        require(asOf > 0)
        val observed = entries.filter { it.startedAtMillis <= asOf }
        val feedback = ExposureFeedback.decode(settings.exposureFeedback).filter { it.timeMillis <= asOf }
        val resolved = HalfLifeModelSelection.resolve(settings, observed, asOf)
        val zone = resolved.resolvedZoneId()
        val timeline = CaffeineExposureTolerance.timeline(observed, zone, resolved.effectiveHalfLifeMinutes,
            resolved.coachToleranceSeedMg, asOf, asOf, feedback, resolved.bodyWeightKg)
        return linkedMapOf("algorithm" to ALGORITHM, "asOfMillis" to asOf,
            "zoneId" to zone.id, "halfLifeMinutes" to resolved.effectiveHalfLifeMinutes,
            "bodyWeightKg" to resolved.bodyWeightKg, "seedMgPerDay" to resolved.coachToleranceSeedMg,
            "observationCount" to feedback.size, "state" to timeline.trainedState)
    }
}
