package dev.vmikk.eventtracker.domain.model

/**
 * Curated ARGB colors offered for event types (Material 500-ish tones that work on light and dark surfaces).
 * Users may also pick a custom color; stored colors are not restricted to this list.
 */
object EventTypePalette {
    val colors: List<Int> = listOf(
        0xFFE53935.toInt(), // red
        0xFFD81B60.toInt(), // pink
        0xFF8E24AA.toInt(), // purple
        0xFF5E35B1.toInt(), // deep purple
        0xFF3949AB.toInt(), // indigo
        0xFF1E88E5.toInt(), // blue
        0xFF039BE5.toInt(), // light blue
        0xFF00ACC1.toInt(), // cyan
        0xFF00897B.toInt(), // teal
        0xFF43A047.toInt(), // green
        0xFF7CB342.toInt(), // light green
        0xFFC0CA33.toInt(), // lime
        0xFFFDD835.toInt(), // yellow
        0xFFFFB300.toInt(), // amber
        0xFFFB8C00.toInt(), // orange
        0xFF6D4C41.toInt(), // brown
    )

    /** The [index]-th palette color, cycling through the palette (for samples and previews). */
    fun colorFor(index: Int): Int = colors[Math.floorMod(index, colors.size)]

    /**
     * Default color for a new type: the first palette color not in [used] (the colors of all existing types, repeats
     * included). When every palette color is taken, the first of the least used ones.
     */
    fun nextColor(used: List<Int>): Int = colors.minBy { color -> used.count { it == color } }
}
