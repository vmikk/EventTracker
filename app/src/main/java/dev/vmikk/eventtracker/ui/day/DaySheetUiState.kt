package dev.vmikk.eventtracker.ui.day

import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.PropertyValue
import java.time.LocalDate

/**
 * @property chips one per non-archived event type, in user order.
 * @property customInput current text of the "add custom event" field.
 * @property suggestions autocomplete for [customInput] (past custom texts, excluding ones already on this day).
 * @property valuePrompt inline property inputs shown after a type with active properties was tapped to HAPPENED.
 * @property detailEditor long-press editor (state, count, property values, note) or null.
 * @property message one-shot message; the UI shows it (snackbar) and then calls `onMessageShown()`.
 */
data class DaySheetUiState(
    val date: LocalDate? = null,
    val isToday: Boolean = false,
    val isLoading: Boolean = true,
    val chips: List<DayChipUi> = emptyList(),
    val customEntries: List<CustomEntry> = emptyList(),
    val customInput: String = "",
    val suggestions: List<String> = emptyList(),
    val valuePrompt: ValuePromptUi? = null,
    val detailEditor: EntryDetailUi? = null,
    val message: DaySheetMessage? = null,
)

/**
 * `state == null` means unset. [values] are the recorded property values (property id → value), only for HAPPENED;
 * look properties up in `type.properties` (may include archived ones that still have values).
 */
data class DayChipUi(
    val type: EventType,
    val state: EntryState?,
    val count: Int = 1,
    val values: Map<String, PropertyValue> = emptyMap(),
    val note: String? = null,
)

/** Inputs for `type.activeProperties`, prefilled with [initialValues]. */
data class ValuePromptUi(
    val type: EventType,
    val initialValues: Map<String, PropertyValue>,
)

/** Data shown in the entry detail dialog. */
data class EntryDetailUi(
    val type: EventType,
    val state: EntryState?,
    val count: Int,
    val values: Map<String, PropertyValue>,
    val note: String?,
)

/** One-off message shown on the day sheet. */
sealed interface DaySheetMessage {
    data class Duplicate(val text: String) : DaySheetMessage

    /** Snackbar with an Undo action → `onUndoDelete()`. */
    data class Deleted(val entry: CustomEntry) : DaySheetMessage

    data class Converted(val typeName: String, val count: Int) : DaySheetMessage
}
