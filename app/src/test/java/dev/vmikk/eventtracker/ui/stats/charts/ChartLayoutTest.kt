package dev.vmikk.eventtracker.ui.stats.charts

import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.stats.HeatDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartLayoutTest {
    private fun day(state: EntryState?, count: Int = 1, future: Boolean = false) =
        HeatDay(LocalDate.of(2026, 1, 1), state, count, future)

    @Test
    fun `weekday order starts at the week start`() {
        assertEquals(
            listOf(
                DayOfWeek.SUNDAY,
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY,
                DayOfWeek.SATURDAY,
            ),
            weekdayOrder(DayOfWeek.SUNDAY),
        )
        assertEquals(DayOfWeek.MONDAY, weekdayOrder(DayOfWeek.MONDAY).first())
        assertEquals(DayOfWeek.SUNDAY, weekdayOrder(DayOfWeek.MONDAY).last())
        assertEquals(DayOfWeek.FRIDAY, weekdayOrder(DayOfWeek.SATURDAY).last())
    }

    @Test
    fun `normalizeToMax scales to the largest value`() {
        assertEquals(listOf(0.5f, 1f, 0f), normalizeToMax(listOf(2, 4, 0)))
        assertEquals(listOf(0f, 0f), normalizeToMax(listOf(0, 0)))
        assertEquals(emptyList<Float>(), normalizeToMax(emptyList()))
    }

    @Test
    fun `proportion clamps and handles empty totals`() {
        assertEquals(0.25f, proportion(1, 4), 0f)
        assertEquals(1f, proportion(5, 4), 0f)
        assertEquals(0f, proportion(3, 0), 0f)
    }

    @Test
    fun `jan 1 sits in column 0 at the row of its weekday`() {
        // 2026-01-01 is a Thursday.
        assertEquals(HeatPosition(0, 3), heatmapPosition(LocalDate.of(2026, 1, 1), DayOfWeek.MONDAY))
        assertEquals(HeatPosition(0, 4), heatmapPosition(LocalDate.of(2026, 1, 1), DayOfWeek.SUNDAY))
        assertEquals(HeatPosition(0, 0), heatmapPosition(LocalDate.of(2026, 1, 1), DayOfWeek.THURSDAY))
    }

    @Test
    fun `next week start opens a new column`() {
        assertEquals(HeatPosition(0, 6), heatmapPosition(LocalDate.of(2026, 1, 4), DayOfWeek.MONDAY))
        assertEquals(HeatPosition(1, 0), heatmapPosition(LocalDate.of(2026, 1, 5), DayOfWeek.MONDAY))
        assertEquals(HeatPosition(1, 0), heatmapPosition(LocalDate.of(2026, 1, 4), DayOfWeek.SUNDAY))
    }

    @Test
    fun `leap day is placed after feb 28`() {
        // 2024-01-01 is a Monday; Feb 29 is day 60 of the year and a Thursday.
        assertEquals(HeatPosition(8, 3), heatmapPosition(LocalDate.of(2024, 2, 29), DayOfWeek.MONDAY))
        assertEquals(HeatPosition(8, 4), heatmapPosition(LocalDate.of(2024, 2, 29), DayOfWeek.SUNDAY))
    }

    @Test
    fun `column count covers the whole year`() {
        assertEquals(53, heatmapColumnCount(2026, DayOfWeek.MONDAY))
        assertEquals(53, heatmapColumnCount(2024, DayOfWeek.MONDAY))
        // 2028-01-01 is a Saturday: with Sunday weeks it is the last row, and the leap year spills into a 54th column.
        assertEquals(54, heatmapColumnCount(2028, DayOfWeek.SUNDAY))
    }

    @Test
    fun `every day of every year gets its own cell inside the grid`() {
        for (year in listOf(2023, 2024, 2026, 2028, 2100)) {
            for (weekStart in DayOfWeek.entries) {
                val columns = heatmapColumnCount(year, weekStart)
                val first = LocalDate.of(year, 1, 1)
                val cells = (0 until first.lengthOfYear())
                    .map { heatmapPosition(first.plusDays(it.toLong()), weekStart) }
                assertEquals("$year $weekStart", cells.size, cells.toSet().size)
                assertTrue(cells.all { it.row in 0..6 && it.column in 0 until columns })
                assertEquals(columns - 1, cells.maxOf { it.column })
            }
        }
    }

    @Test
    fun `month labels start in january and never overlap`() {
        for (weekStart in DayOfWeek.entries) {
            val labels = heatmapMonthLabels(2026, weekStart)
            assertEquals(Month.JANUARY, labels.first().month)
            assertEquals(0, labels.first().column)
            assertTrue(labels.zipWithNext().all { (a, b) -> b.column - a.column >= 3 && b.month > a.month })
            assertEquals(12, labels.size)
        }
    }

    @Test
    fun `month labels drop crowded months`() {
        val labels = heatmapMonthLabels(2026, DayOfWeek.MONDAY, minColumnGap = 10)
        assertTrue(labels.size < 12)
        assertTrue(labels.zipWithNext().all { (a, b) -> b.column - a.column >= 10 })
    }

    @Test
    fun `heat levels follow state and count`() {
        assertEquals(HeatLevel.FUTURE, heatLevel(day(null, future = true)))
        assertEquals(HeatLevel.UNSET, heatLevel(day(null, 0)))
        assertEquals(HeatLevel.NOT_HAPPENED, heatLevel(day(EntryState.NOT_HAPPENED)))
        assertEquals(HeatLevel.HAPPENED_1, heatLevel(day(EntryState.HAPPENED, 1)))
        assertEquals(HeatLevel.HAPPENED_2, heatLevel(day(EntryState.HAPPENED, 2)))
        assertEquals(HeatLevel.HAPPENED_3, heatLevel(day(EntryState.HAPPENED, 3)))
        assertEquals(HeatLevel.HAPPENED_3, heatLevel(day(EntryState.HAPPENED, 9)))
    }

    @Test
    fun `heatmap summary ignores future days`() {
        val days = listOf(
            day(EntryState.HAPPENED, 2),
            day(EntryState.HAPPENED, 1),
            day(EntryState.NOT_HAPPENED),
            day(null, 0),
            day(null, 0),
            day(null, 0, future = true),
        )
        assertEquals(HeatmapSummary(happened = 2, notHappened = 1, unset = 2), summarizeHeatmap(days))
    }

    @Test
    fun `sizing fits the width when cells stay large enough`() {
        val sizing = heatmapSizing(availableWidth = 1000f, columns = 53, gap = 2f, minCell = 8f)
        assertFalse(sizing.scrolls)
        assertEquals((1000f - 2f * 52) / 53, sizing.cell, 0.001f)
    }

    @Test
    fun `sizing scrolls with the minimum cell on narrow screens`() {
        val sizing = heatmapSizing(availableWidth = 400f, columns = 53, gap = 2f, minCell = 8f)
        assertTrue(sizing.scrolls)
        assertEquals(8f, sizing.cell, 0f)
    }
}
