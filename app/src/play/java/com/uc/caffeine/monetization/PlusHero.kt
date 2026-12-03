package com.uc.caffeine.monetization

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.uc.caffeine.R
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath

internal val LocalPlusMotionEnabled = staticCompositionLocalOf { true }

/** A [Morph] between two normalized polygons as a Compose shape, scaled to the layout box. */
private class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = morph.toPath(progress).asComposePath()
        path.transform(Matrix().apply { scale(size.width, size.height) })
        return Outline.Generic(path)
    }
}

/**
 * The hero's Plus mark. On first appearance its shape springs from a circle into the 12-sided
 * cookie while it scales in: the page's one expressive entrance. Static when animations are off.
 */
@Composable
internal fun PlusHeroMark(size: Dp) {
    val motion = LocalPlusMotionEnabled.current
    var entered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val done = entered || !motion
    val progress by animateFloatAsState(if (done) 1f else 0f,
        if (motion) MaterialTheme.motionScheme.slowSpatialSpec() else snap(), label = "plus_mark_morph")
    val alpha by animateFloatAsState(if (done) 1f else 0f,
        if (motion) MaterialTheme.motionScheme.defaultEffectsSpec() else snap(), label = "plus_mark_alpha")
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie12Sided) }
    val plus = plusColors
    Box(
        Modifier.size(size).graphicsLayer {
            val scale = 0.8f + 0.2f * progress
            scaleX = scale; scaleY = scale; rotationZ = -30f * (1f - progress); this.alpha = alpha
        }.background(plus.accent, MorphShape(morph, progress.coerceIn(0f, 1f))).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        PlusCupArt(size * 0.54f, plus.onAccent, plus.pulse)
    }
}

/** "Caffeine Health" followed by the Plus badge tile: the Plus wordmark. Read as "Caffeine Health+". */
@Composable
internal fun PlusWordmark(compact: Boolean = false) {
    val tierName = stringResource(R.string.plus_tier_name)
    Row(Modifier.clearAndSetSemantics { contentDescription = tierName },
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.app_name),
            style = if (compact) MaterialTheme.typography.titleSmallEmphasized else MaterialTheme.typography.titleMediumEmphasized,
            color = MaterialTheme.colorScheme.onSurface)
        PlusBadge(size = if (compact) 18.dp else 22.dp)
    }
}

@Composable
internal fun PlusHero(chipText: String?, @StringRes subtitleRes: Int = R.string.plus_pitch_subtitle_short) {
    val compact = LocalConfiguration.current.screenHeightDp < 480 || LocalDensity.current.fontScale >= 1.5f
    val plus = plusColors
    val surface = MaterialTheme.colorScheme.surface
    // A soft Crema glow from the top of the hero into the page: the only gradient on the page.
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).drawBehind {
            drawRect(Brush.radialGradient(listOf(plus.container, surface),
                center = Offset(size.width / 2f, 0f), radius = maxOf(size.width, size.height) * 0.85f))
        }.padding(horizontal = 16.dp).padding(top = if (compact) 16.dp else 24.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!compact) {
            PlusHeroMark(if (LocalConfiguration.current.screenHeightDp < 700) 88.dp else 104.dp)
            Spacer(Modifier.height(20.dp))
        }
        PlusWordmark(compact)
        Spacer(Modifier.height(12.dp))
        Text(buildAnnotatedString {
            append(stringResource(R.string.plus_pitch_headline_1))
            withStyle(SpanStyle(color = plus.accent)) { append(stringResource(R.string.plus_pitch_headline_2)) }
            append(stringResource(R.string.plus_pitch_headline_3))
        }, style = if (compact) MaterialTheme.typography.headlineSmallEmphasized else MaterialTheme.typography.displaySmallEmphasized, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().semantics { heading() })
        Spacer(Modifier.height(12.dp))
        Text(stringResource(subtitleRes), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 420.dp))
        chipText?.let {
            Spacer(Modifier.height(16.dp))
            PlusStatusChip(it)
        }
    }
}

/**
 * The owner's header: a Crema member card with the Plus mark and wordmark, so the page reads as
 * "you're a member" rather than a receipt.
 */
@Composable
internal fun PlusOwnerHeader(subtitle: String, chipText: String?) {
    val plus = plusColors
    Surface(shape = RoundedCornerShape(32.dp), color = plus.container, contentColor = plus.onContainer) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                PlusMark(MaterialShapes.Cookie12Sided.toShape(), size = 64.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.plus_tier_name), style = MaterialTheme.typography.headlineSmallEmphasized,
                        modifier = Modifier.semantics { heading() })
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = plus.onContainer.copy(alpha = 0.85f))
                }
            }
            chipText?.let { PlusStatusChip(it, onCard = true) }
        }
    }
}

@Composable
internal fun PlusStatusChip(text: String, onCard: Boolean = false) {
    val plus = plusColors
    Surface(shape = CircleShape, color = if (onCard) plus.accent else plus.container,
        contentColor = if (onCard) plus.onAccent else plus.onContainer) {
        Text(text, style = MaterialTheme.typography.labelLargeEmphasized,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
    }
}

@Composable
internal fun PlusSectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { heading() })
}
