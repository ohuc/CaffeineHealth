package com.uc.caffeine.ui.screens.analytics

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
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
        DailyCaffeineIntake(firstDay, mapOf("coffee" to 100.0), 120.0, 5.0, 110.0),
        DailyCaffeineIntake(firstDay.plusDays(1), emptyMap(), 115.0, 2.0, 60.0),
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
        composeRule.onNodeWithText("Tolerance estimate: 115 mg").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Show exposure and tolerance").performScrollTo().performClick()
        composeRule.onNodeWithText("Tolerance estimate: 115 mg").assertDoesNotExist()
        composeRule.onNodeWithText("2 h/day above").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun swipeOnDurationPlotMovesSharedIntakeSelection() {
        val history = (1..30).map { day ->
            DailyCaffeineIntake(firstDay.plusDays(day.toLong() - 1), mapOf("coffee" to day.toDouble()),
                50.0 + day, 2.0, 40.0)
        }
        composeRule.setContent {
            CaffeineTheme(dynamicColor = false) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AnalyticsIntakeChart(AnalyticsUiState(hasData = true, dailyIntake = history, sourceCategoryKeys = listOf("coffee")))
                }
            }
        }
        composeRule.onNodeWithText("Day").performScrollTo().performClick()
        composeRule.onNodeWithText("30 mg/day").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Average daily hours above the modeled exposure reference")
            .performScrollTo().performTouchInput { swipeRight() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("30 mg/day").assertDoesNotExist()
        composeRule.onNodeWithText("Earlier").assertDoesNotExist()
        composeRule.onNodeWithText("Later").assertDoesNotExist()
    }

}
