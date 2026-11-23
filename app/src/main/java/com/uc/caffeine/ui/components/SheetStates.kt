package com.uc.caffeine.ui.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable

/**
 * Sheet state for a [androidx.compose.material3.ModalBottomSheet] that opens fully and has no
 * half-open stop. Replaces the deprecated `rememberModalBottomSheetState(skipPartiallyExpanded =
 * true)`: Material3 1.5.0 creates an anchor for every enabled value, so the partially expanded one
 * is left out explicitly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberFullHeightSheetState(
    confirmValueChange: (SheetValue) -> Boolean = { true },
): SheetState = rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    confirmValueChange = confirmValueChange,
)
