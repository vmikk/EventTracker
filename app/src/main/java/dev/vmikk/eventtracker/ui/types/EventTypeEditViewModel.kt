package dev.vmikk.eventtracker.ui.types

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.model.ValueKind
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * CONTRACT (T1.1) — implementation is T1.5. Reads `typeId` via `savedStateHandle.toRoute<EventTypeEditRoute>()`
 * (null = create; new types get `EventTypePalette.colorFor(existingCount)` as initial color).
 */
@HiltViewModel
class EventTypeEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val eventTypeRepository: EventTypeRepository,
) : ViewModel() {

    val uiState: StateFlow<EventTypeEditUiState> = MutableStateFlow(EventTypeEditUiState())

    fun onNameChange(name: String) {}

    /** Keeps only the first grapheme (emoji) of [emoji]; empty clears it. */
    fun onEmojiChange(emoji: String) {}

    fun onColorChange(color: Int) {}

    fun onCategoryChange(categoryId: String?) {}

    /** Creates (or reuses) a category and selects it. */
    fun onCreateCategory(name: String) {}

    fun onValueKindChange(kind: ValueKind) {}

    fun onValueUnitChange(unit: String) {}

    fun onSave() {}
}
