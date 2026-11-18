package com.uc.caffeine.ui.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.uc.caffeine.data.AppFont
import com.uc.caffeine.ui.screens.homeChartHeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CompactTypographyTest {
    @Test
    fun `pixel width keeps the regular scale and samsung widths get the compact one`() {
        assertFalse(isCompactTypographyWidth(412.dp))
        assertFalse(isCompactTypographyWidth(400.dp))
        assertTrue(isCompactTypographyWidth(384.dp))
        assertTrue(isCompactTypographyWidth(360.dp))
    }

    @Test
    fun `compact scale shrinks reading text but not button labels`() {
        val regular = typographyFor(AppFont.DEFAULT)
        val compact = typographyFor(AppFont.DEFAULT, compact = true)
        assertTrue(compact.bodyMedium.fontSize.value < regular.bodyMedium.fontSize.value)
        assertTrue(compact.titleMediumEmphasized.fontSize.value < regular.titleMediumEmphasized.fontSize.value)
        assertEquals(regular.labelLarge.fontSize, compact.labelLarge.fontSize)
    }

    @Test
    fun `mixed puts Montserrat on headings, Sans Flex on titles and labels, Inter on body`() {
        val t = typographyFor(AppFont.MIXED)
        assertSame(MontserratFamily, t.displaySmallEmphasized.fontFamily)
        assertSame(MontserratFamily, t.headlineSmall.fontFamily)
        assertSame(SansFlexFamily, t.titleMediumEmphasized.fontFamily)
        assertSame(SansFlexFamily, t.labelLarge.fontFamily)
        assertSame(InterFamily, t.bodyMedium.fontFamily)
        assertSame(InterFamily, t.bodyLargeEmphasized.fontFamily)
    }

    @Test
    fun `every font sets a family on every slot so nothing falls back to Roboto`() {
        AppFont.entries.forEach { font ->
            val t = typographyFor(font)
            listOf(
                t.displayLarge, t.headlineSmallEmphasized, t.titleMedium, t.bodyLarge, t.labelSmall,
                t.bodyMediumEmphasized, t.labelLargeEmphasized,
            ).forEach { style -> assertTrue("$font", style.fontFamily != null) }
        }
        assertSame(FontFamily.Default, typographyFor(AppFont.SYSTEM).bodyMedium.fontFamily)
    }

    @Test
    fun `classic never asks the single-weight serif for bold`() {
        val t = typographyFor(AppFont.CLASSIC)
        assertSame(InstrumentSerifFamily, t.headlineSmallEmphasized.fontFamily)
        assertEquals(FontWeight.Normal, t.headlineSmallEmphasized.fontWeight)
        assertEquals(FontWeight.Normal, t.displaySmallEmphasized.fontWeight)
        assertSame(MontserratFamily, t.bodyMedium.fontFamily)
    }

    @Test
    fun `stored font names round-trip and unknown values use the default`() {
        AppFont.entries.forEach { assertEquals(it, AppFont.fromStorage(it.name)) }
        assertEquals(AppFont.MIXED, AppFont.fromStorage(null))
        assertEquals(AppFont.MIXED, AppFont.fromStorage("COMIC_SANS"))
    }

    @Test
    fun `home chart shortens on short windows only`() {
        assertEquals(300f, homeChartHeight(917.dp).value, 0.01f)
        assertEquals(300f, homeChartHeight(0.dp).value, 0.01f)
        assertTrue(homeChartHeight(832.dp).value in 280f..290f)
        assertEquals(260f, homeChartHeight(600.dp).value, 0.01f)
    }
}
