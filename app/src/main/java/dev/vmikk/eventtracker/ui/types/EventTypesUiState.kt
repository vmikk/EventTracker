package dev.vmikk.eventtracker.ui.types

import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.ValueKind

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

data class EventTypeRowUi(
    val type: EventType,
    val categoryName: String?,
)

/** Delete confirmation: [entryCount] day entries will be removed. */
data class PendingDeleteUi(
    val type: EventType,
    val entryCount: Int,
)

sealed interface EventTypesMessage {
    /** Unarchive failed because an active type has the same name. */
    data class UnarchiveNameTaken(val name: String) : EventTypesMessage
}

/**
 * Editor form. [nameError] is set after a failed save (or live for blank after first edit).
 * [saved] becomes true after a successful save; the screen then calls its `onDone`.
 */
data class EventTypeEditUiState(
    val isLoading: Boolean = true,
    val isNew: Boolean = true,
    val name: String = "",
    val emoji: String = "",
    val color: Int = 0,
    val categoryId: String? = null,
    val categories: List<CategoryOptionUi> = emptyList(),
    val valueKind: ValueKind = ValueKind.NONE,
    val valueUnit: String = "",
    val nameError: NameError? = null,
    val isSaving: Boolean = false,
    val saved: Boolean = false,
)

data class CategoryOptionUi(val id: String, val name: String)

enum class NameError { BLANK, TAKEN }
