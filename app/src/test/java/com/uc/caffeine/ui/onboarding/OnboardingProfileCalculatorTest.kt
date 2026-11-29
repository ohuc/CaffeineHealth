package com.uc.caffeine.ui.onboarding

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingProfileCalculatorTest {

    @Test
    fun calculateProfile_doesNotApplyArbitraryLifestyleCoefficients() {
        val profile = OnboardingProfileCalculator.calculateProfile(
            OnboardingAnswers(
                ageBucket = AgeBucket.Under65,
                weightValue = 80,
                weightUnit = WeightUnit.Kilograms,
                sleepTime = LocalTime.of(22, 45),
                hasInsomnia = false,
                smokingHabit = SmokingHabit.Daily,
                heavyAlcohol = true,
                heavyCaffeine = true,
                liverDisease = LiverDisease.None,
                medications = setOf(Medication.None),
            ),
        )

        assertEquals(300, profile.halfLifeMinutes)
        assertEquals(32, profile.sleepThresholdMg)
        assertEquals(22, profile.sleepTimeHour)
        assertEquals(45, profile.sleepTimeMinute)
    }

    @Test
    fun calculateProfile_ignoresObsoleteAgeAndSleepCoefficients() {
        val profile = OnboardingProfileCalculator.calculateProfile(
            OnboardingAnswers(
                ageBucket = AgeBucket.Over65,
                weightValue = 220,
                weightUnit = WeightUnit.Pounds,
                sleepTime = LocalTime.of(23, 0),
                hasInsomnia = true,
                smokingHabit = SmokingHabit.None,
                heavyAlcohol = false,
                heavyCaffeine = false,
                liverDisease = LiverDisease.None,
                medications = setOf(Medication.None),
            ),
        )

        assertEquals(300, profile.halfLifeMinutes)
        assertEquals(32, profile.sleepThresholdMg)
    }

    @Test
    fun calculateProfile_doesNotInferHalfLifeFromMedication() {
        val profile = OnboardingProfileCalculator.calculateProfile(
            OnboardingAnswers(
                ageBucket = AgeBucket.Under65,
                weightValue = 70,
                weightUnit = WeightUnit.Kilograms,
                sleepTime = LocalTime.of(23, 0),
                hasInsomnia = false,
                smokingHabit = SmokingHabit.None,
                heavyAlcohol = false,
                heavyCaffeine = false,
                liverDisease = LiverDisease.None,
                medications = setOf(
                    Medication.Cimetidine,
                    Medication.Fluvoxamine,
                    Medication.OtherCyp1A2Inhibitor,
                ),
            ),
        )

        assertEquals(300, profile.halfLifeMinutes)
        assertEquals(32, profile.sleepThresholdMg)
    }

    @Test
    fun calculateProfile_doesNotInventSafeBounds() {
        val profile = OnboardingProfileCalculator.calculateProfile(
            OnboardingAnswers(
                ageBucket = AgeBucket.Over65,
                weightValue = 40,
                weightUnit = WeightUnit.Kilograms,
                sleepTime = LocalTime.of(21, 30),
                hasInsomnia = true,
                smokingHabit = SmokingHabit.Heavy,
                heavyAlcohol = true,
                heavyCaffeine = false,
                liverDisease = LiverDisease.Decompensated,
                medications = setOf(Medication.Fluvoxamine),
            ),
        )

        assertEquals(300, profile.halfLifeMinutes)
        assertEquals(32, profile.sleepThresholdMg)
    }

    @Test
    fun calculateProfile_usesDefaultBedtimeWhenUserKeepsPrefilledSleepTime() {
        val profile = OnboardingProfileCalculator.calculateProfile(
            OnboardingAnswers(
                ageBucket = AgeBucket.Under65,
                weightValue = 60,
                hasInsomnia = false,
                smokingHabit = SmokingHabit.None,
                heavyAlcohol = false,
                heavyCaffeine = false,
                liverDisease = LiverDisease.None,
                medications = setOf(Medication.None),
            ),
        )

        assertEquals(23, profile.sleepTimeHour)
        assertEquals(0, profile.sleepTimeMinute)
    }

    @Test
    fun calculateProfile_inducerDoesNotAssignHalfLife() {
        val profile = OnboardingProfileCalculator.calculateProfile(
            baselineAnswers(medications = setOf(Medication.Rifampicin)),
        )

        assertEquals(300, profile.halfLifeMinutes)
    }

    @Test
    fun calculateProfile_multipleInducersDoNotAssignHalfLife() {
        val profile = OnboardingProfileCalculator.calculateProfile(
            baselineAnswers(
                medications = setOf(
                    Medication.Phenobarbital,
                    Medication.Carbamazepine,
                    Medication.OtherCyp1A2Inducer,
                ),
            ),
        )

        assertEquals(300, profile.halfLifeMinutes)
    }

    @Test
    fun calculateProfile_doesNotCombineFixedCoefficients() {
        val profile = OnboardingProfileCalculator.calculateProfile(
            baselineAnswers(
                medications = setOf(
                    Medication.Fluvoxamine,
                    Medication.Cimetidine,
                    Medication.Rifampicin,
                ),
            ),
        )

        assertEquals(300, profile.halfLifeMinutes)
    }

    private fun baselineAnswers(medications: Set<Medication>) = OnboardingAnswers(
        ageBucket = AgeBucket.Under65,
        weightValue = 70,
        weightUnit = WeightUnit.Kilograms,
        sleepTime = LocalTime.of(23, 0),
        hasInsomnia = false,
        smokingHabit = SmokingHabit.None,
        heavyAlcohol = false,
        heavyCaffeine = false,
        liverDisease = LiverDisease.None,
        medications = medications,
    )
}
