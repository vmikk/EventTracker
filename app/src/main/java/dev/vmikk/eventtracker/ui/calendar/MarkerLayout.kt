package dev.vmikk.eventtracker.ui.calendar

import kotlin.math.max
import kotlin.math.min

/** Pure sizing helpers for the month grid (all values in dp unless stated). */

private const val MIN_CELL_DP = 56f
private const val MAX_CELL_DP = 72f
private const val MAX_FONT_SCALE = 2f

/** Slots an overflow badge ("+N") takes in a cell (the badge is about one marker wide). */
const val BADGE_SLOTS = 1

/** Row height of the grid: fills [availableDp] / 6 but stays within 56–72dp (scaled with the font scale). */
fun cellHeightDp(availableDp: Float, fontScale: Float): Float {
    val scale = fontScale.coerceIn(1f, MAX_FONT_SCALE)
    return (availableDp / GRID_WEEKS).coerceIn(MIN_CELL_DP * scale, MAX_CELL_DP * scale)
}

/** How many marker slots fit in a [widthDp] × [heightDp] area (at most two rows). */
fun markerCapacity(widthDp: Float, heightDp: Float, markerDp: Float, gapDp: Float): Int {
    if (markerDp <= 0f) return 0
    val columns = ((widthDp + gapDp) / (markerDp + gapDp)).toInt()
    val rows = min(2, ((heightDp + gapDp) / (markerDp + gapDp)).toInt())
    return max(0, columns) * max(0, rows)
}

data class FittedMarkers(val shown: List<MarkerUi>, val overflow: Int)

/** Reduces [markers] (+[overflowCount] already hidden) to what fits in [capacity] slots, reserving room for "+N". */
fun fitMarkers(markers: List<MarkerUi>, overflowCount: Int, capacity: Int): FittedMarkers {
    if (overflowCount == 0 && markers.size <= capacity) return FittedMarkers(markers, 0)
    val shown = markers.take((capacity - BADGE_SLOTS).coerceAtLeast(0))
    return FittedMarkers(shown, markers.size + overflowCount - shown.size)
}
