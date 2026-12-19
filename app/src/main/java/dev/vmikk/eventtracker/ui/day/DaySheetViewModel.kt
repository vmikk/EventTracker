package dev.vmikk.eventtracker.ui.day

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.repository.CustomEntryRepository
import dev.vmikk.eventtracker.domain.repository.DayEntryRepository
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** CONTRACT (T1.1) — implementation is T1.4. Public API must not change without the lead's approval. */
@HiltViewModel
class DaySheetViewModel @Inject constructor(
    private val eventTypeRepository: EventTypeRepository,
    private val dayEntryRepository: DayEntryRepository,
    private val customEntryRepository: CustomEntryRepository,
    private val clock: Clock,
) : ViewModel() {

    val uiState: StateFlow<DaySheetUiState> = MutableStateFlow(DaySheetUiState())

    /** Called by the sheet whenever its `date` parameter changes. Clears input, prompts and editors. */
    fun setDate(date: LocalDate) {}

    /** Cycles unset → HAPPENED → NOT_HAPPENED → unset. Going to HAPPENED on a NUMBER/DURATION type opens the prompt. */
    fun onChipClick(typeId: String) {}

    fun onChipLongClick(typeId: String) {}

    /** [value] null = skip (entry stays HAPPENED without value). */
    fun onValueSubmit(typeId: String, value: Double?) {}

    fun onValuePromptDismiss() {}

    /** [state] null = unset (deletes the entry). */
    fun onDetailSave(typeId: String, state: EntryState?, count: Int, value: Double?, note: String?) {}

    fun onDetailDismiss() {}

    fun onCustomInputChange(text: String) {}

    /** Adds [DaySheetUiState.customInput]; on success clears the input. */
    fun onAddCustom() {}

    /** Picking a suggestion adds it immediately. */
    fun onSuggestionClick(text: String) {}

    fun onDeleteCustom(id: String) {}

    fun onUndoDelete() {}

    fun onConvertCustom(id: String) {}

    fun onMessageShown() {}
}
