package dev.vmikk.eventtracker.ui.calendar

import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EventType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

// Pure calendar computations (no Android, no coroutines) used by [CalendarViewModel].

/** Number of week rows in a month grid. */
const val GRID_WEEKS = 6

/** Number of day columns in a month grid. */
const val GRID_DAYS_PER_WEEK = 7

/** Default number of quick-log types offered for one day. */
const val QUICK_TYPES_LIMIT = 3

/** The configured week start, or the locale's first day of week when the setting is `null`. */
fun resolveWeekStart(setting: DayOfWeek?, locale: Locale = Locale.getDefault()): DayOfWeek =
    setting ?: WeekFields.of(locale).firstDayOfWeek

/** First day shown in the 6×7 grid of [month]. */
fun gridStart(month: YearMonth, weekStart: DayOfWeek): LocalDate =
    month.atDay(1).with(TemporalAdjusters.previousOrSame(weekStart))

/** Last day shown in the 6×7 grid of [month]. */
fun gridEnd(month: YearMonth, weekStart: DayOfWeek): LocalDate =
    gridStart(month, weekStart).plusDays((GRID_WEEKS * GRID_DAYS_PER_WEEK - 1).toLong())

/** Inclusive date range covering the grids of [month] and both neighbouring months. */
fun visibleRange(month: YearMonth, weekStart: DayOfWeek): ClosedRange<LocalDate> =
    gridStart(month.minusMonths(1), weekStart)..gridEnd(month.plusMonths(1), weekStart)

/**
 * Builds the 6×7 grid of [month].
 *
 * @param markersByDay complete, ordered (already filtered) markers per day; each cell keeps at most [maxMarkers].
 */
fun buildMonthGrid(
    month: YearMonth,
    weekStart: DayOfWeek,
    today: LocalDate,
    maxMarkers: Int,
    markersByDay: Map<LocalDate, List<MarkerUi>> = emptyMap(),
): MonthUi {
    val limit = maxMarkers.coerceAtLeast(0)
    val start = gridStart(month, weekStart)
    val weeks = (0 until GRID_WEEKS).map { week ->
        (0 until GRID_DAYS_PER_WEEK).map { dayOfWeek ->
            val date = start.plusDays((week * GRID_DAYS_PER_WEEK + dayOfWeek).toLong())
            val all = markersByDay[date].orEmpty()
            DayCellUi(
                date = date,
                inMonth = YearMonth.from(date) == month,
                isToday = date == today,
                isFuture = date.isAfter(today),
                markers = all.take(limit),
                overflowCount = (all.size - limit).coerceAtLeast(0),
                hiddenMarkers = all.drop(limit),
            )
        }
    }
    return MonthUi(month, weeks)
}

/** Active types first, then archived ones; each group by sortOrder (then name). */
fun orderTypesForDisplay(types: List<EventType>): List<EventType> =
    types.sortedWith(compareBy<EventType> { it.archived }.thenBy { it.sortOrder }.thenBy { it.name })

/**
 * All markers of one day: event types in [orderedTypes] order, then custom entries (by createdAt).
 * A non-empty [filter] keeps only those types and drops custom entries.
 */
fun buildMarkers(
    orderedTypes: List<EventType>,
    entries: List<DayEntry>,
    customs: List<CustomEntry>,
    filter: Set<String> = emptySet(),
): List<MarkerUi> {
    val byType = entries.associateBy { it.eventTypeId }
    val events = orderedTypes.mapNotNull { type ->
        if (filter.isNotEmpty() && type.id !in filter) return@mapNotNull null
        val entry = byType[type.id] ?: return@mapNotNull null
        MarkerUi.Event(type.id, type.name, type.emoji, type.color, entry.state, entry.count)
    }
    val custom = if (filter.isEmpty()) {
        customs.sortedBy { it.createdAt }.map { MarkerUi.Custom(it.id, it.text) }
    } else {
        emptyList()
    }
    return events + custom
}

/** [buildMarkers] for every day that has entries; days without markers are omitted. */
fun groupMarkersByDay(
    orderedTypes: List<EventType>,
    entries: List<DayEntry>,
    customs: List<CustomEntry>,
    filter: Set<String> = emptySet(),
): Map<LocalDate, List<MarkerUi>> {
    val entriesByDay = entries.groupBy { it.epochDay }
    val customsByDay = customs.groupBy { it.epochDay }
    return (entriesByDay.keys + customsByDay.keys).mapNotNull { day ->
        val markers = buildMarkers(orderedTypes, entriesByDay[day].orEmpty(), customsByDay[day].orEmpty(), filter)
        if (markers.isEmpty()) null else LocalDate.ofEpochDay(day) to markers
    }.toMap()
}

/** Up to [limit] non-archived types by HAPPENED count (desc), ties and zero counts by sortOrder. */
fun rankQuickTypes(
    types: List<EventType>,
    happenedCounts: Map<String, Int>,
    limit: Int = QUICK_TYPES_LIMIT,
): List<EventType> = types.filter { !it.archived }
    .sortedWith(compareByDescending<EventType> { happenedCounts[it.id] ?: 0 }.thenBy { it.sortOrder })
    .take(limit)
