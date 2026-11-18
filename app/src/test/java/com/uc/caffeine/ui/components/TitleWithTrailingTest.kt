package com.uc.caffeine.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleWithTrailingTest {
    // Widths roughly as measured on a phone: "My Consumptions" ~205 dp, full Coach pill ~180 dp,
    // short pill ~120 dp, 12 dp gap.

    @Test fun wideWindowKeepsTheFullPillBesideTheTitle() {
        assertEquals(TrailingFit.Inline, chooseTrailingFit(maxWidth = 412, titleWidth = 205, gap = 12, fullWidth = 180, compactWidth = 120))
    }

    @Test fun samsungDefaultWidthSwitchesToTheShortPillOnTheSameLine() {
        assertEquals(TrailingFit.InlineCompact, chooseTrailingFit(maxWidth = 352, titleWidth = 205, gap = 12, fullWidth = 180, compactWidth = 120))
    }

    @Test fun exactFitStaysInline() {
        assertEquals(TrailingFit.Inline, chooseTrailingFit(maxWidth = 397, titleWidth = 205, gap = 12, fullWidth = 180, compactWidth = 120))
        assertEquals(TrailingFit.InlineCompact, chooseTrailingFit(maxWidth = 337, titleWidth = 205, gap = 12, fullWidth = 180, compactWidth = 120))
    }

    @Test fun largeFontsMoveThePillBelowTheTitle() {
        assertEquals(TrailingFit.Below, chooseTrailingFit(maxWidth = 328, titleWidth = 300, gap = 12, fullWidth = 260, compactWidth = 170))
    }

    @Test fun withoutAShortFormItGoesStraightBelow() {
        assertEquals(TrailingFit.Below, chooseTrailingFit(maxWidth = 352, titleWidth = 205, gap = 12, fullWidth = 180, compactWidth = null))
    }

    @Test fun emptyTrailingAlwaysFits() {
        assertEquals(TrailingFit.Inline, chooseTrailingFit(maxWidth = 300, titleWidth = 300, gap = 12, fullWidth = 0, compactWidth = null))
    }
}
