package com.uc.caffeine.monetization

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * The Caffeine Health+ signature colours ("Crema"): the warm brown and cream of the Plus app-icon
 * badge. Unlike the rest of the app these do NOT follow the palette or dynamic colour, so Plus is
 * recognisable in every theme. Use them only for Plus surfaces (mark, badge, divider pill, Plus
 * page accents, Plus sheets). Light or dark is chosen from the current surface, so the pair also
 * follows the app's own light/dark setting. Every text pair here is at least 4.5:1.
 */
@Immutable
data class PlusColors(
    /** Filled Plus accents: the badge tile, the mark's shape, the purchase button. */
    val accent: Color,
    val onAccent: Color,
    /** Tonal Plus surfaces: the divider pill, status chip, benefit icon wells, hero glow. */
    val container: Color,
    val onContainer: Color,
    /** The pulse line inside the mark, drawn on [accent]. Decorative only. */
    val pulse: Color,
)

private val PlusColorsLight = PlusColors(
    accent = Color(0xFF7E6553),
    onAccent = Color(0xFFFBF6EF),
    container = Color(0xFFF3E2D0),
    onContainer = Color(0xFF2E1F14),
    pulse = Color(0xFFE6C8A3),
)

private val PlusColorsDark = PlusColors(
    accent = Color(0xFFDDBFA0),
    onAccent = Color(0xFF2E1F14),
    container = Color(0xFF4A382B),
    onContainer = Color(0xFFF7E6D6),
    pulse = Color(0xFF7E6553),
)

/** The Plus colours for the current light/dark surface. */
val plusColors: PlusColors
    @Composable @ReadOnlyComposable
    get() = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) PlusColorsDark else PlusColorsLight
