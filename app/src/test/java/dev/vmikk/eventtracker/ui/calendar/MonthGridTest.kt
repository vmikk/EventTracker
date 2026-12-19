package dev.vmikk.eventtracker.ui.calendar

import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.ValueKind
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthGridTest {
    private val today = LocalDate.of(2026, 12, 17)
    private val december = YearMonth.of(2026, 12)

    private fun type(id: String, order: Int, archived: Boolean = false) =
        EventType(id, id, null, 0, null, ValueKind.NONE, null, order, archived, 0, 0)

    private fun entry(day: LocalDate, typeId: String, state: EntryState = EntryState.HAPPENED) =
        DayEntry(day.toEpochDay(), typeId, state, updatedAt = 0)

    private fun custom(day: LocalDate, id: String, createdAt: Long) =
        CustomEntry(id, day.toEpochDay(), id, null, createdAt)

    private fun grid(weekStart: DayOfWeek, markers: Map<LocalDate, List<MarkerUi>> = emptyMap(), max: Int = 3) =
        buildMonthGrid(december, weekStart, today, max, markers)

    @Test
    fun `always six weeks of seven days`() {
        for (month in listOf(YearMonth.of(2026, 2), december, YearMonth.of(2027, 8))) {
            for (start in DayOfWeek.entries) {
                val grid = buildMonthGrid(month, start, today, 3)
                assertEquals(6, grid.weeks.size)
                assertTrue(grid.weeks.all { it.size == 7 })
                assertEquals(start, grid.weeks.first().first().date.dayOfWeek)
            }
        }
    }

    @Test
    fun `monday start puts 30 Nov first for December 2026`() {
        val grid = grid(DayOfWeek.MONDAY)
        assertEquals(LocalDate.of(2026, 11, 30), grid.weeks[0][0].date)
        assertEquals(LocalDate.of(2027, 1, 10), grid.weeks[5][6].date)
    }

    @Test
    fun `sunday start puts 29 Nov first`() {
        assertEquals(LocalDate.of(2026, 11, 29), grid(DayOfWeek.SUNDAY).weeks[0][0].date)
    }

    @Test
    fun `leading and trailing days are flagged not in month`() {
        val cells = grid(DayOfWeek.MONDAY).weeks.flatten()
        assertFalse(cells.first().inMonth)
        assertFalse(cells.last().inMonth)
        assertEquals(31, cells.count { it.inMonth })
    }

    @Test
    fun `today and future flags`() {
        val cells = grid(DayOfWeek.MONDAY).weeks.flatten().associateBy { it.date }
        assertTrue(cells.getValue(today).isToday)
        assertFalse(cells.getValue(today).isFuture)
        assertTrue(cells.getValue(today.plusDays(1)).isFuture)
        assertFalse(cells.getValue(today.minusDays(1)).isFuture)
        assertEquals(1, cells.values.count { it.isToday })
    }

    @Test
    fun `marker limit and overflow count`() {
        val markers = (1..5).map { MarkerUi.Custom("c$it", "c$it") }
        val cell = grid(DayOfWeek.MONDAY, mapOf(today to markers), max = 3).weeks.flatten().first { it.isToday }
        assertEquals(3, cell.markers.size)
        assertEquals(2, cell.overflowCount)
        val roomy = grid(DayOfWeek.MONDAY, mapOf(today to markers), max = 6).weeks.flatten().first { it.isToday }
        assertEquals(5, roomy.markers.size)
        assertEquals(0, roomy.overflowCount)
    }

    @Test
    fun `markers order types by sort order, archived after active, then custom`() {
        val types = orderTypesForDisplay(listOf(type("arch", 0, archived = true), type("b", 2), type("a", 1)))
        val entries = listOf(entry(today, "b"), entry(today, "arch", EntryState.NOT_HAPPENED), entry(today, "a"))
        val customs = listOf(custom(today, "late", 20), custom(today, "early", 10))
        val markers = buildMarkers(types, entries, customs)
        assertEquals(listOf("a", "b", "arch"), markers.filterIsInstance<MarkerUi.Event>().map { it.typeId })
        assertEquals(listOf("early", "late"), markers.filterIsInstance<MarkerUi.Custom>().map { it.id })
        assertTrue(markers.last() is MarkerUi.Custom)
        assertEquals(EntryState.NOT_HAPPENED, (markers[2] as MarkerUi.Event).state)
    }

    @Test
    fun `filter hides other types and custom entries`() {
        val types = listOf(type("a", 0), type("b", 1))
        val entries = listOf(entry(today, "a"), entry(today, "b"))
        val markers = buildMarkers(types, entries, listOf(custom(today, "x", 1)), setOf("b"))
        assertEquals(listOf("b"), markers.map { (it as MarkerUi.Event).typeId })
    }

    @Test
    fun `groupMarkersByDay skips unknown types and empty days`() {
        val types = listOf(type("a", 0))
        val map = groupMarkersByDay(types, listOf(entry(today, "a"), entry(today.plusDays(1), "gone")), emptyList())
        assertEquals(setOf(today), map.keys)
    }

    @Test
    fun `visible range covers neighbouring grids`() {
        val range = visibleRange(december, DayOfWeek.MONDAY)
        assertEquals(gridStart(YearMonth.of(2026, 11), DayOfWeek.MONDAY), range.start)
        assertEquals(gridEnd(YearMonth.of(2027, 1), DayOfWeek.MONDAY), range.endInclusive)
    }

    @Test
    fun `resolveWeekStart prefers setting then locale`() {
        assertEquals(DayOfWeek.WEDNESDAY, resolveWeekStart(DayOfWeek.WEDNESDAY, Locale.US))
        assertEquals(DayOfWeek.SUNDAY, resolveWeekStart(null, Locale.US))
        assertEquals(DayOfWeek.MONDAY, resolveWeekStart(null, Locale.GERMANY))
    }

    @Test
    fun `quick types ranked by count then sort order, archived excluded`() {
        val types = listOf(type("a", 0), type("b", 1), type("c", 2), type("d", 3), type("z", 4, archived = true))
        val ranked = rankQuickTypes(types, mapOf("c" to 5, "d" to 5, "z" to 99))
        assertEquals(listOf("c", "d", "a"), ranked.map { it.id })
    }

    @Test
    fun `page month mapping round trips`() {
        for (month in listOf(YearMonth.of(2026, 12), YearMonth.of(1999, 3), YearMonth.of(2100, 1), MONTH_PAGE_ANCHOR)) {
            assertEquals(month, pageToMonth(monthToPage(month)))
        }
        assertEquals(MONTH_PAGE_CENTER, monthToPage(MONTH_PAGE_ANCHOR))
        assertEquals(monthToPage(december) + 1, monthToPage(december.plusMonths(1)))
        for (page in listOf(0, 1, MONTH_PAGE_CENTER, MONTH_PAGE_COUNT - 1)) {
            assertEquals(page, monthToPage(pageToMonth(page)))
        }
    }

    @Test
    fun `marker layout helpers`() {
        assertEquals(56f, cellHeightDp(10f, 1f), 0f)
        assertEquals(72f, cellHeightDp(1000f, 1f), 0f)
        assertEquals(144f, cellHeightDp(1000f, 2f), 0f)
        assertEquals(6, markerCapacity(50f, 40f, 14f, 2f).coerceAtMost(6))
        assertEquals(0, markerCapacity(10f, 40f, 14f, 2f))
        val markers = (1..3).map { MarkerUi.Custom("c$it", "c$it") }
        assertEquals(FittedMarkers(markers, 0), fitMarkers(markers, 0, 3))
        // Badge takes one slot: 4 slots → 3 markers + "+2" (2 already hidden by maxMarkers).
        val fitted = fitMarkers(markers, 2, 4)
        assertEquals(3, fitted.shown.size)
        assertEquals(2, fitted.overflow)
        // 3 markers in 2 slots → 1 marker + "+2" (never an empty cell with only a badge when a slot is free).
        val tight = fitMarkers(markers, 0, 2)
        assertEquals(1, tight.shown.size)
        assertEquals(2, tight.overflow)
        assertEquals(0, fitMarkers(markers, 0, 1).shown.size)
        // Typical phone cell (~48dp wide, ~36dp below the number) fits 2×2 markers at 16dp.
        assertEquals(4, markerCapacity(48f, 36f, 16f, 2f))
    }
}
