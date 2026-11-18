package com.uc.caffeine.ui.components

/** For each original index: (position inside its row, number of options in that row). */
internal fun connectedButtonPositions(rows: List<IntRange>, itemCount: Int): List<Pair<Int, Int>> {
    val positions = MutableList(itemCount) { 0 to 1 }
    rows.forEach { row ->
        row.forEachIndexed { position, item -> positions[item] = position to row.count() }
    }
    return positions
}

/**
 * Consecutive options that can share equal-width cells without wrapping their preferred content.
 *
 * Uses as few rows as a greedy fill would, but evens them out: five options that need two rows
 * become 3 + 2 rather than 4 + 1, so a narrow window (360-384 dp on many Samsung phones) and a
 * Pixel-width window both get a balanced grid instead of one stranded full-width button.
 */
internal fun packConnectedButtonRows(
    preferredWidths: List<Int>,
    availableWidth: Int,
    spacing: Int,
): List<IntRange> {
    require(availableWidth >= 0)
    require(spacing >= 0)
    require(preferredWidths.all { it >= 0 })
    val greedy = packRows(preferredWidths, availableWidth, spacing, maxPerRow = Int.MAX_VALUE)
    if (greedy.size <= 1) return greedy
    val longestRow = greedy.maxOf { it.count() }
    val evenShare = (preferredWidths.size + greedy.size - 1) / greedy.size
    for (cap in evenShare until longestRow) {
        val rows = packRows(preferredWidths, availableWidth, spacing, maxPerRow = cap)
        if (rows.size <= greedy.size) return rows
    }
    return greedy
}

private fun packRows(
    preferredWidths: List<Int>,
    availableWidth: Int,
    spacing: Int,
    maxPerRow: Int,
): List<IntRange> {
    val rows = mutableListOf<IntRange>()
    var start = 0
    while (start < preferredWidths.size) {
        var end = start
        var widest = preferredWidths[start]
        while (end + 1 < preferredWidths.size && end - start + 1 < maxPerRow) {
            val nextWidest = maxOf(widest, preferredWidths[end + 1])
            val count = end - start + 2
            val requiredWidth = nextWidest.toLong() * count + spacing.toLong() * (count - 1)
            if (requiredWidth > availableWidth) break
            widest = nextWidest
            end++
        }
        rows += start..end
        start = end + 1
    }
    return rows
}
