package com.uc.caffeine.widget

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetTileLayoutTest {

    @Test
    fun stripTileCount_prefersNamedTilesOverMoreIconOnlyTiles() {
        // #62: a 4-cell dashboard (~310dp inside) used to get three ~100dp icon-only tiles.
        val count = stripTileCount(310.dp, max = 3)
        assertEquals(2, count)
        val tileWidth = (310.dp - TileGap * (count - 1)) / count
        assertEquals(TileStyle.Inline, tileStyleFor(tileWidth, 56.dp))
    }

    @Test
    fun stripTileCount_showsThreeNamedTilesWhenTheyFit() {
        assertEquals(3, stripTileCount(InlineTileMinWidth * 3 + TileGap * 2, max = 3))
    }

    @Test
    fun stripTileCount_fallsBackToOneIconTileOnNarrowWidgets() {
        assertEquals(1, stripTileCount(100.dp, max = 3))
        assertEquals(0, stripTileCount(60.dp, max = 3))
    }

    @Test
    fun stripTileCount_neverExceedsTheDrinksAvailable() {
        assertEquals(1, stripTileCount(500.dp, max = 1))
        assertEquals(0, stripTileCount(500.dp, max = 0))
    }
}
