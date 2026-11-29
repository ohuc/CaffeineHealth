package com.uc.caffeine.util

import kotlin.math.exp

/** Subjective effect is not a physiological measurement. The bounded correction is experimental. */
data class ExposureFeedback(val timeMillis: Long, val strength: Int) {
    companion object {
        fun decode(raw: String): List<ExposureFeedback> = raw.split(';').mapNotNull { item ->
            val parts = item.split(':')
            val time = parts.getOrNull(0)?.toLongOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            val strength = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in -1..1 } ?: return@mapNotNull null
            ExposureFeedback(time, strength)
        }.distinctBy { it.timeMillis }.sortedBy { it.timeMillis }.takeLast(256)
        fun encode(items: List<ExposureFeedback>): String = items.distinctBy { it.timeMillis }
            .sortedBy { it.timeMillis }.takeLast(256).joinToString(";") { "${it.timeMillis}:${it.strength}" }
        // Weak (-1) and strong (+1) perceived effect shift the descriptive reference only.
        // Smooth onset and decay, no effect before observation, max +/-20%.
        fun multiplier(items: List<ExposureFeedback>, time: Long): Double {
            var correction = 0.0
            for (item in items) {
                if (item.timeMillis >= time) break
                val hours = (time - item.timeMillis) / 3_600_000.0
                correction -= 0.05 * item.strength * (1 - exp(-hours)) * exp(-hours / (14 * 24))
            }
            return 1 + correction.coerceIn(-0.2, 0.2)
        }
        /**
         * Illustrative residual-mass anchor from Gardiner et al. (2023), doi:10.1016/j.smrv.2023.101764:
         * 107 mg at 8.8 h, converted using a fixed illustrative 5 h elimination half-life.
         * This conversion and the adaptation adjustment are not clinical sleep thresholds.
         * Habitual exposure must never loosen the configured or literature-derived cap.
         */
        val sleepAnchorMg: Double = 107.0 * exp(-kotlin.math.ln(2.0) * 8.8 / 5.0)
        fun sleepReference(configuredMg: Double, adaptationMg: Double?): Double {
            val limit = configuredMg.coerceAtLeast(0.0)
            if (adaptationMg == null || !adaptationMg.isFinite()) return limit
            val cap = minOf(limit, sleepAnchorMg)
            return (cap + adaptationMg.coerceIn(0.0, cap)) / 2
        }
    }
}
