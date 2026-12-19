package dev.vmikk.eventtracker.ui.types

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.model.EventTypeDraft
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.domain.model.SaveEventTypeResult
import dev.vmikk.eventtracker.domain.model.ValueKind
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import dev.vmikk.eventtracker.ui.navigation.EventTypeEditRoute
import java.text.BreakIterator
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Editor for one event type. `typeId` comes from the [EventTypeEditRoute] (null = create; new types get
 * `EventTypePalette.colorFor(existingCount)` as initial color).
 */
@HiltViewModel
class EventTypeEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val eventTypeRepository: EventTypeRepository,
) : ViewModel() {

    private val typeId: String? = savedStateHandle.toRoute<EventTypeEditRoute>().typeId
    private val state = MutableStateFlow(EventTypeEditUiState(isNew = typeId == null))

    val uiState: StateFlow<EventTypeEditUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            eventTypeRepository.observeCategories().collect { categories ->
                state.update { it.copy(categories = categories.map { c -> CategoryOptionUi(c.id, c.name) }) }
            }
        }
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        if (typeId == null) {
            val count = eventTypeRepository.observeEventTypes(includeArchived = true).first().size
            state.update { it.copy(isLoading = false, color = EventTypePalette.colorFor(count)) }
            return
        }
        val type = eventTypeRepository.getEventType(typeId)
        if (type == null) {
            // Deleted meanwhile: nothing to edit, leave the screen.
            state.update { it.copy(isLoading = false, saved = true) }
            return
        }
        state.update {
            it.copy(
                isLoading = false,
                isNew = false,
                name = type.name,
                emoji = type.emoji.orEmpty(),
                color = type.color,
                categoryId = type.categoryId,
                valueKind = type.valueKind,
                valueUnit = type.valueUnit.orEmpty(),
            )
        }
    }

    fun onNameChange(name: String) = state.update { it.copy(name = name, nameError = null) }

    /**
     * Keeps a single grapheme (emoji). Text typed after the current emoji replaces it, so the user can switch emoji
     * without clearing the field first; otherwise the first grapheme of the input is kept. Empty clears it.
     */
    fun onEmojiChange(emoji: String) = state.update {
        val input = emoji.trim()
        val current = it.emoji
        val typed = if (current.isNotEmpty() && input.length > current.length && input.startsWith(current)) {
            input.removePrefix(current).trim()
        } else {
            input
        }
        it.copy(emoji = firstGrapheme(typed))
    }

    fun onColorChange(color: Int) = state.update { it.copy(color = color) }

    fun onCategoryChange(categoryId: String?) = state.update { it.copy(categoryId = categoryId) }

    /** Creates (or reuses) a category and selects it. */
    fun onCreateCategory(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val category = eventTypeRepository.createCategory(name)
            state.update { it.copy(categoryId = category.id) }
        }
    }

    fun onValueKindChange(kind: ValueKind) = state.update { it.copy(valueKind = kind) }

    fun onValueUnitChange(unit: String) = state.update { it.copy(valueUnit = unit) }

    fun onSave() {
        val current = state.value
        if (current.isSaving || current.isLoading) return
        state.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val draft = EventTypeDraft(
                name = current.name.trim(),
                emoji = current.emoji.ifEmpty { null },
                color = current.color,
                categoryId = current.categoryId,
                valueKind = current.valueKind,
                valueUnit = current.valueUnit.trim().takeIf {
                    current.valueKind == ValueKind.NUMBER && it.isNotEmpty()
                },
            )
            val result = if (typeId == null) {
                eventTypeRepository.create(draft)
            } else {
                eventTypeRepository.update(typeId, draft)
            }
            state.update {
                when (result) {
                    is SaveEventTypeResult.Success -> it.copy(isSaving = false, saved = true)

                    SaveEventTypeResult.BlankName -> it.copy(isSaving = false, nameError = NameError.BLANK)

                    SaveEventTypeResult.NameTaken -> it.copy(isSaving = false, nameError = NameError.TAKEN)

                    // Deleted concurrently: nothing left to save to.
                    SaveEventTypeResult.NotFound -> it.copy(isSaving = false, saved = true)
                }
            }
        }
    }

    private fun firstGrapheme(text: String): String {
        if (text.isEmpty()) return ""
        val iterator = BreakIterator.getCharacterInstance()
        iterator.setText(text)
        return text.substring(0, iterator.next().let { if (it == BreakIterator.DONE) text.length else it })
    }
}
