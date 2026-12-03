package com.uc.caffeine.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.uc.caffeine.R
import com.uc.caffeine.data.HomeViewMode
import com.uc.caffeine.data.MAX_RECENT_SERVINGS
import com.uc.caffeine.data.UserSettings
import com.uc.caffeine.ui.components.AdaptiveConnectedButtonGroup
import com.uc.caffeine.ui.components.ExpressiveIntSlider
import com.uc.caffeine.ui.components.SettingsPageScaffold
import com.uc.caffeine.ui.components.SettingsSwitchRow
import com.uc.caffeine.ui.components.rememberAppHaptics
import com.uc.caffeine.ui.theme.CaffeineSurfaceDefaults

/** How the Home tab behaves: its chart style, whether the chart stays pinned, and recent servings. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HomeScreenSettingsScreen(
    userSettings: UserSettings,
    onHomeViewModeChange: (HomeViewMode) -> Unit,
    onStickyHomeChartChange: (Boolean) -> Unit,
    onRecentServingsCountChange: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    val homeViewModes = listOf(
        HomeViewMode.GRAPH to stringResource(R.string.appearance_home_view_graph),
        HomeViewMode.CIRCULAR to stringResource(R.string.appearance_home_view_circular),
    )
    SettingsPageScaffold(
        title = stringResource(R.string.settings_home_screen_title),
        showBackButton = true,
        onBack = onBack,
    ) { bottomPadding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true)
                .verticalScroll(rememberScrollState())
                .padding(bottom = bottomPadding + 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ListItem(
                    content = {
                        Text(
                            text = stringResource(R.string.appearance_home_view_label),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    },
                    modifier = Modifier.clip(MaterialTheme.shapes.large),
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Rounded.DonutLarge,
                            contentDescription = null,
                        )
                    },
                    supportingContent = {
                        AdaptiveConnectedButtonGroup(
                            itemCount = homeViewModes.size,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        ) { index, shapes ->
                                val (mode, label) = homeViewModes[index]
                                ToggleButton(
                                    checked = userSettings.homeViewMode == mode,
                                    onCheckedChange = { checked ->
                                        if (checked && userSettings.homeViewMode != mode) {
                                            haptics.toggle()
                                            onHomeViewModeChange(mode)
                                        }
                                    },
                                    shapes = shapes,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                        }
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = CaffeineSurfaceDefaults.groupedListContainerColor,
                    ),
                )
            }
            SettingsSwitchRow(
                title = stringResource(R.string.appearance_sticky_chart_label),
                summary = stringResource(R.string.appearance_sticky_chart_summary),
                icon = Icons.Rounded.PushPin,
                checked = userSettings.stickyHomeChart,
                onCheckedChange = onStickyHomeChartChange,
            )
            RecentServingsCountItem(
                count = userSettings.recentServingsCount,
                onCountChange = onRecentServingsCountChange,
            )
        }
    }
}

@Composable
private fun RecentServingsCountItem(
    count: Int,
    onCountChange: (Int) -> Unit,
) {
    // Local drag state so the DataStore is written once per gesture, not on every frame.
    var displayedCount by remember(count) { mutableIntStateOf(count) }

    ListItem(
        content = {
            Text(
                text = stringResource(R.string.appearance_recent_servings_label),
                style = MaterialTheme.typography.titleMedium,
            )
        },
        modifier = Modifier.clip(MaterialTheme.shapes.large),
        leadingContent = {
            Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = null,
            )
        },
        trailingContent = {
            Text(
                text = if (displayedCount == 0) {
                    stringResource(R.string.appearance_recent_servings_off)
                } else {
                    displayedCount.toString()
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        },
        supportingContent = {
            Column(modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    text = stringResource(R.string.appearance_recent_servings_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ExpressiveIntSlider(
                    value = displayedCount,
                    onValueChange = { displayedCount = it },
                    onValueChangeFinished = {
                        if (displayedCount != count) onCountChange(displayedCount)
                    },
                    valueRange = 0..MAX_RECENT_SERVINGS,
                    showStepMarks = true,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        colors = ListItemDefaults.colors(
            containerColor = CaffeineSurfaceDefaults.groupedListContainerColor,
        ),
    )
}
