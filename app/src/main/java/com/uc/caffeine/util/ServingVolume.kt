package com.uc.caffeine.util

import com.uc.caffeine.data.model.DrinkUnit

const val ML_PER_US_FL_OZ = 29.5735

/**
 * Millilitres in one serving of a pure volume unit ("ml", "fl oz", "liter"), whatever the drink.
 * Containers (cup, can, bottle) have no fixed size, so they return null.
 */
fun fixedUnitMilliliters(unitKey: String): Double? = when (unitKey.trim().lowercase()) {
    "ml" -> 1.0
    "fl oz" -> ML_PER_US_FL_OZ
    "liter" -> 1000.0
    else -> null
}

/**
 * Millilitres in one of this unit: the stored value, or the fixed size of a pure volume unit.
 * Custom drinks saved before 3.0 stored no volume, so their "ml" servings rely on the fallback.
 */
val DrinkUnit.servingMilliliters: Double?
    get() = milliliters?.takeIf { it > 0.0 } ?: fixedUnitMilliliters(unitKey)

/**
 * The volume a logged serving adds as hydration, or null when it is unknown (solids, pills,
 * containers of unknown size, Coach doses). [unit] is the matching drink unit, when one exists.
 */
fun loggedVolumeMilliliters(quantity: Double, unitKey: String, unit: DrinkUnit?): Double? {
    val perUnit = unit?.servingMilliliters ?: fixedUnitMilliliters(unitKey) ?: return null
    return (perUnit * quantity).takeIf { it > 0.0 && it.isFinite() }
}

/**
 * The volume to store on a custom drink's serving: exact for volume units, otherwise the
 * [knownMilliliters] from a scanned pack or the drink's previous serving, if any.
 */
fun customUnitMilliliters(unitKey: String, knownMilliliters: Double?): Double? =
    fixedUnitMilliliters(unitKey) ?: knownMilliliters?.takeIf { it > 0.0 && it.isFinite() }
