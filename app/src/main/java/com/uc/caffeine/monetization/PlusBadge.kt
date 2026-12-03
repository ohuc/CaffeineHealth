package com.uc.caffeine.monetization

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.uc.caffeine.R

/**
 * The Caffeine Health+ badge: a rounded tile with the thick plus, in the fixed Plus ("Crema")
 * colours so it reads as the same mark in every palette. Used where space is small (divider pill,
 * locked Coach chip, wordmark, sheet corners).
 */
@Composable
fun PlusBadge(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    containerColor: Color = plusColors.accent,
    contentColor: Color = plusColors.onAccent,
) {
    Box(
        modifier = modifier
            .size(size)
            .background(containerColor, RoundedCornerShape(size * 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_plus_glyph),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(size * 0.62f),
        )
    }
}

/**
 * The full Caffeine Health+ mark: the Pulse Cup from the Plus app icon on a filled Plus shape.
 * Used where Plus introduces itself (Plus page hero, owner header, feature sheets). Decorative:
 * callers provide the spoken label.
 */
@Composable
fun PlusMark(
    shape: Shape,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    containerColor: Color = plusColors.accent,
    cupColor: Color = plusColors.onAccent,
    pulseColor: Color = plusColors.pulse,
) {
    Box(modifier.size(size).background(containerColor, shape), contentAlignment = Alignment.Center) {
        PlusCupArt(size * 0.56f, cupColor, pulseColor)
    }
}

/** The two-tone Pulse Cup on its own, for placing on a shape the caller draws. */
@Composable
fun PlusCupArt(size: Dp, cupColor: Color = plusColors.onAccent, pulseColor: Color = plusColors.pulse) {
    Box(Modifier.size(size)) {
        Icon(painterResource(R.drawable.ic_plus_cup), null, Modifier.size(size), tint = cupColor)
        Icon(painterResource(R.drawable.ic_plus_cup_pulse), null, Modifier.size(size), tint = pulseColor)
    }
}
