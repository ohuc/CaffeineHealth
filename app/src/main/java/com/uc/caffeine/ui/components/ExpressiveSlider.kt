package com.uc.caffeine.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import kotlin.math.roundToInt

// Material 3 Expressive default (XS) slider: 16dp rounded track, 4x44dp bar handle, stop
// indicator. The larger M/L/XL track sizes are for hero controls, not form rows.

/**
 * Whole-number Material 3 Expressive slider with a haptic tick on every step and a stronger
 * bump at either end of the range.
 *
 * @param showStepMarks draw a mark per step and snap to it — only sensible for short ranges
 *   (e.g. 0–5); long ranges stay continuous so the track isn't covered in dots.
 */
@Composable
fun ExpressiveIntSlider(
    value: Int,
    onValueChange: (Int) -> Unit,
    valueRange: IntRange,
    modifier: Modifier = Modifier,
    showStepMarks: Boolean = false,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val haptics = rememberAppHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val colors = SliderDefaults.colors()

    val steps = if (showStepMarks) (valueRange.last - valueRange.first - 1).coerceAtLeast(0) else 0
    val trackRange = valueRange.first.toFloat()..valueRange.last.toFloat()
    // Controlled slider: the caller owns the value, the state only mirrors it (Material3 1.5.0
    // deprecated the value/onValueChange overload and hid the one taking thumb/track).
    val state = remember(steps, trackRange) { SliderState(value.toFloat(), steps, trackRange) }
    state.value = value.toFloat()

    Slider(
        state = state,
        onValueChange = { raw: Float ->
            val stepped = raw.roundToInt().coerceIn(valueRange.first, valueRange.last)
            // Raw drag values arrive continuously; only a change of whole step counts.
            if (stepped != value) {
                if (stepped == valueRange.first || stepped == valueRange.last) {
                    haptics.sliderEdge()
                } else {
                    haptics.sliderTick()
                }
                onValueChange(stepped)
            }
        },
        modifier = modifier,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
        interactionSource = interactionSource,
        thumb = {
            SliderDefaults.Thumb(
                interactionSource = interactionSource,
                colors = colors,
            )
        },
        track = { sliderState ->
            SliderDefaults.Track(
                sliderState = sliderState,
                colors = colors,
            )
        },
    )
}
