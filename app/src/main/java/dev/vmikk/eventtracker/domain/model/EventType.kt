package dev.vmikk.eventtracker.domain.model

/**
 * A user-defined kind of event that can be marked per day (e.g. "🏋️ Workout").
 *
 * @property color ARGB color used for the marker when there is no [emoji] and as the chip accent.
 * @property properties named fields filled in when the event happened, ordered by `sortOrder`
 *   (archived ones included; filter for input). See [EventProperty].
 * @property archived archived types are hidden from the day sheet but keep their history.
 */
data class EventType(
    val id: String,
    val name: String,
    val emoji: String?,
    val color: Int,
    val categoryId: String?,
    val sortOrder: Int,
    val archived: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val properties: List<EventProperty> = emptyList(),
) {
    /** Properties offered for input (non-archived), in order. */
    val activeProperties: List<EventProperty> get() = properties.filterNot { it.archived }.sortedBy { it.sortOrder }
}

/** Optional grouping of event types. */
data class Category(
    val id: String,
    val name: String,
    val sortOrder: Int,
)
