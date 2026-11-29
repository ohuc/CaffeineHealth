package com.uc.caffeine.util

import com.uc.caffeine.data.UserSettings
import com.uc.caffeine.data.model.ConsumptionEntry
import java.time.Instant
import kotlin.math.pow

/** Predictive hyperparameter selection, NOT a measurement of biological clearance.
 * Fixed candidate grid, chronological tuning followed by untouched validation dates.
 * Each recurrent prediction is scored before its label updates the readout.
 */
object HalfLifeModelSelection {
    const val DEFAULT_MINUTES = 300
    internal val candidates = listOf(180, 240, 300, 360, 420)
    private data class Key(val entries: List<ConsumptionEntry>, val settings: UserSettings,
        val feedback: List<ExposureFeedback>)
    private var cached: Pair<Key, Int>? = null

    @Synchronized
    fun resolve(settings: UserSettings, entries: List<ConsumptionEntry>, now: Long): UserSettings {
        val feedback = ExposureFeedback.decode(settings.exposureFeedback).filter { it.timeMillis <= now }
        val observed = entries.filter { it.startedAtMillis <= now }.sortedBy { it.startedAtMillis }
        val key = Key(observed, settings.copy(selectedHalfLifeMinutes = null), feedback)
        val selected = cached?.takeIf { it.first == key }?.second ?: select(settings, observed, feedback).also {
            cached = key to it
        }
        return settings.copy(selectedHalfLifeMinutes = selected)
    }

    internal data class Score(val tuning: Double, val validation: Double, val baseline: Double)

    internal fun select(settings: UserSettings, entries: List<ConsumptionEntry>, feedback: List<ExposureFeedback>): Int {
        // An ordinary-adult grid is not appropriate for known modifiers or clinical conditions.
        // Preserve the population starting value and explicitly display its uncertainty.
        if (!settings.coachToleranceEnabled || settings.hasPkContext || entries.isEmpty()) return DEFAULT_MINUTES
        val zone = settings.resolvedZoneId()
        val items = feedback.sortedBy { it.timeMillis }.distinctBy { it.timeMillis }
        val labels = items.filter { it.effectObserved && !it.legacy }
        fun day(item: ExposureFeedback) = Instant.ofEpochMilli(item.timeMillis).atZone(zone).toLocalDate()
        val dates = labels.map(::day).distinct()
        if (dates.size < 24) return DEFAULT_MINUTES
        val tuneStart = dates[8]
        val validationStart = dates[dates.size - 8]
        val first = items.first().timeMillis
        val last = items.last().timeMillis
        val scores = candidates.associateWith { candidate ->
            // Recompute the PK prior independently for each candidate; no future observations.
            val prior = CaffeineExposureTolerance.timeline(entries.filter { it.startedAtMillis <= last }, zone,
                candidate, settings.coachToleranceSeedMg, first, last, weightKg = settings.bodyWeightKg)
            val net = FeedbackSequenceModel(zone, settings.bodyWeightKg)
            var tune = 0.0; var validate = 0.0
            var zero = 0.0; var mean = 0.0; var persistence = 0.0
            var count = 0; var sum = 0.0; var previous = 0.0
            for (item in items) {
                val sample = prior.at(item.timeMillis)
                // Legacy records may give context but do not participate in hyperparameter scoring.
                val eligible = item.effectObserved && !item.legacy
                val prediction = net.observe(item.copy(effectObserved = eligible), sample.activeMg, sample.referenceMg)
                if (!eligible) continue
                val y = item.strength.toDouble()
                if (day(item) >= validationStart) {
                    validate += (prediction - y).pow(2)
                    zero += y * y
                    mean += (sum / count.coerceAtLeast(1) - y).pow(2)
                    persistence += (previous - y).pow(2)
                } else if (day(item) >= tuneStart) tune += (prediction - y).pow(2)
                count++; sum += y; previous = y
            }
            Score(tune, validate, minOf(zero, mean, persistence))
        }
        return choose(scores)
    }

    internal fun choose(scores: Map<Int, Score>): Int {
        // Select using only tuning loss. Holdout is a gate, never used to choose a runner-up.
        val best = candidates.sortedWith(compareBy<Int> { scores.getValue(it).tuning }
            .thenBy { kotlin.math.abs(it - DEFAULT_MINUTES) }).first()
        val chosen = scores.getValue(best)
        val reference = scores.getValue(DEFAULT_MINUTES)
        return if (best != DEFAULT_MINUTES && chosen.validation < 0.9 * minOf(reference.validation, chosen.baseline)) best
        else DEFAULT_MINUTES
    }
}
