package com.uc.caffeine.widget

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.color.ColorProvider
import androidx.glance.material3.ColorProviders
import androidx.glance.unit.ColorProvider
import com.uc.caffeine.R
import com.uc.caffeine.data.AppColorPalette
import com.uc.caffeine.ui.theme.colorSchemeForPalette

/**
 * The tonal surface roles Glance's [androidx.glance.color.ColorProviders] doesn't carry. Every entry
 * flips between day and night in the launcher without waking the app: either a day/night pair of
 * fixed colors ([fromSchemes]) or a night-qualified color resource ([systemDynamic]).
 */
internal class WidgetPalette(
    val background: ColorProvider,
    val tile: ColorProvider,
    val iconContainer: ColorProvider,
    val onIconContainer: ColorProvider,
    val accent: ColorProvider,
    val onAccent: ColorProvider,
    val text: ColorProvider,
    val textMuted: ColorProvider,
    val divider: ColorProvider,
    val ringTrack: ColorProvider,
    val warning: ColorProvider,
    val danger: ColorProvider,
) {
    companion object {
        fun fromSchemes(light: ColorScheme, dark: ColorScheme): WidgetPalette {
            fun pair(role: (ColorScheme) -> Color) = ColorProvider(day = role(light), night = role(dark))
            return WidgetPalette(
                background = pair { it.surfaceContainer },
                tile = pair { it.surfaceContainerHighest },
                iconContainer = pair { it.primaryContainer },
                onIconContainer = pair { it.onPrimaryContainer },
                accent = pair { it.primary },
                onAccent = pair { it.onPrimary },
                text = pair { it.onSurface },
                textMuted = pair { it.onSurfaceVariant },
                divider = pair { it.outlineVariant },
                ringTrack = pair { it.surfaceVariant },
                warning = pair { it.tertiary },
                danger = pair { it.error },
            )
        }

        /**
         * Android 14+ dynamic color as the system's own tokens (`res/values-v34`), resolved by the
         * launcher. Baked RGB values (the [fromSchemes] path) were a snapshot from the last render:
         * they went stale after a wallpaper or theme change and could differ from what the launcher
         * and other widgets were showing (#65).
         *
         * `ColorProvider(@ColorRes)` is library-group restricted because a resource color can be
         * resolved in the app process rather than the launcher's. On API 31+ Glance hands the
         * resource ID to the RemoteViews (background, text and image tint translators), so the
         * launcher resolves it — the same path Glance's own `DynamicThemeColorProviders` uses.
         * Only called on API 34+. Recheck when bumping Glance.
         */
        @SuppressLint("RestrictedApi")
        fun systemDynamic(): WidgetPalette = WidgetPalette(
            background = ColorProvider(R.color.widget_dynamic_background),
            tile = ColorProvider(R.color.widget_dynamic_tile),
            iconContainer = ColorProvider(R.color.widget_dynamic_icon_container),
            onIconContainer = ColorProvider(R.color.widget_dynamic_on_icon_container),
            accent = ColorProvider(R.color.widget_dynamic_accent),
            onAccent = ColorProvider(R.color.widget_dynamic_on_accent),
            text = ColorProvider(R.color.widget_dynamic_text),
            textMuted = ColorProvider(R.color.widget_dynamic_text_muted),
            divider = ColorProvider(R.color.widget_dynamic_divider),
            ringTrack = ColorProvider(R.color.widget_dynamic_ring_track),
            warning = ColorProvider(R.color.widget_dynamic_warning),
            danger = ColorProvider(R.color.widget_dynamic_danger),
        )
    }
}

internal val LocalWidgetPalette = staticCompositionLocalOf<WidgetPalette> {
    error("WidgetPalette is provided by WidgetTheme")
}

/** Follows the in-app color palette (Settings → Appearance), including dynamic color. */
@Composable
internal fun WidgetTheme(colorPalette: AppColorPalette, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val (light, dark) = remember(colorPalette) { resolveWidgetColorSchemes(context, colorPalette) }
    val palette = remember(colorPalette, light, dark) {
        if (colorPalette == AppColorPalette.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            WidgetPalette.systemDynamic()
        } else {
            WidgetPalette.fromSchemes(light, dark)
        }
    }
    CompositionLocalProvider(LocalWidgetPalette provides palette) {
        GlanceTheme(colors = ColorProviders(light = light, dark = dark), content = content)
    }
}

private fun resolveWidgetColorSchemes(
    context: Context,
    colorPalette: AppColorPalette,
): Pair<ColorScheme, ColorScheme> =
    if (colorPalette == AppColorPalette.DYNAMIC) {
        dynamicLightColorScheme(context) to dynamicDarkColorScheme(context)
    } else {
        colorSchemeForPalette(colorPalette, darkTheme = false) to
            colorSchemeForPalette(colorPalette, darkTheme = true)
    }

/** Shorthand so call sites read `palette.accent` rather than `LocalWidgetPalette.current.accent`. */
internal val widgetPalette: WidgetPalette
    @Composable get() = LocalWidgetPalette.current
