package com.uc.caffeine.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsRepositoryMappingTest {

    @Test
    fun writeOnboardingCompletion_roundTripsIntoUserSettings() {
        val profile = DerivedOnboardingProfile(
            halfLifeMinutes = 345,
            sleepThresholdMg = 72,
            sleepTimeHour = 22,
            sleepTimeMinute = 30,
        )
        val defaults = UserSettings(
            use24HourClock = true,
            timeZoneId = "UTC",
        )
        val preferences = mutablePreferencesOf()

        preferences.writeOnboardingCompletion(profile)

        val mapped = preferences.toUserSettings(defaultSettings = defaults)

        assertEquals(345, mapped.halfLifeMinutes)
        assertEquals(72, mapped.sleepThresholdMg)
        assertEquals(22, mapped.sleepTimeHour)
        assertEquals(30, mapped.sleepTimeMinute)
        assertTrue(mapped.isOnboardingComplete)
    }

    @Test
    fun onboardingExposure_roundTripsExistingKeysWithoutChangingFeedback() {
        val prefs = mutablePreferencesOf()
        prefs[SettingsKeys.EXPOSURE_FEEDBACK] = "1000:1"
        val draft = OnboardingExposureDraft(enabled = true, habitualMg = "125", weightKg = "80", displayMgPerKg = true, adora2a = "CT",
            dailyCeilingMg = "250", cyp1a2 = Cyp1a2Genotype.AC)
        val profile = DerivedOnboardingProfile(300, 60, 23, 0)
        val resolved = draft.resolve(profile, prefs.toUserSettings(UserSettings()), null)
        prefs.writeOnboardingCompletion(profile.copy(halfLifeMinutes = resolved.halfLifeMinutes,
            sleepThresholdMg = resolved.sleepThresholdMg))
        prefs.writeOnboardingExposure(resolved)
        val mapped = prefs.toUserSettings(UserSettings())
        assertTrue(mapped.coachToleranceEnabled)
        assertEquals(125, mapped.coachToleranceSeedMg)
        assertEquals(32, mapped.sleepThresholdMg)
        assertTrue(mapped.displayMgPerKg)
        assertEquals("CT", mapped.adora2aGenotype)
        assertEquals(300, mapped.halfLifeMinutes)
        assertEquals(250, mapped.coachDailyCeilingMg)
        assertEquals(Cyp1a2Genotype.AC, mapped.cyp1a2Genotype)
        assertEquals("1000:1", mapped.exposureFeedback)
    }

    @Test
    fun whatsNewSeen_skipsNamesFromEarlierReleases() {
        val preferences = mutablePreferencesOf()
        preferences[SettingsKeys.WHATS_NEW_SEEN] = setOf(NewFeature.RingWidget.name, "BarcodeScanner")

        val mapped = preferences.toUserSettings(defaultSettings = UserSettings())

        assertEquals(setOf(NewFeature.RingWidget), mapped.whatsNewSeen)
    }
}
