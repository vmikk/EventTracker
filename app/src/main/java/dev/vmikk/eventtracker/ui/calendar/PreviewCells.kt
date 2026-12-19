package dev.vmikk.eventtracker.ui.calendar

import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.ValueKind
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** Sample data for `@Preview`s only. */
internal object PreviewCells {
    val today: LocalDate = LocalDate.of(2026, 12, 17)

    private fun type(id: String, name: String, emoji: String?, color: Int, order: Int) = EventType(
        id, name, emoji, color, null, ValueKind.NONE, null, order, false, 0L, 0L,
    )

    val types = listOf(
        type("w", "Workout", "🏋️", 0xFF43A047.toInt(), 0),
        type("a", "Alcohol", null, 0xFFE53935.toInt(), 1),
        type("r", "Reading", "📚", 0xFF1E88E5.toInt(), 2),
    )

    private fun event(index: Int, state: EntryState = EntryState.HAPPENED) =
        types[index].let { MarkerUi.Event(it.id, it.name, it.emoji, it.color, state, 1) }

    private fun cell(
        date: LocalDate,
        markers: List<MarkerUi> = emptyList(),
        overflow: Int = 0,
        inMonth: Boolean = true,
    ) = DayCellUi(date, inMonth, date == today, date.isAfter(today), markers, overflow)

    val todayCell = cell(today, listOf(event(0)))
    val future = cell(today.plusDays(3), listOf(event(2)))
    val otherMonth = cell(today.plusDays(20), listOf(event(0)), inMonth = false)
    val overflow = cell(today.minusDays(1), listOf(event(0), event(1), event(2)), overflow = 4)
    val notHappened =
        cell(today.minusDays(2), listOf(event(0, EntryState.NOT_HAPPENED), event(1, EntryState.NOT_HAPPENED)))
    val custom = cell(today.minusDays(3), listOf(event(2), MarkerUi.Custom("c1", "Dentist")))
    val empty = cell(today.minusDays(4))

    val variants: List<Pair<DayCellUi, Boolean>> = listOf(
        todayCell to false,
        todayCell to true,
        future to false,
        otherMonth to false,
        overflow to false,
        notHappened to false,
        custom to true,
        empty to false,
    )

    val month: MonthUi = buildMonthGrid(
        month = YearMonth.from(today),
        weekStart = DayOfWeek.MONDAY,
        today = today,
        maxMarkers = 3,
        markersByDay = mapOf(
            today to listOf(event(0)),
            today.minusDays(1) to listOf(event(0), event(1), event(2), MarkerUi.Custom("c1", "Dentist")),
            today.minusDays(5) to listOf(event(1, EntryState.NOT_HAPPENED)),
            today.minusDays(9) to listOf(MarkerUi.Custom("c2", "Party")),
        ),
    )

    val preview = DayPreviewUi(
        today,
        listOf(event(0), event(1, EntryState.NOT_HAPPENED), MarkerUi.Custom("c1", "Dentist")),
    )

    val state = CalendarUiState(
        today = today,
        visibleMonth = YearMonth.from(today),
        selectedDate = today,
        weekStart = DayOfWeek.MONDAY,
        maxMarkers = 3,
        months = mapOf(YearMonth.from(today) to month),
        filterTypes = types,
        activeFilter = setOf("w"),
        selectedDay = preview,
        quickTypes = types,
    )
}
