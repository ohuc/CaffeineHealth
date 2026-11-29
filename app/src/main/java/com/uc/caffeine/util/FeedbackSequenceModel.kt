package com.uc.caffeine.util

import kotlin.math.*
import java.time.Instant
import java.time.ZoneId

/** Small deterministic event-driven echo-state network. Only its readout learns.
 * Predicts perceived strength, NOT physiological tolerance. No external model or network access.
 * Chronological prequential comparison against both zero and running-mean baselines.
 */
internal class FeedbackSequenceModel(private val zone: ZoneId, private val weightKg: Double = 60.0) {
    private val n = 8
    private val hidden = DoubleArray(n)
    private val weights = DoubleArray(n + 1)
    private var previous: ExposureFeedback? = null
    private var lastSleep: ExposureFeedback? = null
    private var lastStrength = 0.0
    private val evaluationDays = mutableSetOf<java.time.LocalDate>()
    private var persistenceLoss = 0.0
    private var count = 0
    private var sum = 0.0
    private var evaluations = 0
    private var loss = 0.0
    private var meanLoss = 0.0
    private var zeroLoss = 0.0
    private var lastTime = 0L
    private var target = 0.0
    private var smooth = 0.0
    private var smoothTime = 0L
    val learned: Boolean get() = evaluations >= 8 && evaluationDays.size >= 8 && loss < 0.9 * minOf(meanLoss, zeroLoss, persistenceLoss)

    internal fun checkpoint(): Map<String, Any> = linkedMapOf(
        "hidden" to hidden.toList(), "readout" to weights.toList(),
        "previous" to ExposureFeedback.encode(listOfNotNull(previous)),
        "lastSleep" to ExposureFeedback.encode(listOfNotNull(lastSleep)),
        "lastStrength" to lastStrength, "evaluationDays" to evaluationDays.sorted().map { it.toString() },
        "persistenceLoss" to persistenceLoss, "count" to count, "sum" to sum,
        "evaluations" to evaluations, "loss" to loss, "meanLoss" to meanLoss, "zeroLoss" to zeroLoss,
        "lastTime" to lastTime, "target" to target, "smooth" to smooth, "smoothTime" to smoothTime,
        "learned" to learned,
    )

    /** Exact causal relaxation; prediction has no effect before its observation. */
    fun correctionAt(time: Long): Double {
        if (smoothTime == 0L || time <= smoothTime) return smooth
        val h = (time - smoothTime) / 3_600_000.0
        // Fast onset, gradual forgetting without new evidence. Difference of exponentials.
        val slow = exp(-h / 336.0)
        val fast = exp(-h)
        return (smooth * fast + target * (slow - fast)).coerceIn(-0.2, 0.2)
    }

    fun observe(item: ExposureFeedback, activeMg: Double, baselineMg: Double, featureTime: Long = item.timeMillis): Double {
        if (item.timeMillis <= lastTime) return 0.0
        val hours = if (lastTime == 0L) 24.0 else (item.timeMillis - lastTime) / 3_600_000.0
        val decay = exp(-hours / 72.0)
        val dateTime = Instant.ofEpochMilli(item.timeMillis).atZone(zone)
        val local = Instant.ofEpochMilli(featureTime).atZone(zone).toLocalTime()
        val phase = 2 * PI * local.toSecondOfDay() / 86400.0
        fun symptom(v: Int?) = if (v == null || v < 0) 0.0 else (v - 1).toDouble()
        // Previous symptoms only: current outcome and current symptoms never leak into its prediction.
        val prev = previous
        val sleep = lastSleep?.takeIf { item.timeMillis - it.timeMillis <= 48 * 3_600_000L }
        val x = doubleArrayOf(tanh(activeMg / weightKg / 2.5), tanh(baselineMg / weightKg / (100.0 / 60)), sin(phase), cos(phase),
            tanh(hours / 24), symptom(prev?.alertness), symptom(prev?.headache), symptom(prev?.mood), symptom(prev?.jitter),
            if ((prev?.alertness ?: -1) >= 0) 1.0 else 0.0, if ((prev?.headache ?: -1) >= 0) 1.0 else 0.0,
            if ((prev?.mood ?: -1) >= 0) 1.0 else 0.0, if ((prev?.jitter ?: -1) >= 0) 1.0 else 0.0,
            symptom(sleep?.sleepQuality), if ((sleep?.sleepQuality ?: -1) >= 0) 1.0 else 0.0,
            sleep?.sleepLatencyMinutes?.takeIf { it >= 0 }?.let { tanh(it / 60.0) } ?: 0.0,
            if ((sleep?.sleepLatencyMinutes ?: -1) >= 0) 1.0 else 0.0,
            sleep?.sleepDurationMinutes?.takeIf { it >= 0 }?.let { tanh(it / 480.0) } ?: 0.0,
            if ((sleep?.sleepDurationMinutes ?: -1) >= 0) 1.0 else 0.0,
            if (prev?.recentAlcohol == 1) 1.0 else 0.0, if ((prev?.recentAlcohol ?: -1) >= 0) 1.0 else 0.0,
            if (prev?.medicationChange == 1) 1.0 else 0.0, if ((prev?.medicationChange ?: -1) >= 0) 1.0 else 0.0)
        val old = hidden.copyOf()
        for (i in 0 until n) {
            // Fixed deterministic input projection and contractive ring recurrence.
            var z = 0.5 * decay * old[(i + n - 1) % n] + 0.2 * decay * old[i]
            for (j in x.indices) z += 0.35 * sin((i + 1.0) * (j + 2.0) * 1.618) * x[j]
            hidden[i] = tanh(z)
        }
        val features = doubleArrayOf(1.0, *hidden)
        fun predict() = weights.indices.sumOf { weights[it] * features[it] }.coerceIn(-1.0, 1.0)
        val pred = predict()
        smooth = correctionAt(item.timeMillis)
        smoothTime = item.timeMillis
        if (item.effectObserved) {
            val y = item.strength.toDouble()
            if (count >= 8) {
                evaluations++
                loss += (pred - y).pow(2)
                meanLoss += (sum / count - y).pow(2)
                zeroLoss += y * y
                persistenceLoss += (lastStrength - y).pow(2)
                evaluationDays += dateTime.toLocalDate()
            }
            val norm = features.sumOf { it * it }
            for (i in weights.indices) weights[i] = (0.995 * weights[i] + 0.15 * (y - pred) * features[i] / norm).coerceIn(-2.0, 2.0)
            count++
            sum += y
            lastStrength = y
        }
        // Only a validated readout adjusts the experimental descriptive reference.
        // Shrink strongly at low sample counts. No dose recommendations use this as a target.
        target = if (learned) -0.2 * predict() * (count / (count + 24.0)) else 0.0
        previous = item
        if (item.sleepStartMillis > 0) lastSleep = item
        lastTime = item.timeMillis
        return pred
    }
}

/** Observational sleep calibration. Compare reported outcomes at higher vs lower bedtime
 * exposure; require repeated observations in both strata. Never loosen the manual cap. */
internal class SleepFeedbackModel(zone: ZoneId = ZoneId.of("UTC"), private val weightKg: Double = 60.0) {
    private val recurrent = FeedbackSequenceModel(zone, weightKg)
    private data class Night(val reportedAt: Long, val bed: Long, val higher: Boolean, val adverse: Boolean, val predicted: Double)
    private val nights = mutableListOf<Night>()
    private var factor = 1.0
    private var initial = 1.0
    private var time = 0L
    private var lastReport = 0L
    internal fun checkpoint(): Map<String, Any> = linkedMapOf(
        "recurrent" to recurrent.checkpoint(), "factor" to factor, "initial" to initial,
        "time" to time, "lastReport" to lastReport,
        "nights" to nights.map { linkedMapOf("reportedAt" to it.reportedAt, "bed" to it.bed,
            "higher" to it.higher, "adverse" to it.adverse, "predicted" to it.predicted) },
    )
    fun factorAt(now: Long): Double {
        if (time == 0L || now <= time) return initial
        val hours = (now - time) / 3_600_000.0
        val fast = exp(-hours)
        val slow = exp(-hours / (30.0 * 24))
        return (1 + (initial - 1) * fast + (factor - 1) * (slow - fast)).coerceIn(0.5, 1.0)
    }
    fun observe(item: ExposureFeedback, bedtimeMg: Double) {
        if (item.sleepStartMillis <= 0 || (item.sleepQuality < 0 && item.sleepLatencyMinutes < 0)) return
        // Avoid overlapping nights and reports recorded after the next bedtime. Skip explicitly
        // confounded nights; absence of a report is not evidence that no confounder exists.
        if (item.sleepStartMillis <= lastReport || item.recentAlcohol == 1 || item.medicationChange == 1) return
        if (nights.any { abs(it.bed - item.sleepStartMillis) < 12 * 3_600_000L }) return
        lastReport = item.timeMillis
        nights.removeAll { item.timeMillis - it.reportedAt > 90L * 24 * 3_600_000 }
        val adverse = item.sleepQuality == 0 || item.sleepLatencyMinutes >= 30
        val higher = bedtimeMg >= AdaptiveSleepReference.initialMg(weightKg) / 2
        // Separate endpoint: adverse sleep, not perceived stimulation. Prediction before update.
        val prediction = recurrent.observe(item.copy(strength = if (adverse) 1 else -1, effectObserved = true), bedtimeMg, 0.0, featureTime = item.sleepStartMillis)
        nights += Night(item.timeMillis, item.sleepStartMillis, higher, adverse, (prediction + 1) / 2)
        val hi = nights.filter { it.higher }; val lo = nights.filterNot { it.higher }
        initial = factorAt(item.timeMillis)
        factor = if (hi.size >= 3 && lo.size >= 3) {
            val difference = (hi.count { it.adverse } + 1.0) / (hi.size + 2) - (lo.count { it.adverse } + 1.0) / (lo.size + 2)
            // Only tighten when the observed contrast supports it; validated recurrent predictions
            // can reinforce, but never reverse, this association. Not a causal dose-response model.
            val observed = difference.coerceIn(0.0, 1.0)
            val predicted = (hi.map { it.predicted }.average() - lo.map { it.predicted }.average()).coerceIn(0.0, 1.0)
            val contrast = if (recurrent.learned && observed > 0) maxOf(observed, (observed + predicted) / 2) else observed
            1 - 0.5 * contrast * minOf(hi.size, lo.size) / (minOf(hi.size, lo.size) + 6.0)
        } else 1.0
        time = item.timeMillis
    }
}
