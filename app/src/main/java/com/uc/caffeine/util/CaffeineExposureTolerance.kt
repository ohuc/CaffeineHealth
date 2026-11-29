package com.uc.caffeine.util

import com.uc.caffeine.data.model.ConsumptionEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.exp
import kotlin.math.ln

/**
 * Exposure-adaptation proxy, NOT a clinical threshold or a validated measure of tolerance.
 * C(t) uses the same oral PK approximation as the active-caffeine graph. The reference
 * B(t) is a first-order low-pass filter of C(t): dB/dt = (C-B)/tau, in mg.
 * The seven-day tau is a heuristic, not a fitted human pharmacodynamic parameter.
 * Human tolerance is endpoint-dependent (PMID 8422743, 12392588, 1410146).
 * See docs/exposure-tolerance.md for model assumptions and references.
 */
object CaffeineExposureTolerance {
    private const val STEP_MS = 5 * 60_000L
    private const val TAU_MS = 7.0 * 24 * 60 * 60_000
    private const val HOUR_MS = 3_600_000.0

    internal data class Sample(val time: Long, val activeMg: Double, val referenceMg: Double, val sleepFactor: Double = 1.0, val feedbackLearningActive: Boolean = false)
    data class Daily(val aboveHours: Double, val atOrBelowHours: Double,
        val meanActiveMg: Double, val meanReferenceMg: Double)

    internal class Timeline(private val samples: List<Sample>,
        internal val trainedState: Map<String, Any> = emptyMap()) {
        fun at(time: Long): Sample {
            val i = samples.binarySearchBy(time) { it.time }
            if (i >= 0) return samples[i]
            val next = -i - 1
            if (next == 0) return samples.first().copy(time = time)
            if (next == samples.size) return samples.last().copy(time = time)
            val a = samples[next - 1]; val b = samples[next]
            val f = (time - a.time).toDouble() / (b.time - a.time)
            return Sample(time, a.activeMg + f * (b.activeMg - a.activeMg),
                a.referenceMg + f * (b.referenceMg - a.referenceMg),
                a.sleepFactor + f * (b.sleepFactor - a.sleepFactor), a.feedbackLearningActive)
        }

        /** Duration upper bound if extra active mass were instantly available for the whole interval. */
        internal fun optimisticAboveHours(start: Long, end: Long, extraMg: Double): Double {
            if (end <= start) return 0.0
            var a = at(start)
            var above = 0.0
            var i = samples.binarySearchBy(start) { it.time }.let { if (it >= 0) it + 1 else -it - 1 }
            fun integrate(b: Sample) {
                above += (b.time - a.time) / HOUR_MS * aboveFraction(
                    a.activeMg + extraMg - a.referenceMg, b.activeMg + extraMg - b.referenceMg)
                a = b
            }
            while (i < samples.size && samples[i].time < end) integrate(samples[i++])
            integrate(at(end))
            return above.coerceIn(0.0, (end - start) / HOUR_MS)
        }

        fun day(date: LocalDate, zone: ZoneId, now: Long): Daily? {
            val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = minOf(now, date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
            if (end < start) return null
            if (end == start) {
                val sample = at(start)
                return Daily(0.0, 0.0, sample.activeMg, sample.referenceMg)
            }
            var a = at(start)
            var above = 0.0; var activeArea = 0.0; var referenceArea = 0.0
            var i = samples.binarySearchBy(start) { it.time }.let { if (it >= 0) it + 1 else -it - 1 }
            fun integrate(b: Sample) {
                val dt = (b.time - a.time) / HOUR_MS
                above += dt * aboveFraction(a.activeMg - a.referenceMg, b.activeMg - b.referenceMg)
                activeArea += dt * (a.activeMg + b.activeMg) / 2
                referenceArea += dt * (a.referenceMg + b.referenceMg) / 2
                a = b
            }
            while (i < samples.size && samples[i].time < end) integrate(samples[i++])
            integrate(at(end))
            val hours = (end - start) / HOUR_MS
            return Daily(above.coerceIn(0.0, hours), (hours - above).coerceIn(0.0, hours),
                activeArea / hours, referenceArea / hours)
        }
    }

    /** Exact duration fraction for a linearly interpolated difference; ties count as at/below. */
    internal fun aboveFraction(a: Double, b: Double): Double = when {
        a > 0 && b > 0 -> 1.0
        a <= 0 && b <= 0 -> 0.0
        a > 0 -> a / (a - b)
        else -> b / (b - a)
    }

    /** Exact filter update for linearly interpolated input over one sampling interval. */
    internal fun advance(reference: Double, a: Double, b: Double, elapsedMs: Long): Double {
        val u = elapsedMs / TAU_MS
        if (u <= 0) return reference
        val w = -Math.expm1(-u)
        return (reference * exp(-u) + a * w + (b - a) * (1 - w / u)).coerceAtLeast(0.0)
    }

    private data class Cache(val entries: List<ConsumptionEntry>, val zone: ZoneId, val halfLife: Int,
        val seed: Int, val weightKg: Double, val feedback: List<ExposureFeedback>, val start: Long, val end: Long, val timeline: Timeline)
    private var cache: Cache? = null

    /** Cache immutable snapshots through the end of the last requested local day. */
    @Synchronized
    internal fun timeline(entries: List<ConsumptionEntry>, zone: ZoneId, halfLifeMinutes: Int,
        seedMgPerDay: Int, from: Long, through: Long, feedback: List<ExposureFeedback> = emptyList(), weightKg: Double = 60.0): Timeline {
        val halfLife = halfLifeMinutes.coerceAtLeast(1)
        val sorted = entries.sortedWith(compareBy<ConsumptionEntry> { it.startedAtMillis }
            .thenBy { it.caffeineMg }.thenBy { it.absorptionRate }.thenBy { it.durationMinutes })
        val first = sorted.firstOrNull()?.startedAtMillis
        fun midnight(t: Long) = Instant.ofEpochMilli(t).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        val observations = feedback.sortedBy { it.timeMillis }.distinctBy { it.timeMillis }
        val requestedStart = midnight(minOf(from, first ?: from, observations.firstOrNull()?.timeMillis ?: from))
        val requestedEnd = Instant.ofEpochMilli(through).atZone(zone).toLocalDate().plusDays(1)
            .atStartOfDay(zone).toInstant().toEpochMilli()
        val compatible = cache?.takeIf { c ->
            c.entries == sorted && c.zone == zone && c.halfLife == halfLife && c.seed == seedMgPerDay && c.weightKg == weightKg && c.feedback == feedback
        }
        if (compatible != null && compatible.start <= requestedStart && compatible.end >= requestedEnd) {
            return compatible.timeline
        }
        // Home and Overview may request different windows. Grow coverage rather than
        // alternately evicting each other's snapshots on every clock tick.
        val start = minOf(requestedStart, compatible?.start ?: requestedStart)
        val end = maxOf(requestedEnd, compatible?.end ?: requestedEnd)
        // Approximate steady-state mean mass for habitual dose rate and first-order clearance.
        val seed = seedMgPerDay.coerceIn(0, CaffeineTolerance.MAX_SEED_MG_PER_DAY) * halfLife / (1440.0 * ln(2.0))
        // Do not infer abstinence before logging begins. Ignore contributions only after the
        // same negligible exponent (40) used by CaffeineCalculator.
        val active = mutableListOf<ConsumptionEntry>()
        var cursor = 0
        fun level(time: Long): Double {
            while (cursor < sorted.size && sorted[cursor].startedAtMillis <= time) {
                val entry = sorted[cursor++]
                if (entry.caffeineMg > 0) active.add(entry)
            }
            active.removeAll { e ->
                val minRate = minOf(ln(2.0) / halfLife, ln(10.0) / e.absorptionRate.coerceAtLeast(1))
                (time - e.finishedAtMillis) / 60_000.0 * minRate >= 40
            }
            return CaffeineCalculator.calculateCurrentLevel(active, time, halfLife)
        }
        val samples = ArrayList<Sample>()
        val network = FeedbackSequenceModel(zone, weightKg)
        val sleep = SleepFeedbackModel(zone, weightKg)
        val legacy = observations.filter { it.legacy }
        var t = start
        var a = level(t)
        var baseline = seed
        var feedbackCursor = 0
        fun sample(time: Long, activeMg: Double): Sample {
            // Make an observation available only after the sample at its exact timestamp.
            val correction = if (network.learned) 1 + network.correctionAt(time)
                else ExposureFeedback.multiplier(legacy, time)
            val result = Sample(time, activeMg, baseline * correction, sleep.factorAt(time), network.learned)
            while (feedbackCursor < observations.size && observations[feedbackCursor].timeMillis <= time) {
                val item = observations[feedbackCursor++]
                network.observe(item, activeMg, baseline)
                if (item.sleepStartMillis > 0) {
                    val bedtimeMg = CaffeineCalculator.calculateCurrentLevel(sorted, item.sleepStartMillis, halfLife)
                    sleep.observe(item, bedtimeMg)
                }
            }
            return result
        }
        samples.add(sample(t, a))
        val adaptFrom = first?.let { midnight(it) }
        while (t < end) {
            val nextGrid = t - Math.floorMod(t, STEP_MS) + STEP_MS
            val next = minOf(nextGrid, end, adaptFrom?.takeIf { it > t } ?: Long.MAX_VALUE,
                sorted.getOrNull(cursor)?.startedAtMillis ?: Long.MAX_VALUE,
                observations.getOrNull(feedbackCursor)?.timeMillis ?: Long.MAX_VALUE)
            val b = level(next)
            if (adaptFrom != null && t >= adaptFrom) baseline = advance(baseline, a, b, next - t)
            samples.add(sample(next, b))
            t = next; a = b
        }
        return Timeline(samples, linkedMapOf("effect" to network.checkpoint(), "sleep" to sleep.checkpoint())).also { cache = Cache(sorted, zone, halfLife, seedMgPerDay, weightKg, feedback.toList(), start, end, it) }
    }
}
