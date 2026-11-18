package com.uc.caffeine.ui.screens.analytics

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import com.uc.caffeine.R
import com.uc.caffeine.ui.components.AdaptivePaneContent
import com.uc.caffeine.ui.components.AdaptivePanePlaceholder
import com.uc.caffeine.ui.components.caffeinePaneDirective
import com.uc.caffeine.util.openPane
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.uc.caffeine.ui.viewmodel.CaffeineViewModel
import com.uc.caffeine.monetization.ProvidePlusSettings
import java.time.LocalDate

private enum class AnalyticsDestination : NavKey {
    Main,
    Trends,
    Sources,
    Bedtime,
    TimeOfDay,
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun AnalyticsRoot(
    viewModel: CaffeineViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.analyticsUiState.collectAsStateWithLifecycle()
    val userSettings by viewModel.userSettings.collectAsStateWithLifecycle()
    val nestedBackStack = rememberNavBackStack(AnalyticsDestination.Main)
    val paneStrategy = rememberListDetailSceneStrategy<NavKey>(
        directive = caffeinePaneDirective(), backNavigationBehavior = BackNavigationBehavior.PopLatest,
    )

    ProvidePlusSettings(viewModel.distributionServices.featureAccess, { viewModel.openPlus() }, { viewModel.requestFeature(it) }) {
    NavDisplay(
        backStack = nestedBackStack,
        onBack = {
            if (nestedBackStack.size > 1) {
                nestedBackStack.removeLastOrNull()
            }
        },
        modifier = modifier,
        sceneStrategies = listOf(paneStrategy),
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
        ),
        transitionSpec = {
            slideInHorizontally(initialOffsetX = { it }) togetherWith
                (slideOutHorizontally(targetOffsetX = { -it / 4 }) + fadeOut())
        },
        popTransitionSpec = {
            (slideInHorizontally(initialOffsetX = { -it / 4 }) + fadeIn()) togetherWith
                slideOutHorizontally(targetOffsetX = { it })
        },
        predictivePopTransitionSpec = {
            (slideInHorizontally(initialOffsetX = { -it / 4 }) + fadeIn()) togetherWith
                slideOutHorizontally(targetOffsetX = { it })
        },
        entryProvider = entryProvider {
            AnalyticsDestination.entries.forEach { destination ->
            entry(key = destination, metadata = if (destination == AnalyticsDestination.Main) {
                ListDetailSceneStrategy.listPane(detailPlaceholder = {
                    AdaptivePanePlaceholder(stringResource(R.string.analytics_title),
                        stringResource(R.string.adaptive_analytics_placeholder))
                }) + ListDetailSceneStrategy.preferredPaneSize(width = 360.dp)
            } else ListDetailSceneStrategy.detailPane()) {
                AdaptivePaneContent {
                when (destination) {
                    AnalyticsDestination.Main -> AnalyticsMainPage(
                        uiState = uiState,
                        expressiveBlur = userSettings.expressiveBlur,
                        onRangeSelected = viewModel::setAnalyticsRange,
                        onTrendsClick = { nestedBackStack.openPane(AnalyticsDestination.Trends) },
                        onSourcesClick = { nestedBackStack.openPane(AnalyticsDestination.Sources) },
                        onBedtimeClick = { nestedBackStack.openPane(AnalyticsDestination.Bedtime) },
                        onTimeOfDayClick = { nestedBackStack.openPane(AnalyticsDestination.TimeOfDay) },
                    )

                    AnalyticsDestination.Trends -> AnalyticsTrendsPage(
                        uiState = uiState,
                        onRangeSelected = viewModel::setAnalyticsRange,
                        onCustomRange = viewModel::setCustomRange,
                        onBack = { nestedBackStack.removeLastOrNull() },
                    )

                    AnalyticsDestination.Sources -> AnalyticsBySourcePage(
                        uiState = uiState,
                        onRangeSelected = viewModel::setAnalyticsRange,
                        onCustomRange = viewModel::setCustomRange,
                        onBack = { nestedBackStack.removeLastOrNull() },
                    )

                    AnalyticsDestination.Bedtime -> AnalyticsBedtimePage(
                        uiState = uiState,
                        onBack = { nestedBackStack.removeLastOrNull() },
                    )

                    AnalyticsDestination.TimeOfDay -> AnalyticsTimeOfDayPage(
                        uiState = uiState,
                        userSettings = userSettings,
                        modelProducer = viewModel.analyticsTimeOfDayChartModelProducer,
                        onRangeSelected = viewModel::setAnalyticsRange,
                        onCustomRange = viewModel::setCustomRange,
                        onBack = { nestedBackStack.removeLastOrNull() },
                    )
                }
                }
            }
            }
        },
    )
    }
}
