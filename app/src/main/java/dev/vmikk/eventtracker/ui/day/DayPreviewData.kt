package dev.vmikk.eventtracker.ui.day

import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyOption
import dev.vmikk.eventtracker.domain.model.PropertyValue
import java.time.LocalDate

/** Sample data for previews only. */
internal object DayPreviewData {
    val date: LocalDate = LocalDate.of(2026, 12, 17)

    private fun type(
        id: String,
        name: String,
        emoji: String?,
        index: Int,
        properties: List<EventProperty> = emptyList(),
    ) = EventType(
        id = id,
        name = name,
        emoji = emoji,
        color = EventTypePalette.colorFor(index),
        categoryId = null,
        sortOrder = index,
        archived = false,
        createdAt = 0,
        updatedAt = 0,
        properties = properties,
    )

    val coffee = type("coffee", "Coffee", "☕", 13)
    val workout = type("workout", "Workout", "🏋️", 9)
    val run = type(
        "run",
        "Run",
        null,
        5,
        listOf(EventProperty("distance", "run", "Distance", PropertyKind.NUMBER, unit = "km", sortOrder = 0)),
    )
    val runFull = type(
        "run",
        "Run",
        null,
        5,
        listOf(
            EventProperty("distance", "run", "Distance", PropertyKind.NUMBER, unit = "km", sortOrder = 0),
            EventProperty("time", "run", "Time", PropertyKind.DURATION, sortOrder = 1),
            EventProperty(
                "tod",
                "run",
                "Time of day",
                PropertyKind.SINGLE_CHOICE,
                options = listOf(
                    PropertyOption("morning", "Morning", 0),
                    PropertyOption("evening", "Evening", 1),
                ),
                sortOrder = 2,
            ),
            EventProperty("friends", "run", "With friends", PropertyKind.BOOLEAN, sortOrder = 3),
        ),
    )
    val runValues: Map<String, PropertyValue> = mapOf(
        "distance" to PropertyValue.Number(5.5),
        "time" to PropertyValue.Duration(90),
        "tod" to PropertyValue.Choice(setOf("morning")),
        "friends" to PropertyValue.Bool(false),
    )
    val reading = type(
        "reading",
        "Reading",
        "📚",
        2,
        listOf(EventProperty("time", "reading", "Time", PropertyKind.DURATION, sortOrder = 0)),
    )

    val chips = listOf(
        DayChipUi(coffee, EntryState.HAPPENED, count = 3),
        DayChipUi(workout, EntryState.NOT_HAPPENED),
        DayChipUi(runFull, EntryState.HAPPENED, values = runValues),
        DayChipUi(reading, null),
    )

    val customEntries = listOf(
        CustomEntry("c1", date.toEpochDay(), "Dentist", null, 1),
        CustomEntry("c2", date.toEpochDay(), "Called grandma", "Long chat", 2),
    )

    val populated = DaySheetUiState(
        date = date,
        isToday = true,
        isLoading = false,
        chips = chips,
        customEntries = customEntries,
        customInput = "De",
        suggestions = listOf("Desk cleanup", "Dentist follow-up"),
    )
}
