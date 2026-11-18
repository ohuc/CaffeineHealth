package com.uc.caffeine.data

/**
 * The app font (Settings → Look & feel), ported from HomeHealth's font themes. Every option
 * re-skins the same type scale; only the families change. Choosing anything other than
 * [DEFAULT] is part of Caffeine Health+ (`ProFeature.AdvancedAppearance`); FOSS gets it free.
 *
 * [MIXED] is the default: Montserrat keeps the brand on headings and big numbers, the narrower
 * Google Sans Flex carries titles and buttons, and Inter the reading text. Montserrat alone made
 * every row wrap on 360-384 dp Samsung windows (November 2026).
 */
enum class AppFont {
    MIXED,
    MONTSERRAT,
    INTER,
    SANS_FLEX,
    ROBOTO_FLEX,
    CLASSIC,
    SPACE_GROTESK,
    SYSTEM;

    companion object {
        val DEFAULT = MIXED

        fun fromStorage(value: String?): AppFont = entries.find { it.name == value } ?: DEFAULT
    }
}
