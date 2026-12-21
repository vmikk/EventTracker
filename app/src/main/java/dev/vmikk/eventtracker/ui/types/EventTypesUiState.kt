package dev.vmikk.eventtracker.ui.types

import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.PropertyDraft
import dev.vmikk.eventtracker.domain.model.PropertyError

/**
 * @property active non-archived types in user order (reflects in-progress drag moves).
 * @property archived archived types, by name.
 */
data class EventTypesUiState(
    val isLoading: Boolean = true,
    val active: List<EventTypeRowUi> = emptyList(),
    val archived: List<EventTypeRowUi> = emptyList(),
    val pendingDelete: PendingDeleteUi? = null,
    val message: EventTypesMessage? = null,
)

/** One row of the event-types list: the type and its category name, if any. */
data class EventTypeRowUi(
    val type: EventType,
    val categoryName: String?,
)

/** Delete confirmation: [entryCount] day entries will be removed. */
data class PendingDeleteUi(
    val type: EventType,
    val entryCount: Int,
)

/** One-off message shown on the event-types list. */
sealed interface EventTypesMessage {
    /** Unarchive failed because an active type has the same name. */
    data class UnarchiveNameTaken(val name: String) : EventTypesMessage
}

/**
 * Editor form. [nameError] is set after a failed save (or live for blank after first edit).
 * [saved] becomes true after a successful save; the screen then calls its `onDone`.
 *
 * Property edits are local until [EventTypeEditViewModel.onSave] (one repository update).
 * @property properties current property list in order (drag to reorder).
 * @property propertyEditor open add/edit property dialog, or null.
 * @property pendingPropertyRemoval confirmation for removing a property that has recorded values, or null.
 */
data class EventTypeEditUiState(
    val isLoading: Boolean = true,
    val isNew: Boolean = true,
    val name: String = "",
    val emoji: String = "",
    val color: Int = 0,
    val categoryId: String? = null,
    val categories: List<CategoryOptionUi> = emptyList(),
    val properties: List<PropertyRowUi> = emptyList(),
    val propertyEditor: PropertyEditorUi? = null,
    val pendingPropertyRemoval: PendingPropertyRemovalUi? = null,
    val nameError: NameError? = null,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
)

/** A category choice in the event-type editor. */
data class CategoryOptionUi(val id: String, val name: String)

/** Why an event type name is rejected. */
enum class NameError { BLANK, TAKEN }

/**
 * One property in the editor list. [key] is stable for the editing session: the stored property id, or a local
 * `new-N` key for properties added in this session (then `draft.id` is null).
 * [valueCount] number of recorded values (0 for new properties).
 */
data class PropertyRowUi(
    val key: String,
    val draft: PropertyDraft,
    val valueCount: Int = 0,
)

/**
 * Add/edit dialog for one property. [key] null = adding a new property. [kindLocked] for stored properties (their
 * kind cannot change). [error] after a rejected submit. [optionUses] stored option id → number of entries using it
 * (to warn before deleting a used option; archiving keeps history).
 */
data class PropertyEditorUi(
    val key: String?,
    val initial: PropertyDraft,
    val kindLocked: Boolean,
    val error: PropertyError? = null,
    val optionUses: Map<String, Int> = emptyMap(),
)

/** Removing the property [key] will delete [valueCount] recorded values on save. */
data class PendingPropertyRemovalUi(
    val key: String,
    val name: String,
    val valueCount: Int,
)
