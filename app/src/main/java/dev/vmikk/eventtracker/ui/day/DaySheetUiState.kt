package dev.vmikk.eventtracker.ui.day

import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import java.time.LocalDate

/**
 * @property chips one per non-archived event type, in user order.
 * @property customInput current text of the "add custom event" field.
 * @property suggestions autocomplete for [customInput] (past custom texts, excluding ones already on this day).
 * @property valuePrompt inline value input shown after a NUMBER/DURATION type was tapped to HAPPENED.
 * @property detailEditor long-press editor (count, value, note) or null.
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

/** `state == null` means unset. */
data class DayChipUi(
    val type: EventType,
    val state: EntryState?,
    val count: Int = 1,
    val value: Double? = null,
    val note: String? = null,
)

data class ValuePromptUi(
    val type: EventType,
    val initialValue: Double?,
)

data class EntryDetailUi(
    val type: EventType,
    val state: EntryState?,
    val count: Int,
    val value: Double?,
    val note: String?,
)

sealed interface DaySheetMessage {
    data class Duplicate(val text: String) : DaySheetMessage

    /** Snackbar with an Undo action → `onUndoDelete()`. */
    data class Deleted(val entry: CustomEntry) : DaySheetMessage

    data class Converted(val typeName: String, val count: Int) : DaySheetMessage
}
