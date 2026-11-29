package com.uc.caffeine.ui.screens.analytics

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.uc.caffeine.ui.components.HomeToleranceChart
import com.uc.caffeine.ui.theme.CaffeineTheme
import com.uc.caffeine.util.AnalyticsUiState
import com.uc.caffeine.util.DailyCaffeineIntake
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

class IntakeChartTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val firstDay = LocalDate.parse("2026-04-06")
    private val days = listOf(
        DailyCaffeineIntake(firstDay, mapOf("coffee" to 100.0), 120.0),
        DailyCaffeineIntake(firstDay.plusDays(1), emptyMap(), 115.0),
    )

    @Test
    fun overviewCanShowZeroDayAndToggleTolerance() {
        composeRule.setContent {
            CaffeineTheme(dynamicColor = false) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AnalyticsIntakeChart(AnalyticsUiState(hasData = true, dailyIntake = days, sourceCategoryKeys = listOf("coffee")))
                }
            }
        }
        composeRule.onNodeWithText("Day").performScrollTo().performClick()
        composeRule.onNodeWithText("0 mg/day").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Tolerance: 115 mg/day").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Estimated tolerance").performScrollTo().performClick()
        composeRule.onNodeWithText("Tolerance: 115 mg/day").assertDoesNotExist()
    }

    @Test
    fun homeToleranceShowsLatestDateAndCanSelectPreviousDate() {
        composeRule.setContent {
            CaffeineTheme(dynamicColor = false) { HomeToleranceChart(days) }
        }
        composeRule.onNodeWithText("115 mg/day").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Earlier").performClick()
        composeRule.onNodeWithText("120 mg/day").assertIsDisplayed()
    }
}
