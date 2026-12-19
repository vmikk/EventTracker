package dev.vmikk.eventtracker.domain.model

/**
 * A user-defined kind of event that can be marked per day (e.g. "🏋️ Workout").
 *
 * @property color ARGB color used for the marker when there is no [emoji] and as the chip accent.
 * @property valueKind whether a "happened" entry carries a numeric value (see [ValueKind]).
 * @property valueUnit free-text unit shown next to the value, e.g. "km" or "pages".
 * @property archived archived types are hidden from the day sheet but keep their history.
 */
data class EventType(
    val id: String,
    val name: String,
    val emoji: String?,
    val color: Int,
    val categoryId: String?,
    val valueKind: ValueKind,
    val valueUnit: String?,
    val sortOrder: Int,
    val archived: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

/** Whether entries of an [EventType] carry a value besides their state. */
enum class ValueKind {
    NONE,
    NUMBER,

    /** Value is stored in minutes. */
    DURATION,
}

/** Optional grouping of event types. */
data class Category(
    val id: String,
    val name: String,
    val sortOrder: Int,
)
