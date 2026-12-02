package com.uc.caffeine.util

import com.uc.caffeine.data.model.DrinkUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServingVolumeTest {

    private fun unit(key: String, ml: Double?) =
        DrinkUnit(drinkId = 1, unitKey = key, caffeineMg = 1.0, milliliters = ml, grams = null)

    @Test
    fun customMillilitreDrinkWithoutStoredVolumeStillHasHydration() {
        // Custom drinks saved before 3.0 stored milliliters = null (#68).
        assertEquals(330.0, loggedVolumeMilliliters(330.0, "ml", unit("ml", null))!!, 0.001)
        assertEquals(500.0, loggedVolumeMilliliters(0.5, "liter", unit("liter", null))!!, 0.001)
        assertEquals(2 * ML_PER_US_FL_OZ, loggedVolumeMilliliters(2.0, "fl oz", unit("fl oz", null))!!, 0.001)
    }

    @Test
    fun storedVolumeWinsForContainers() {
        assertEquals(500.0, loggedVolumeMilliliters(2.0, "cup", unit("cup", 250.0))!!, 0.001)
    }

    @Test
    fun unknownOrSolidServingsHaveNoVolume() {
        assertNull(loggedVolumeMilliliters(1.0, "cup", unit("cup", null)))
        assertNull(loggedVolumeMilliliters(2.0, "pill", unit("pill", null)))
        assertNull(loggedVolumeMilliliters(10.0, "g", unit("g", null)))
        assertNull(loggedVolumeMilliliters(1.0, "", null)) // Coach dose
        assertNull(loggedVolumeMilliliters(0.0, "ml", null))
    }

    @Test
    fun entryWithoutPresetFallsBackToItsUnitKey() {
        assertEquals(250.0, loggedVolumeMilliliters(250.0, "ml", null)!!, 0.001)
    }

    @Test
    fun customUnitsStoreExactOrKnownVolume() {
        assertEquals(1.0, customUnitMilliliters("ml", 330.0)!!, 0.0)
        assertEquals(330.0, customUnitMilliliters("can", 330.0)!!, 0.0)
        assertNull(customUnitMilliliters("can", null))
        assertNull(customUnitMilliliters("pill", -1.0))
    }
}
