package dev.vmikk.eventtracker.ui.day

import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.domain.model.ValueKind
import java.time.LocalDate

/** Sample data for previews only. */
internal object DayPreviewData {
    val date: LocalDate = LocalDate.of(2026, 12, 17)

    private fun type(
        id: String,
        name: String,
        emoji: String?,
        index: Int,
        kind: ValueKind = ValueKind.NONE,
        unit: String? = null,
    ) = EventType(
        id = id,
        name = name,
        emoji = emoji,
        color = EventTypePalette.colorFor(index),
        categoryId = null,
        valueKind = kind,
        valueUnit = unit,
        sortOrder = index,
        archived = false,
        createdAt = 0,
        updatedAt = 0,
    )

    val coffee = type("coffee", "Coffee", "☕", 13)
    val workout = type("workout", "Workout", "🏋️", 9)
    val run = type("run", "Run", null, 5, ValueKind.NUMBER, "km")
    val reading = type("reading", "Reading", "📚", 2, ValueKind.DURATION)

    val chips = listOf(
        DayChipUi(coffee, EntryState.HAPPENED, count = 3),
        DayChipUi(workout, EntryState.NOT_HAPPENED),
        DayChipUi(run, EntryState.HAPPENED, value = 5.5),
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
