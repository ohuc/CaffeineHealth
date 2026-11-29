package com.uc.caffeine.data

import com.uc.caffeine.util.CaffeineTolerance

/** Optional overrides on the final onboarding step. Null means use the displayed profile/default. */
data class OnboardingExposureDraft(
    val enabled: Boolean? = null,
    val habitualMg: String? = null,
    val weightKg: String? = null,
    val displayMgPerKg: Boolean? = null,
    val adora2a: String? = null,
    val dailyCeilingMg: String? = null,
    val cyp1a2: Cyp1a2Genotype? = null,
    val ahr: AhrGenotype? = null,
    val hormonal: HormonalStatus? = null,
) {
    fun isValid(): Boolean = valid(habitualMg, 0..CaffeineTolerance.MAX_SEED_MG_PER_DAY) &&
        valid(weightKg, 30..220) &&
        valid(dailyCeilingMg, 0..400)

    /** Use the same defaults in the screen and in the atomic DataStore write. */
    fun resolve(profile: DerivedOnboardingProfile, existing: UserSettings,
        factors: ProfileFactors?): UserSettings {
        fun value(raw: String?, fallback: Int, range: IntRange) =
            (raw?.toIntOrNull() ?: fallback).coerceIn(range)
        val selectedHormonal = hormonal ?: when {
            factors?.medications?.contains("OralContraceptives") == true &&
                existing.hormonalStatus == HormonalStatus.NONE -> HormonalStatus.ORAL_CONTRACEPTIVES
            factors != null && !factors.medications.contains("OralContraceptives") &&
                existing.hormonalStatus == HormonalStatus.ORAL_CONTRACEPTIVES -> HormonalStatus.NONE
            else -> existing.hormonalStatus
        }
        return existing.copy(
            coachToleranceEnabled = enabled ?: existing.coachToleranceEnabled,
            coachToleranceSeedMg = value(habitualMg, existing.coachToleranceSeedMg, 0..CaffeineTolerance.MAX_SEED_MG_PER_DAY),
            sleepThresholdMg = 32, // legacy export field; not a user-controlled model parameter
            halfLifeMinutes = 300,
            selectedHalfLifeMinutes = null,
            profileFactors = (factors ?: existing.profileFactors).let { f ->
                weightKg?.toIntOrNull()?.let { f.copy(weightValue = it.coerceIn(30, 220), weightUnit = "Kilograms") } ?: f
            },
            displayMgPerKg = displayMgPerKg ?: existing.displayMgPerKg,
            adora2aGenotype = (adora2a ?: existing.adora2aGenotype).takeIf { it in setOf("NOT_SET", "CC", "CT", "TT") } ?: "NOT_SET",
            coachDailyCeilingMg = value(dailyCeilingMg, existing.coachDailyCeilingMg, 0..400),
            cyp1a2Genotype = cyp1a2 ?: existing.cyp1a2Genotype,
            ahrGenotype = ahr ?: existing.ahrGenotype,
            hormonalStatus = selectedHormonal,
            sleepTimeHour = profile.sleepTimeHour,
            sleepTimeMinute = profile.sleepTimeMinute,
        )
    }

    /** Keep the existing oral-contraceptive setting and the questionnaire medication answer aligned. */
    fun synchronizedFactors(factors: ProfileFactors?, selected: HormonalStatus): ProfileFactors? {
        if (factors == null) return null
        val meds = factors.medications - "OralContraceptives"
        val adjusted = if (selected == HormonalStatus.ORAL_CONTRACEPTIVES)
            (meds - "None") + "OralContraceptives"
        else meds.ifEmpty { setOf("None") }
        return factors.copy(medications = adjusted)
    }

    companion object {
        fun valid(raw: String?, range: IntRange): Boolean = raw == null || raw.toIntOrNull()?.let { it in range } == true
    }
}
