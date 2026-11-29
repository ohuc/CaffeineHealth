package com.uc.caffeine.util

import kotlin.math.exp

/** Optional ordinal symptoms (0..2); -1 means not reported. Times are Unix milliseconds. */
data class ExposureFeedback(val timeMillis: Long, val strength: Int,
    val alertness: Int = -1, val headache: Int = -1, val mood: Int = -1,
    val jitter: Int = -1, val sleepStartMillis: Long = 0, val sleepQuality: Int = -1,
    val sleepLatencyMinutes: Int = -1, val effectObserved: Boolean = true, val legacy: Boolean = true,
    val sleepDurationMinutes: Int = -1, val recentAlcohol: Int = -1, val medicationChange: Int = -1,
    val sleepDurationFromHealthConnect: Boolean = false) {
    companion object {
        fun decode(raw: String): List<ExposureFeedback> = raw.split(';').mapNotNull { item ->
            val p = item.split(':')
            val time = p.getOrNull(0)?.toLongOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            val strength = p.getOrNull(1)?.toIntOrNull()?.takeIf { it in -1..1 } ?: return@mapNotNull null
            fun ordinal(i: Int) = p.getOrNull(i)?.toIntOrNull()?.takeIf { it in 0..2 } ?: -1
            val bed = p.getOrNull(6)?.toLongOrNull()?.takeIf { it > 0 && it < time && time - it <= 36 * 3_600_000L } ?: 0L
            ExposureFeedback(time, strength, ordinal(2), ordinal(3), ordinal(4), ordinal(5), bed,
                if (bed > 0) ordinal(7) else -1,
                if (bed > 0) p.getOrNull(8)?.toIntOrNull()?.takeIf { it in 0..360 } ?: -1 else -1,
                p.getOrNull(9) != "0", p.getOrNull(10) != "0",
                if (bed > 0) p.getOrNull(11)?.toIntOrNull()?.takeIf { it in 0..1440 && it * 60_000L <= time - bed } ?: -1 else -1,
                p.getOrNull(12)?.toIntOrNull()?.takeIf { it in 0..1 } ?: -1,
                p.getOrNull(13)?.toIntOrNull()?.takeIf { it in 0..1 } ?: -1,
                bed > 0 && p.getOrNull(14) == "1")
        }.distinctBy { it.timeMillis }.sortedBy { it.timeMillis }
        // Keep the first two fields compatible with the legacy decoder. Sleep-only records
        // are neutral to that decoder; older versions cannot preserve the added fields.
        fun encode(items: List<ExposureFeedback>): String = items.distinctBy { it.timeMillis }
            .sortedBy { it.timeMillis }.joinToString(";") {
                listOf(it.timeMillis, it.strength, it.alertness, it.headache, it.mood, it.jitter,
                    it.sleepStartMillis, it.sleepQuality, it.sleepLatencyMinutes, if (it.effectObserved) 1 else 0, if (it.legacy) 1 else 0,
                    it.sleepDurationMinutes, it.recentAlcohol, it.medicationChange, if (it.sleepDurationFromHealthConnect) 1 else 0).joinToString(":")
            }
        /** Append another observation, even if a clock tick is shared with a previous save. */
        fun append(items: List<ExposureFeedback>, item: ExposureFeedback): List<ExposureFeedback> {
            val occupied = items.mapTo(hashSetOf()) { it.timeMillis }
            var time = item.timeMillis
            while (time in occupied) time++
            return (items + item.copy(timeMillis = time)).sortedBy { it.timeMillis }
        }
        /** Merge independent observations; prefer the richer version of a legacy record. */
        fun merge(local: List<ExposureFeedback>, incoming: List<ExposureFeedback>): List<ExposureFeedback> {
            val byTime = local.associateBy { it.timeMillis }.toMutableMap()
            for (item in incoming.sortedBy { it.timeMillis }) {
                var time = item.timeMillis
                while (true) {
                    val existing = byTime[time]
                    val candidate = item.copy(timeMillis = time)
                    if (existing == null) { byTime[time] = candidate; break }
                    if (existing == candidate) break
                    if (existing.legacy != candidate.legacy && existing.strength == candidate.strength) {
                        if (existing.legacy) byTime[time] = candidate
                        break
                    }
                    time++
                }
            }
            return byTime.values.sortedBy { it.timeMillis }
        }
        fun countOnDay(items: List<ExposureFeedback>, now: Long, zone: java.time.ZoneId): Int {
            val date = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            return items.count { java.time.Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate() == date }
        }
        // Legacy fallback deliberately retained for old two-field observations only.
        fun multiplier(items: List<ExposureFeedback>, time: Long): Double {
            var correction = 0.0
            for (item in items) {
                if (item.timeMillis >= time) break
                if (!item.effectObserved) continue
                val hours = (time - item.timeMillis) / 3_600_000.0
                correction -= 0.05 * item.strength * (1 - exp(-hours)) * exp(-hours / (14 * 24))
            }
            return 1 + correction.coerceIn(-0.2, 0.2)
        }
        // Literature-informed residual-mass illustration, not a clinically established cutoff.
        val sleepAnchorMg: Double = 107.0 * exp(-kotlin.math.ln(2.0) * 8.8 / 5.0)
        fun sleepReference(configuredMg: Double, adaptationMg: Double?, sleepFactor: Double = 1.0): Double {
            val limit = configuredMg.coerceAtLeast(0.0)
            if (adaptationMg == null || !adaptationMg.isFinite()) return limit
            // Alertness tolerance does not establish sleep tolerance. Only sleep feedback
            // can tighten this reference; it cannot raise either cap.
            return minOf(limit, sleepAnchorMg) * sleepFactor.coerceIn(0.5, 1.0)
        }
    }
}
