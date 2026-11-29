package com.uc.caffeine.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingExposureDraftTest {
    private val profile = DerivedOnboardingProfile(360, 42, 22, 30)
    @Test fun obsoleteManualValuesAreNotModelInputs() {
        val result = OnboardingExposureDraft().resolve(profile, UserSettings(halfLifeMinutes = 720, sleepThresholdMg = 150), null)
        assertEquals(300, result.effectiveHalfLifeMinutes)
        assertEquals(32, result.sleepThresholdMg)
        assertEquals(22, result.sleepTimeHour)
    }
    @Test fun weightAndUnitsPersistWithFeedback() {
        val previous = UserSettings(exposureFeedback = "1000:1", coachToleranceSeedMg = 180)
        val result = OnboardingExposureDraft(enabled = true, habitualMg = "150", weightKg = "80",
            displayMgPerKg = true, adora2a = "CT", dailyCeilingMg = "200").resolve(profile, previous, null)
        assertEquals(80.0, result.bodyWeightKg, 0.0)
        assertEquals(80.0, result.graphMassDivisor, 0.0)
        assertTrue(result.coachToleranceEnabled)
        assertEquals(150, result.coachToleranceSeedMg)
        assertEquals(200, result.coachDailyCeilingMg)
        assertEquals("CT", result.adora2aGenotype)
        assertEquals(previous.exposureFeedback, result.exposureFeedback)
    }
    @Test fun invalidFieldsPreventCompletion() {
        assertFalse(OnboardingExposureDraft(habitualMg = "").isValid())
        assertFalse(OnboardingExposureDraft(habitualMg = "1001").isValid())
        assertFalse(OnboardingExposureDraft(weightKg = "29").isValid())
        assertFalse(OnboardingExposureDraft(weightKg = "221").isValid())
        assertFalse(OnboardingExposureDraft(dailyCeilingMg = "401").isValid())
        assertTrue(OnboardingExposureDraft(habitualMg = "0", weightKg = "70", dailyCeilingMg = "0").isValid())
    }
    @Test fun contraceptiveAnswersAreContextNotMultiplier() {
        val factors = ProfileFactors(medications = setOf("OralContraceptives"))
        val result = OnboardingExposureDraft().resolve(profile, UserSettings(), factors)
        assertEquals(HormonalStatus.ORAL_CONTRACEPTIVES, result.hormonalStatus)
        assertEquals(300, result.effectiveHalfLifeMinutes)
        assertTrue(result.hasPkContext)
    }
    @Test fun poundsConversionIsAccurate() {
        val settings = UserSettings(profileFactors = ProfileFactors(weightValue = 154, weightUnit = "Pounds"))
        assertEquals(69.853, settings.bodyWeightKg, .01)
    }
}
