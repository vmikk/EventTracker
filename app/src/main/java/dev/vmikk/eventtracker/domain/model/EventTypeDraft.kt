package dev.vmikk.eventtracker.domain.model

/** User-editable fields of an [EventType]; ids, ordering and timestamps are assigned by the repository. */
data class EventTypeDraft(
    val name: String,
    val emoji: String?,
    val color: Int,
    val categoryId: String? = null,
    val valueKind: ValueKind = ValueKind.NONE,
    val valueUnit: String? = null,
)

fun EventType.toDraft(): EventTypeDraft = EventTypeDraft(
    name = name,
    emoji = emoji,
    color = color,
    categoryId = categoryId,
    valueKind = valueKind,
    valueUnit = valueUnit,
)

sealed interface SaveEventTypeResult {
    data class Success(val eventType: EventType) : SaveEventTypeResult

    /** Name is empty after trimming. */
    data object BlankName : SaveEventTypeResult

    /** Another non-archived type already has this name (case-insensitive, trimmed). */
    data object NameTaken : SaveEventTypeResult

    /** Update target does not exist (deleted concurrently). */
    data object NotFound : SaveEventTypeResult
}

sealed interface AddCustomEntryResult {
    data class Added(val entry: CustomEntry) : AddCustomEntryResult
    data object Blank : AddCustomEntryResult

    /** An entry with the same normalized text already exists on that day. */
    data class Duplicate(val existing: CustomEntry) : AddCustomEntryResult
}

sealed interface ConvertCustomEntryResult {
    /**
     * @property eventType the created type, or the existing non-archived type with the same name that was reused.
     * @property convertedCount number of custom entries (across all days) turned into HAPPENED day entries.
     */
    data class Converted(val eventType: EventType, val convertedCount: Int) : ConvertCustomEntryResult
    data object NotFound : ConvertCustomEntryResult
}
