package dev.vmikk.eventtracker.ui.stats.charts

import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.stats.HeatDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month

/** Pure layout/mapping helpers of the type-stats charts (kept free of Compose so they can be unit-tested). */

private const val DAYS_PER_WEEK = 7

/** The seven weekdays starting with [weekStart]. */
fun weekdayOrder(weekStart: DayOfWeek): List<DayOfWeek> = List(DAYS_PER_WEEK) { weekStart.plus(it.toLong()) }

/** [values] scaled so the largest is 1.0; all zeros (or no values) give 0.0 everywhere. */
fun normalizeToMax(values: List<Int>): List<Float> {
    val max = values.maxOrNull() ?: return emptyList()
    return values.map { if (max <= 0) 0f else (it.coerceAtLeast(0).toFloat() / max) }
}

/** [part] / [total] clamped to 0..1; 0 when [total] is not positive. */
fun proportion(part: Int, total: Int): Float = if (total <= 0) 0f else (part.toFloat() / total).coerceIn(0f, 1f)

/** Position of a day in the heatmap grid: [column] = week, [row] = weekday offset from the week start (0..6). */
data class HeatPosition(val column: Int, val row: Int)

private fun rowOf(date: LocalDate, weekStart: DayOfWeek): Int =
    Math.floorMod(date.dayOfWeek.value - weekStart.value, DAYS_PER_WEEK)

/** Grid position of [date] in the heatmap of its own year. Week columns start at [weekStart]; Jan 1 is in column 0. */
fun heatmapPosition(date: LocalDate, weekStart: DayOfWeek): HeatPosition {
    val offset = rowOf(date.withDayOfYear(1), weekStart)
    return HeatPosition(column = (date.dayOfYear - 1 + offset) / DAYS_PER_WEEK, row = rowOf(date, weekStart))
}

/** Number of week columns needed for [year]. */
fun heatmapColumnCount(year: Int, weekStart: DayOfWeek): Int =
    heatmapPosition(LocalDate.of(year, Month.DECEMBER, 31), weekStart).column + 1

/** A month name drawn above [column]. */
data class HeatMonthLabel(val month: Month, val column: Int)

/**
 * Month labels of [year]'s heatmap: one at the column of each month's first day, skipping a label that would start
 * fewer than [minColumnGap] columns after the previous one (so labels do not overlap).
 */
fun heatmapMonthLabels(year: Int, weekStart: DayOfWeek, minColumnGap: Int = 3): List<HeatMonthLabel> {
    val labels = mutableListOf<HeatMonthLabel>()
    for (month in Month.entries) {
        val column = heatmapPosition(LocalDate.of(year, month, 1), weekStart).column
        if (labels.isEmpty() || column - labels.last().column >= minColumnGap) {
            labels += HeatMonthLabel(month, column)
        }
    }
    return labels
}

/** Visual category of a heatmap cell; the HAPPENED levels grow with the day's count (1, 2, 3 or more). */
enum class HeatLevel { FUTURE, UNSET, NOT_HAPPENED, HAPPENED_1, HAPPENED_2, HAPPENED_3 }

/** Maps a heatmap day to its [HeatLevel]. */
fun heatLevel(day: HeatDay): HeatLevel = when {
    day.future -> HeatLevel.FUTURE

    day.state == EntryState.HAPPENED -> when {
        day.count >= 3 -> HeatLevel.HAPPENED_3
        day.count == 2 -> HeatLevel.HAPPENED_2
        else -> HeatLevel.HAPPENED_1
    }

    day.state == EntryState.NOT_HAPPENED -> HeatLevel.NOT_HAPPENED

    else -> HeatLevel.UNSET
}

/** Day counts of a heatmap year; future days are not counted. */
data class HeatmapSummary(val happened: Int, val notHappened: Int, val unset: Int)

/** Counts the happened and not-happened days of a heatmap. */
fun summarizeHeatmap(days: List<HeatDay>): HeatmapSummary {
    val levels = days.map(::heatLevel)
    return HeatmapSummary(
        happened = levels.count { it >= HeatLevel.HAPPENED_1 },
        notHappened = levels.count { it == HeatLevel.NOT_HAPPENED },
        unset = levels.count { it == HeatLevel.UNSET },
    )
}

/** Number of days that happened in each month of [days], in calendar order; months without days are omitted. */
fun happenedByMonth(days: List<HeatDay>): List<Pair<java.time.Month, Int>> = days
    .groupBy { it.date.month }
    .map { (month, monthDays) -> month to monthDays.count { heatLevel(it) >= HeatLevel.HAPPENED_1 } }

/** Cell edge [cell] and whether the grid has to scroll horizontally because the cells would be below the minimum. */
data class HeatmapSizing(val cell: Float, val scrolls: Boolean)

/** Cell size so [columns] columns with [gap] between them fill [availableWidth]; never below [minCell]. */
fun heatmapSizing(availableWidth: Float, columns: Int, gap: Float, minCell: Float): HeatmapSizing {
    val fitted = (availableWidth - gap * (columns - 1)) / columns
    return if (fitted >= minCell) HeatmapSizing(fitted, scrolls = false) else HeatmapSizing(minCell, scrolls = true)
}
