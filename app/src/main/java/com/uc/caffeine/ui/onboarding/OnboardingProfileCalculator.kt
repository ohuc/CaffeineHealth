package com.uc.caffeine.ui.onboarding

import com.uc.caffeine.data.DerivedOnboardingProfile
import java.time.LocalTime
import kotlin.math.roundToInt

object OnboardingProfileCalculator {
    val defaultProfile = DerivedOnboardingProfile(
        halfLifeMinutes = 300,
        sleepThresholdMg = 32,
        sleepTimeHour = 23,
        sleepTimeMinute = 0,
    )

    fun calculateProfile(answers: OnboardingAnswers): DerivedOnboardingProfile = defaultProfile.copy(
        sleepTimeHour = answers.sleepTime.hour, sleepTimeMinute = answers.sleepTime.minute,
    )
}
