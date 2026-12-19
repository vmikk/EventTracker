package dev.vmikk.eventtracker.ui.stats

import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyOption
import dev.vmikk.eventtracker.domain.stats.CustomFrequency
import dev.vmikk.eventtracker.domain.stats.PeriodKind
import dev.vmikk.eventtracker.domain.stats.PropertyStats
import dev.vmikk.eventtracker.domain.stats.SeriesBucket
import dev.vmikk.eventtracker.domain.stats.StatsPeriod
import dev.vmikk.eventtracker.domain.stats.TypeStats
import java.time.DayOfWeek
import java.time.LocalDate

/** Sample data for previews of the stats screens. */
internal object StatsPreviewData {
    val today: LocalDate = LocalDate.of(2026, 12, 17)
    val month = StatsPeriod.containing(PeriodKind.MONTH, today, DayOfWeek.MONDAY)

    private fun type(
        id: String,
        name: String,
        emoji: String?,
        index: Int,
        properties: List<EventProperty> = emptyList(),
    ) = EventType(id, name, emoji, EventTypePalette.colorFor(index), null, index, false, 0, 0, properties)

    private fun series(happened: List<Int>) = happened.mapIndexed { index, count ->
        val day = month.start.plusDays(index.toLong())
        SeriesBucket(day, day, count, 1)
    }

    private fun stats(
        typeId: String,
        happened: Int,
        notHappened: Int,
        applicable: Int,
        total: Int,
        properties: List<PropertyStats>,
    ) = TypeStats(
        typeId = typeId,
        applicableDays = applicable,
        happenedDays = happened,
        notHappenedDays = notHappened,
        unsetDays = applicable - happened - notHappened,
        happenedRatio = if (applicable == 0) 0.0 else happened.toDouble() / applicable,
        totalCount = total,
        currentStreak = 3,
        bestStreak = 7,
        properties = properties,
        series = series(List(month.dayCount) { if (it % 3 == 0 && it < applicable) 1 else 0 }),
        weekdays = DayOfWeek.entries.associateWith { 0 },
    )

    private val distance = EventProperty("distance", "run", "Distance", PropertyKind.NUMBER, unit = "km", sortOrder = 0)
    private val time = EventProperty("time", "run", "Time", PropertyKind.DURATION, sortOrder = 1)
    private val timeOfDay = EventProperty(
        "tod",
        "run",
        "Time of day",
        PropertyKind.SINGLE_CHOICE,
        options = listOf(PropertyOption("morning", "Morning", 0), PropertyOption("evening", "Evening", 1)),
        sortOrder = 2,
    )

    private val run = type("run", "Run", null, 0, listOf(distance, time, timeOfDay))
    private val coffee = type("coffee", "Coffee", "☕", 1)
    private val old = type("old", "Piano", "🎹", 2).copy(archived = true)

    val cards = listOf(
        TypeStatsCardUi(
            run,
            stats(
                "run",
                8,
                2,
                17,
                8,
                listOf(
                    PropertyStats.Numeric(distance, 8, 42.5, 5.3, 2.0, 10.0),
                    PropertyStats.Numeric(time, 8, 380.0, 47.5, 20.0, 90.0),
                    PropertyStats.Choice(timeOfDay, 8, listOf(PropertyOption("morning", "Morning", 0) to 7)),
                ),
            ),
        ),
        TypeStatsCardUi(coffee, stats("coffee", 12, 0, 17, 30, emptyList())),
        TypeStatsCardUi(old, stats("old", 2, 0, 17, 2, emptyList())),
    )

    val customFrequencies = listOf(
        CustomFrequency("dentist", "Dentist", 2),
        CustomFrequency("cinema", "Cinema", 1),
    )

    val loaded = StatsUiState(
        isLoading = false,
        today = today,
        period = month,
        canGoNext = false,
        cards = cards,
        customFrequencies = customFrequencies,
    )

    val custom = loaded.copy(
        period = StatsPeriod(PeriodKind.CUSTOM, today.minusDays(9), today),
        cards = cards.take(1),
        customFrequencies = emptyList(),
    )

    val empty = loaded.copy(cards = emptyList(), customFrequencies = emptyList())
}
