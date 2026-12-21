package dev.vmikk.eventtracker.domain.model

/** User-editable fields of an [EventType]; ids, ordering and timestamps are assigned by the repository. */
data class EventTypeDraft(
    val name: String,
    val emoji: String?,
    val color: Int,
    val categoryId: String? = null,
    val properties: List<PropertyDraft> = emptyList(),
)

/**
 * Desired state of one property. [id] null = new property. On update, existing properties of the type that are not
 * listed are DELETED with their values; list order becomes `sortOrder`. [kind] of an existing property cannot change.
 * [unit] is kept only for NUMBER; [options] only for choice kinds (same list semantics as properties).
 */
data class PropertyDraft(
    val id: String? = null,
    val name: String,
    val kind: PropertyKind,
    val unit: String? = null,
    val options: List<OptionDraft> = emptyList(),
    val archived: Boolean = false,
)

/** Desired state of one option; [id] null = new. Unlisted existing options are deleted with their selections. */
data class OptionDraft(
    val id: String? = null,
    val label: String,
    val archived: Boolean = false,
)

/** Editable copy of this type for the event-type editor. */
fun EventType.toDraft(): EventTypeDraft = EventTypeDraft(
    name = name,
    emoji = emoji,
    color = color,
    categoryId = categoryId,
    properties = properties.sortedBy { it.sortOrder }.map { it.toDraft() },
)

/** Editable copy of this property for the event-type editor. */
fun EventProperty.toDraft(): PropertyDraft = PropertyDraft(
    id = id,
    name = name,
    kind = kind,
    unit = unit,
    options = options.sortedBy { it.sortOrder }.map { OptionDraft(it.id, it.label, it.archived) },
    archived = archived,
)

/** Why a [PropertyDraft] was rejected. */
enum class PropertyError {
    BLANK_NAME,
    DUPLICATE_NAME,

    /** Choice property without any non-archived option. */
    NO_OPTIONS,
    BLANK_OPTION,
    DUPLICATE_OPTION,

    /** Existing property's kind differs from the stored one. */
    KIND_CHANGED,
}

/** Outcome of saving an event type from the editor. */
sealed interface SaveEventTypeResult {
    data class Success(val eventType: EventType) : SaveEventTypeResult

    /** Name is empty after trimming. */
    data object BlankName : SaveEventTypeResult

    /** Another non-archived type already has this name (case-insensitive, trimmed). */
    data object NameTaken : SaveEventTypeResult

    /** Update target does not exist (deleted concurrently). */
    data object NotFound : SaveEventTypeResult

    /** Property at [index] of the draft list is invalid. Nothing was saved. */
    data class InvalidProperty(val index: Int, val error: PropertyError) : SaveEventTypeResult
}

/** Outcome of adding a free-text custom entry to a day. */
sealed interface AddCustomEntryResult {
    data class Added(val entry: CustomEntry) : AddCustomEntryResult
    data object Blank : AddCustomEntryResult

    /** An entry with the same normalized text already exists on that day. */
    data class Duplicate(val existing: CustomEntry) : AddCustomEntryResult
}

/** Outcome of converting matching custom entries into day entries of an event type. */
sealed interface ConvertCustomEntryResult {
    /**
     * @property eventType the created type, or the existing non-archived type with the same name that was reused.
     * @property convertedCount number of custom entries (across all days) turned into HAPPENED day entries.
     */
    data class Converted(val eventType: EventType, val convertedCount: Int) : ConvertCustomEntryResult
    data object NotFound : ConvertCustomEntryResult
}

/**
 * Validates [drafts] per docs/data-model.md. [existingKinds] maps ids of the type's stored properties to their kinds
 * (empty for a new type). Returns the first problem, or null when all drafts are valid.
 */
fun validatePropertyDrafts(
    drafts: List<PropertyDraft>,
    existingKinds: Map<String, PropertyKind> = emptyMap(),
): SaveEventTypeResult.InvalidProperty? {
    val seen = mutableSetOf<String>()
    drafts.forEachIndexed { index, draft ->
        val error = propertyDraftError(draft, existingKinds, seen)
        if (error != null) return SaveEventTypeResult.InvalidProperty(index, error)
    }
    return null
}

private fun propertyDraftError(
    draft: PropertyDraft,
    existingKinds: Map<String, PropertyKind>,
    seenNames: MutableSet<String>,
): PropertyError? {
    val name = draft.name.trim()
    val storedKind = draft.id?.let { existingKinds[it] }
    return when {
        name.isEmpty() -> PropertyError.BLANK_NAME

        !seenNames.add(name.lowercase()) -> PropertyError.DUPLICATE_NAME

        storedKind != null && storedKind != draft.kind -> PropertyError.KIND_CHANGED

        !draft.kind.isChoice -> null

        draft.options.any { it.label.isBlank() } -> PropertyError.BLANK_OPTION

        draft.options.map { it.label.trim().lowercase() }.let { it.size != it.toSet().size } ->
            PropertyError.DUPLICATE_OPTION

        draft.options.none { !it.archived } -> PropertyError.NO_OPTIONS

        else -> null
    }
}
