package com.uc.caffeine.util

import com.uc.caffeine.data.model.DrinkUnit
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gram servings for powders and leaves (#61), and how the picker steps and converts between units. */
class ServingUnitsTest {

    @Test
    fun catalog_everyWeighedSpoonScoopOrTeabagAlsoOffersGrams() {
        val catalog = JSONObject(File("src/main/assets/consumable_items.json").readText())
        val missing = mutableListOf<String>()
        val mismatched = mutableListOf<String>()

        catalog.keys().forEach { itemId ->
            val units = catalog.getJSONObject(itemId).getJSONArray("units")
            val all = (0 until units.length()).map(units::getJSONObject)
                .filterNot { it.optBoolean("archived", false) }
            val gram = all.firstOrNull { it.getString("unit_text_key") == "g" }
            all.filter { unit ->
                unit.getString("unit_text_key") in WeighedMeasureKeys &&
                    !unit.isNull("grams") && unit.getDouble("grams") > 0.0
            }.forEach { measure ->
                if (gram == null) {
                    missing += itemId
                } else {
                    val expected = measure.getDouble("caffeine_content") / measure.getDouble("grams")
                    val actual = gram.getDouble("caffeine_content")
                    // The gram figure comes from the spoon's own weight, so the two must agree.
                    if (kotlin.math.abs(actual - expected) > expected * 0.05 + 0.01) {
                        mismatched += "$itemId ($actual mg/g vs $expected)"
                    }
                }
            }
        }

        assertEquals("presets without a gram unit", emptyList<String>(), missing.distinct())
        assertEquals("gram units out of line with the spoon weight", emptyList<String>(), mismatched)
    }

    @Test
    fun catalog_instantCoffeeAndMatchaCanBeLoggedInGrams() {
        val catalog = JSONObject(File("src/main/assets/consumable_items.json").readText())
        listOf("instant-coffee", "matcha-tea").forEach { itemId ->
            val units = catalog.getJSONObject(itemId).getJSONArray("units")
            val gram = (0 until units.length()).map(units::getJSONObject)
                .firstOrNull { it.getString("unit_text_key") == "g" }
            assertNotNull("$itemId has no gram unit", gram)
            assertEquals(1.0, gram!!.getDouble("grams"), 0.0)
        }
    }

    @Test
    fun gramStep_followsHowConcentratedTheGramIs() {
        // Chocolate keeps the coarse steps it always had.
        assertEquals(5.0, quantityStepFor("g", unitCaffeineMg = 0.8), 0.0)
        assertEquals(listOf(10.0, 25.0, 50.0, 100.0), quickPickQuantitiesFor("g", unitCaffeineMg = 0.8))
        // Instant coffee and matcha (~30 mg per gram) are spooned a gram or two at a time.
        assertEquals(0.5, quantityStepFor("g", unitCaffeineMg = 31.7), 0.0)
        assertEquals(listOf(1.0, 2.0, 3.0, 5.0), quickPickQuantitiesFor("g", unitCaffeineMg = 31.7))
        // Pure caffeine powder: smallest step, and no one-tap amounts.
        assertEquals(MIN_SERVING_QUANTITY, quantityStepFor("g", unitCaffeineMg = 1000.0), 0.0)
        assertEquals(emptyList<Double>(), quickPickQuantitiesFor("g", unitCaffeineMg = 1000.0))
        // Other units are unaffected.
        assertEquals(10.0, quantityStepFor("ml", unitCaffeineMg = 0.4), 0.0)
        assertEquals(1.0, quantityStepFor("teaspoon", unitCaffeineMg = 57.0), 0.0)
    }

    @Test
    fun switchingBetweenSpoonsAndGrams_keepsTheSameAmount() {
        val teaspoon = unit("teaspoon", caffeineMg = 57.0, grams = 1.8)
        val gram = unit("g", caffeineMg = 31.67, grams = 1.0)

        assertEquals(1.8, convertServingQuantity(1.0, from = teaspoon, to = gram), 1e-9)
        assertEquals(3.6, convertServingQuantity(2.0, from = teaspoon, to = gram), 1e-9)
        assertEquals(2.0, convertServingQuantity(3.6, from = gram, to = teaspoon), 1e-9)
        // Spoon counts snap to quarters.
        assertEquals(2.75, convertServingQuantity(5.0, from = gram, to = teaspoon), 1e-9)
    }

    @Test
    fun switchingBetweenServingsAndMillilitres_keepsTheSameVolume() {
        val cup = unit("cup", caffeineMg = 95.0, milliliters = 240.0)
        val ml = unit("ml", caffeineMg = 0.4, milliliters = 1.0)

        assertEquals(240.0, convertServingQuantity(1.0, from = cup, to = ml), 1e-9)
        assertEquals(1.5, convertServingQuantity(360.0, from = ml, to = cup), 1e-9)
    }

    @Test
    fun switchingBetweenUnrelatedUnits_keepsTheCount() {
        val pod = unit("pod", caffeineMg = 80.0, grams = 8.0)
        val cup = unit("cup", caffeineMg = 95.0, milliliters = 240.0)

        assertEquals(2.0, convertServingQuantity(2.0, from = pod, to = cup), 0.0)
        // A gram unit without a weight on the other side can't be converted either.
        assertEquals(2.0, convertServingQuantity(2.0, from = cup, to = unit("g", 0.8, grams = 1.0)), 0.0)
    }

    @Test
    fun convertedQuantity_neverDropsBelowTheSmallestServing() {
        val teaspoon = unit("teaspoon", caffeineMg = 57.0, grams = 1.8)
        val gram = unit("g", caffeineMg = 31.67, grams = 1.0)

        assertTrue(convertServingQuantity(0.25, from = gram, to = teaspoon) >= MIN_SERVING_QUANTITY)
    }

    @Test
    fun unitButtonLabel_capitalisesWordsButNotSymbols() {
        assertEquals("Cup (large)", formatUnitButtonLabel("cup(large)"))
        assertEquals("Teaspoon", formatUnitButtonLabel("teaspoon"))
        assertEquals("g", formatUnitButtonLabel("g"))
        assertEquals("ml", formatUnitButtonLabel("ml"))
        assertEquals("fl oz", formatUnitButtonLabel("fl oz"))
    }

    private fun unit(
        key: String,
        caffeineMg: Double,
        grams: Double? = null,
        milliliters: Double? = null,
    ) = DrinkUnit(
        drinkId = 1,
        unitKey = key,
        caffeineMg = caffeineMg,
        milliliters = milliliters,
        grams = grams,
    )

    private companion object {
        val WeighedMeasureKeys = setOf("teaspoon", "tablespoon", "scoop", "teabag")
    }
}
