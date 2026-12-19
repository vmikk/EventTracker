package dev.vmikk.eventtracker.domain.model

/** Kind of an [EventProperty]; decides how its values are entered, stored and aggregated. See docs/data-model.md. */
enum class PropertyKind {
    /** Decimal number with an optional unit ("km"). */
    NUMBER,

    /** Whole minutes. */
    DURATION,
    BOOLEAN,

    /** Exactly one (or no) option selected. */
    SINGLE_CHOICE,

    /** Any subset of options selected. */
    MULTI_CHOICE,

    /** Short free text. */
    TEXT,
    ;

    val isChoice: Boolean get() = this == SINGLE_CHOICE || this == MULTI_CHOICE
}

/** One selectable option of a choice property. The id is stable across renames. */
data class PropertyOption(
    val id: String,
    val label: String,
    val sortOrder: Int,
    val archived: Boolean = false,
)

/**
 * A named, typed field of an event type, filled in when the event happened ("Distance", "Time of day").
 *
 * @property unit only meaningful for [PropertyKind.NUMBER].
 * @property options only for choice kinds, ordered by `sortOrder` (archived options included; filter for input).
 * @property archived hidden from input, history kept.
 */
data class EventProperty(
    val id: String,
    val eventTypeId: String,
    val name: String,
    val kind: PropertyKind,
    val unit: String? = null,
    val options: List<PropertyOption> = emptyList(),
    val sortOrder: Int,
    val archived: Boolean = false,
)

/** A recorded value of one property on one day entry. */
sealed interface PropertyValue {
    data class Number(val value: Double) : PropertyValue

    data class Duration(val minutes: Int) : PropertyValue

    data class Bool(val value: Boolean) : PropertyValue

    /** Selected option ids; at most one for [PropertyKind.SINGLE_CHOICE]. Empty = nothing selected (not stored). */
    data class Choice(val optionIds: Set<String>) : PropertyValue

    data class Text(val value: String) : PropertyValue
}

/**
 * Whether [value] can be stored for this property: matching kind, known non-blank payload, options belonging to this
 * property (archived options are allowed so old selections survive edits), at most one option for SINGLE_CHOICE.
 */
fun EventProperty.accepts(value: PropertyValue): Boolean = when (value) {
    is PropertyValue.Number -> kind == PropertyKind.NUMBER && value.value.isFinite()

    is PropertyValue.Duration -> kind == PropertyKind.DURATION && value.minutes >= 0

    is PropertyValue.Bool -> kind == PropertyKind.BOOLEAN

    is PropertyValue.Text -> kind == PropertyKind.TEXT && value.value.isNotBlank()

    is PropertyValue.Choice ->
        kind.isChoice &&
            value.optionIds.isNotEmpty() &&
            (kind == PropertyKind.MULTI_CHOICE || value.optionIds.size == 1) &&
            value.optionIds.all { id -> options.any { it.id == id } }
}

/** Keeps only the entries of [values] that belong to one of [properties] and are accepted by it. */
fun sanitizeValues(properties: List<EventProperty>, values: Map<String, PropertyValue>): Map<String, PropertyValue> {
    val byId = properties.associateBy { it.id }
    return values.filter { (id, value) -> byId[id]?.accepts(value) == true }
}
