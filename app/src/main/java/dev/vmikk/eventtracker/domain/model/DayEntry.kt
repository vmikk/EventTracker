package dev.vmikk.eventtracker.domain.model

/**
 * Recorded state of an event type on a day. An "unset" state is represented by the absence of an entry
 * (`null` where an [EntryState] is expected).
 */
enum class EntryState {
    HAPPENED,

    /** An explicit, conscious record that the event did NOT occur — distinct from "forgot to log". */
    NOT_HAPPENED,
}

/** Tap cycle on the day sheet: unset → happened → didn't happen → unset. */
fun EntryState?.next(): EntryState? = when (this) {
    null -> EntryState.HAPPENED
    EntryState.HAPPENED -> EntryState.NOT_HAPPENED
    EntryState.NOT_HAPPENED -> null
}

/**
 * The state of one [EventType] on one day.
 *
 * @property epochDay day as [java.time.LocalDate.toEpochDay].
 * @property count how many times it happened (e.g. "3 coffees"); at least 1.
 * @property values recorded property values by property id (only for [EntryState.HAPPENED]; empty otherwise).
 */
data class DayEntry(
    val epochDay: Long,
    val eventTypeId: String,
    val state: EntryState,
    val count: Int = 1,
    val values: Map<String, PropertyValue> = emptyMap(),
    val note: String? = null,
    val updatedAt: Long,
)

/** A free-text one-off event on a day, e.g. "Dentist". */
data class CustomEntry(
    val id: String,
    val epochDay: Long,
    val text: String,
    val note: String? = null,
    val createdAt: Long,
) {
    val textNorm: String get() = normalizeCustomText(text)
}

/** Normalized form of a custom entry text used for duplicate detection, autocomplete and stats. */
fun normalizeCustomText(text: String): String = text.trim().lowercase()
