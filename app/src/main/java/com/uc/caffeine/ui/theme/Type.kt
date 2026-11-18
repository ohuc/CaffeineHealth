package com.uc.caffeine.ui.theme

import androidx.annotation.FontRes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uc.caffeine.R
import com.uc.caffeine.data.AppFont

// ── Font families ──────────────────────────────────────────────────────────────
// All bundled (res/font), so they render the same on FOSS phones without Google Play
// services. Licenses: assets/licenses/fonts-OFL.txt. Google Sans Flex, Roboto Flex and Inter
// are fonttools instances/subsets (weight axis kept; Latin, Greek, Cyrillic, Vietnamese);
// Google Sans Flex has no Cyrillic, so Russian/Ukrainian text falls back per glyph.

private val Weights = listOf(
    FontWeight.Thin, FontWeight.ExtraLight, FontWeight.Light, FontWeight.Normal, FontWeight.Medium,
    FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold, FontWeight.Black,
)

/**
 * A family from a variable (wght-axis) font, one entry per weight pinned on the axis and clamped
 * to [minWght]..[maxWght] so out-of-range requests use a real instance instead of faux bold.
 * [roundedFrom]: weights at or above it set the ROND axis to 100 (Google Sans Flex's rounded
 * terminals, as Tomato uses for its bold text).
 */
@OptIn(ExperimentalTextApi::class)
private fun variableFamily(
    @FontRes res: Int,
    minWght: Int = 100,
    maxWght: Int = 900,
    roundedFrom: FontWeight? = null,
): FontFamily = FontFamily(
    Weights.map { weight ->
        val wght = weight.weight.coerceIn(minWght, maxWght).toFloat()
        val settings = if (roundedFrom != null && weight >= roundedFrom) {
            FontVariation.Settings(FontVariation.weight(wght.toInt()), FontVariation.Setting("ROND", 100f))
        } else {
            FontVariation.Settings(FontVariation.weight(wght.toInt()))
        }
        Font(res, weight = weight, variationSettings = settings)
    },
)

val MontserratFamily = variableFamily(R.font.montserrat_variable)
val InterFamily = variableFamily(R.font.inter)
val SansFlexFamily = variableFamily(R.font.google_sans_flex, roundedFrom = FontWeight.SemiBold)
val RobotoFlexFamily = variableFamily(R.font.roboto_flex)
val SpaceGroteskFamily = variableFamily(R.font.space_grotesk, minWght = 300, maxWght = 700)
/** Single weight: never ask it for bold (see [AppFont.CLASSIC] in [fontRolesFor]). */
val InstrumentSerifFamily = FontFamily(Font(R.font.instrument_serif, weight = FontWeight.Normal))

/** Which family each part of the type scale uses for a font choice. */
internal data class FontRoles(
    val display: FontFamily,
    val headline: FontFamily,
    val title: FontFamily,
    val body: FontFamily,
    val label: FontFamily,
    /** Forces one weight on display/headline (single-weight serif). */
    val headingWeight: FontWeight? = null,
) {
    val families: Set<FontFamily> get() = setOf(display, headline, title, body, label)
}

private fun single(family: FontFamily) = FontRoles(family, family, family, family, family)

internal fun fontRolesFor(font: AppFont): FontRoles = when (font) {
    // Brand headings, compact titles/buttons, very readable body.
    AppFont.MIXED -> FontRoles(
        display = MontserratFamily,
        headline = MontserratFamily,
        title = SansFlexFamily,
        body = InterFamily,
        label = SansFlexFamily,
    )
    AppFont.MONTSERRAT -> single(MontserratFamily)
    AppFont.INTER -> single(InterFamily)
    AppFont.SANS_FLEX -> single(SansFlexFamily)
    AppFont.ROBOTO_FLEX -> single(RobotoFlexFamily)
    AppFont.CLASSIC -> FontRoles(
        display = InstrumentSerifFamily,
        headline = InstrumentSerifFamily,
        title = MontserratFamily,
        body = MontserratFamily,
        label = MontserratFamily,
        headingWeight = FontWeight.Normal,
    )
    AppFont.SPACE_GROTESK -> single(SpaceGroteskFamily)
    AppFont.SYSTEM -> single(FontFamily.Default)
}

// ── Type scale ─────────────────────────────────────────────────────────────────
// Sizes and weights are the same for every font; only the families change.

private val BaseScale = Typography(
    displayLarge   = TextStyle(fontWeight = FontWeight.Bold,     fontSize = 57.sp, lineHeight = 64.sp),
    displayMedium  = TextStyle(fontWeight = FontWeight.Bold,     fontSize = 45.sp, lineHeight = 52.sp),
    displaySmall   = TextStyle(fontWeight = FontWeight.Bold,     fontSize = 36.sp, lineHeight = 44.sp),
    headlineLarge  = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 36.sp),
    headlineSmall  = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge     = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium    = TextStyle(fontWeight = FontWeight.Medium,   fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall     = TextStyle(fontWeight = FontWeight.Medium,   fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge      = TextStyle(fontWeight = FontWeight.Normal,   fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.5.sp),
    bodyMedium     = TextStyle(fontWeight = FontWeight.Normal,   fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall      = TextStyle(fontWeight = FontWeight.Normal,   fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge     = TextStyle(fontWeight = FontWeight.Medium,   fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium    = TextStyle(fontWeight = FontWeight.Medium,   fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall     = TextStyle(fontWeight = FontWeight.Medium,   fontSize = 11.sp, lineHeight = 16.sp),
)

// Narrow phones (many Samsungs report 360-384 dp at their default display size, where Pixels
// report 412 dp+) get the same layout with ~7% less horizontal room, so every row wraps sooner
// and the app reads as "zoomed in". Below this width the reading and heading roles step down
// one notch (still in sp, so the user's font size setting is honoured) and bodyLarge loses most
// of its extra tracking. Labels keep their size: they sit on buttons.
val CompactTypographyMaxWidth = 400.dp

private val CompactScale = BaseScale.copy(
    displayLarge   = BaseScale.displayLarge.copy(fontSize = 52.sp, lineHeight = 60.sp),
    displayMedium  = BaseScale.displayMedium.copy(fontSize = 42.sp, lineHeight = 48.sp),
    displaySmall   = BaseScale.displaySmall.copy(fontSize = 33.sp, lineHeight = 40.sp),
    headlineLarge  = BaseScale.headlineLarge.copy(fontSize = 30.sp, lineHeight = 36.sp),
    headlineMedium = BaseScale.headlineMedium.copy(fontSize = 26.sp, lineHeight = 32.sp),
    headlineSmall  = BaseScale.headlineSmall.copy(fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge     = BaseScale.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium    = BaseScale.titleMedium.copy(fontSize = 15.sp, lineHeight = 22.sp),
    titleSmall     = BaseScale.titleSmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
    bodyLarge      = BaseScale.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = 0.15.sp),
    bodyMedium     = BaseScale.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
)

private fun Typography.withRoles(roles: FontRoles): Typography = copy(
    displayLarge = displayLarge.copy(fontFamily = roles.display),
    displayMedium = displayMedium.copy(fontFamily = roles.display),
    displaySmall = displaySmall.copy(fontFamily = roles.display),
    headlineLarge = headlineLarge.copy(fontFamily = roles.headline),
    headlineMedium = headlineMedium.copy(fontFamily = roles.headline),
    headlineSmall = headlineSmall.copy(fontFamily = roles.headline),
    titleLarge = titleLarge.copy(fontFamily = roles.title),
    titleMedium = titleMedium.copy(fontFamily = roles.title),
    titleSmall = titleSmall.copy(fontFamily = roles.title),
    bodyLarge = bodyLarge.copy(fontFamily = roles.body),
    bodyMedium = bodyMedium.copy(fontFamily = roles.body),
    bodySmall = bodySmall.copy(fontFamily = roles.body),
    labelLarge = labelLarge.copy(fontFamily = roles.label),
    labelMedium = labelMedium.copy(fontFamily = roles.label),
    labelSmall = labelSmall.copy(fontFamily = roles.label),
)

// M3 Expressive emphasized roles: same metrics with a heavier weight. Without these overrides
// the library defaults silently fall back to Roboto.
private fun Typography.withEmphasizedRoles() = copy(
    displayLargeEmphasized   = displayLarge,
    displayMediumEmphasized  = displayMedium,
    displaySmallEmphasized   = displaySmall,
    headlineLargeEmphasized  = headlineLarge.copy(fontWeight = FontWeight.Bold),
    headlineMediumEmphasized = headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmallEmphasized  = headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLargeEmphasized     = titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMediumEmphasized    = titleMedium.copy(fontWeight = FontWeight.Bold),
    titleSmallEmphasized     = titleSmall.copy(fontWeight = FontWeight.SemiBold),
    bodyLargeEmphasized      = bodyLarge.copy(fontWeight = FontWeight.SemiBold),
    bodyMediumEmphasized     = bodyMedium.copy(fontWeight = FontWeight.SemiBold),
    bodySmallEmphasized      = bodySmall.copy(fontWeight = FontWeight.SemiBold),
    labelLargeEmphasized     = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    labelMediumEmphasized    = labelMedium.copy(fontWeight = FontWeight.SemiBold),
    labelSmallEmphasized     = labelSmall.copy(fontWeight = FontWeight.SemiBold),
)

private fun Typography.withHeadingWeight(weight: FontWeight?): Typography = if (weight == null) this else copy(
    displayLarge = displayLarge.copy(fontWeight = weight),
    displayMedium = displayMedium.copy(fontWeight = weight),
    displaySmall = displaySmall.copy(fontWeight = weight),
    headlineLarge = headlineLarge.copy(fontWeight = weight),
    headlineMedium = headlineMedium.copy(fontWeight = weight),
    headlineSmall = headlineSmall.copy(fontWeight = weight),
    displayLargeEmphasized = displayLargeEmphasized.copy(fontWeight = weight),
    displayMediumEmphasized = displayMediumEmphasized.copy(fontWeight = weight),
    displaySmallEmphasized = displaySmallEmphasized.copy(fontWeight = weight),
    headlineLargeEmphasized = headlineLargeEmphasized.copy(fontWeight = weight),
    headlineMediumEmphasized = headlineMediumEmphasized.copy(fontWeight = weight),
    headlineSmallEmphasized = headlineSmallEmphasized.copy(fontWeight = weight),
)

private val typographyCache = HashMap<Pair<AppFont, Boolean>, Typography>()

/** The full type scale for [font]; [compact] selects the narrow-window scale. */
fun typographyFor(font: AppFont, compact: Boolean = false): Typography =
    synchronized(typographyCache) {
        typographyCache.getOrPut(font to compact) {
            val roles = fontRolesFor(font)
            (if (compact) CompactScale else BaseScale)
                .withRoles(roles)
                .withEmphasizedRoles()
                .withHeadingWeight(roles.headingWeight)
        }
    }

/** Whether a window of this width uses the compact scale (see [CompactTypographyMaxWidth]). */
fun isCompactTypographyWidth(width: Dp): Boolean = width < CompactTypographyMaxWidth

/** The default font's type scale, for previews and code outside [CaffeineTheme]. */
val Typography: Typography get() = typographyFor(AppFont.DEFAULT)
