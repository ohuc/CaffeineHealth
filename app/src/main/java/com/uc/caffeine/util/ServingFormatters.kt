package com.uc.caffeine.util

import com.uc.caffeine.data.model.ConsumptionEntry
import com.uc.caffeine.data.model.DrinkPreset
import com.uc.caffeine.data.model.DrinkUnit
import java.text.DecimalFormat
import kotlin.math.abs
import kotlin.math.roundToInt

fun formatUnitLabel(unitKey: String): String {
    return unitKey.replace("(", " (")
}

/**
 * Unit label for standalone UI like the unit picker ("Cup (large)"), where lowercase looks off.
 * Unit symbols keep their case: "g" is grams, "G" would not be.
 */
fun formatUnitButtonLabel(unitKey: String): String {
    if (unitKey in UnitSymbols) return unitKey
    return formatUnitLabel(unitKey).replaceFirstChar { it.titlecase() }
}

private val UnitSymbols = setOf("g", "ml", "fl oz")

// Renders a possibly-fractional quantity without a trailing ".0" for whole numbers.
// 1.0 -> "1", 1.5 -> "1.5", 30.0 -> "30", 12.25 -> "12.25"
fun formatQuantity(quantity: Double): String {
    return DecimalFormat("0.##").format(quantity)
}

fun formatServingSummary(
    quantity: Double,
    unitKey: String,
): String {
    val safeQuantity = quantity.coerceAtLeast(MIN_SERVING_QUANTITY)
    val label = pluralizeUnitKey(unitKey, safeQuantity)
    return "${formatQuantity(safeQuantity)} ${formatUnitLabel(label)}"
}

fun calculateServingTotalCaffeine(
    quantity: Double,
    unitCaffeineMg: Double,
): Int {
    return (quantity.coerceAtLeast(MIN_SERVING_QUANTITY) * unitCaffeineMg).roundToInt()
}

/** Builds the log entry for [quantity] × [unit] of a catalog or custom [preset]. */
fun buildPresetConsumptionEntry(
    preset: DrinkPreset,
    quantity: Double,
    unit: DrinkUnit,
    startedAtMillis: Long,
    durationMinutes: Int,
    drinkName: String = preset.name,
): ConsumptionEntry {
    val safeQuantity = quantity.coerceAtLeast(MIN_SERVING_QUANTITY)
    return ConsumptionEntry(
        drinkName = drinkName,
        caffeineMg = calculateServingTotalCaffeine(safeQuantity, unit.caffeineMg),
        emoji = preset.emoji,
        presetItemId = preset.itemId,
        quantity = safeQuantity,
        unitKey = unit.unitKey,
        unitCaffeineMg = unit.caffeineMg,
        imageName = preset.imageName,
        absorptionRate = preset.absorptionRate,
        startedAtMillis = startedAtMillis,
        durationMinutes = durationMinutes.coerceAtLeast(1),
    )
}

fun formatCaffeineAmount(value: Double): String {
    val formatter = when {
        abs(value) < 1.0 -> DecimalFormat("0.##")
        abs(value - value.roundToInt()) < 0.001 -> DecimalFormat("0")
        else -> DecimalFormat("0.#")
    }
    return formatter.format(value)
}

fun findMatchingUnit(
    units: List<DrinkUnit>,
    unitKey: String,
    unitCaffeineMg: Double,
): DrinkUnit? {
    return units.firstOrNull { it.unitKey == unitKey }
        ?: units.firstOrNull { abs(it.caffeineMg - unitCaffeineMg) < 0.001 }
        ?: units.firstOrNull { it.isDefault }
        ?: units.firstOrNull()
}

// Smallest serving we allow; also the floor the stepper decrements to.
const val MIN_SERVING_QUANTITY = 0.25

// How much the +/- stepper moves per tap, tuned per unit so volume/weight units
// don't require hundreds of taps (issue: "click 330 times to input a small drink").
// Grams depend on what is weighed: a bar of chocolate (under 1 mg/g) moves 5 g at a time,
// instant coffee or matcha (~30 mg/g, #61) half a gram, pure caffeine powder the smallest step.
fun quantityStepFor(unitKey: String, unitCaffeineMg: Double = 0.0): Double = when (unitKey) {
    "ml" -> 10.0
    "g" -> when (gramStrength(unitCaffeineMg)) {
        GramStrength.Food -> 5.0
        GramStrength.Powder -> 0.5
        GramStrength.Concentrate -> MIN_SERVING_QUANTITY
    }
    "liter" -> 1.0
    else -> 1.0
}

// One-tap "classic size" shortcuts shown beneath the stepper for volume/weight units.
// Concentrates get none: one tap should never log a gram of pure caffeine.
fun quickPickQuantitiesFor(unitKey: String, unitCaffeineMg: Double = 0.0): List<Double> = when (unitKey) {
    "ml" -> listOf(100.0, 250.0, 330.0, 500.0)
    "g" -> when (gramStrength(unitCaffeineMg)) {
        GramStrength.Food -> listOf(10.0, 25.0, 50.0, 100.0)
        GramStrength.Powder -> listOf(1.0, 2.0, 3.0, 5.0)
        GramStrength.Concentrate -> emptyList()
    }
    else -> emptyList()
}

private enum class GramStrength { Food, Powder, Concentrate }

private fun gramStrength(caffeineMgPerGram: Double): GramStrength = when {
    caffeineMgPerGram >= 100.0 -> GramStrength.Concentrate
    caffeineMgPerGram >= 5.0 -> GramStrength.Powder
    else -> GramStrength.Food
}

/**
 * The quantity of [to] that matches [quantity] of [from], so switching units in the picker keeps the
 * amount: 1 teaspoon of instant coffee becomes 1.8 g, 1 cup becomes 240 ml. Only conversions to or
 * from "g"/"ml" through the other unit's catalog weight/volume are known; anything else keeps the count.
 * Grams and millilitres round to 0.1, servings to the nearest quarter.
 */
fun convertServingQuantity(quantity: Double, from: DrinkUnit, to: DrinkUnit): Double {
    if (from.unitKey == to.unitKey) return quantity
    val converted = when {
        to.unitKey == "g" && from.unitKey != "g" -> from.grams.positiveOrNull()?.let { quantity * it }
        from.unitKey == "g" && to.unitKey != "g" -> to.grams.positiveOrNull()?.let { quantity / it }
        to.unitKey == "ml" && from.unitKey != "ml" -> from.milliliters.positiveOrNull()?.let { quantity * it }
        from.unitKey == "ml" && to.unitKey != "ml" -> to.milliliters.positiveOrNull()?.let { quantity / it }
        else -> null
    } ?: return quantity
    val rounded = if (to.unitKey == "g" || to.unitKey == "ml") {
        (converted * 10).roundToInt() / 10.0
    } else {
        (converted * 4).roundToInt() / 4.0
    }
    return rounded.coerceAtLeast(MIN_SERVING_QUANTITY)
}

private fun Double?.positiveOrNull(): Double? = this?.takeIf { it > 0.0 }

private fun pluralizeUnitKey(
    unitKey: String,
    quantity: Double,
): String {
    if (quantity == 1.0) return unitKey

    val suffix = unitKey.substringAfter('(', missingDelimiterValue = "")
    val base = unitKey.substringBefore('(')

    val pluralBase = when (base) {
        "g" -> "g"
        "ml" -> "ml"
        "fl oz" -> "fl oz"
        "piece" -> "pieces"
        "gummy" -> "gummies"
        else -> "${base}s"
    }

    return if (suffix.isEmpty()) {
        pluralBase
    } else {
        "$pluralBase($suffix"
    }
}
