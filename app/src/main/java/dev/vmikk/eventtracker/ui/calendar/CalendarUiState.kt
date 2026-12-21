package dev.vmikk.eventtracker.ui.calendar

import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * State of the calendar (home) screen.
 *
 * @property months grids for [visibleMonth] and its two neighbours (so pager swipes never show empty pages);
 *   a month not in the map is rendered as an empty grid skeleton.
 * @property filterTypes non-archived types offered as filter chips, in user order.
 * @property activeFilter ids of types to show; empty = show all (custom entries are hidden when non-empty).
 * @property selectedDay entries of [selectedDate], for the compact preview on tall screens.
 * @property quickTypes up to 3 most-used (HAPPENED count) non-archived types for the long-press menu.
 * @property sheetDate date whose day sheet is open, or null when closed.
 * @property quickMenu open long-press quick-action menu, or null when closed.
 */
data class CalendarUiState(
    val today: LocalDate,
    val visibleMonth: YearMonth,
    val selectedDate: LocalDate,
    val weekStart: DayOfWeek,
    val maxMarkers: Int,
    val months: Map<YearMonth, MonthUi> = emptyMap(),
    val filterTypes: List<EventType> = emptyList(),
    val activeFilter: Set<String> = emptySet(),
    val selectedDay: DayPreviewUi = DayPreviewUi(selectedDate, emptyList()),
    val quickTypes: List<EventType> = emptyList(),
    val sheetDate: LocalDate? = null,
    val quickMenu: QuickMenuUi? = null,
)

/** Always 6 weeks × 7 days starting on the configured week start, including leading/trailing days of other months. */
data class MonthUi(
    val month: YearMonth,
    val weeks: List<List<DayCellUi>>,
)

/**
 * @property markers at most `maxMarkers` markers in display order (event types in user order, then custom entries).
 * @property overflowCount entries that did not fit (shown as "+N").
 * @property hiddenMarkers the entries counted in [overflowCount], in display order: not drawn, but read by TalkBack so
 *   the spoken description lists every entry of the day.
 */
data class DayCellUi(
    val date: LocalDate,
    val inMonth: Boolean,
    val isToday: Boolean,
    val isFuture: Boolean,
    val markers: List<MarkerUi>,
    val overflowCount: Int,
    val hiddenMarkers: List<MarkerUi> = emptyList(),
)

/** One marker shown in a calendar day cell. */
sealed interface MarkerUi {
    /** An event type's state on a day. NOT_HAPPENED is drawn desaturated + struck through. */
    data class Event(
        val typeId: String,
        val name: String,
        val emoji: String?,
        val color: Int,
        val state: EntryState,
        val count: Int,
    ) : MarkerUi

    /** A custom (free-text) entry; drawn as a neutral marker. */
    data class Custom(val id: String, val text: String) : MarkerUi
}

/** Items listed in the preview of one day. */
data class DayPreviewUi(
    val date: LocalDate,
    val items: List<MarkerUi>,
)
