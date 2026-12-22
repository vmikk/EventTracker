package dev.vmikk.eventtracker.ui.types

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.model.EventTypeDraft
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.domain.model.OptionDraft
import dev.vmikk.eventtracker.domain.model.PropertyDraft
import dev.vmikk.eventtracker.domain.model.PropertyError
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.SaveEventTypeResult
import dev.vmikk.eventtracker.domain.model.toDraft
import dev.vmikk.eventtracker.domain.model.validatePropertyDrafts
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
 * the next unused palette color as initial color).
 */
@HiltViewModel
class EventTypeEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val eventTypeRepository: EventTypeRepository,
) : ViewModel() {

    private val typeId: String? = savedStateHandle.toRoute<EventTypeEditRoute>().typeId
    private val state = MutableStateFlow(EventTypeEditUiState(isNew = typeId == null))

    val uiState: StateFlow<EventTypeEditUiState> = state.asStateFlow()

    /** Kinds of the stored properties, to validate that kinds of existing properties are not changed. */
    private var storedKinds: Map<String, PropertyKind> = emptyMap()
    private var newKeyCounter = 0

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
            val usedColors = eventTypeRepository.observeEventTypes(includeArchived = true).first().map { it.color }
            state.update { it.copy(isLoading = false, color = EventTypePalette.nextColor(usedColors)) }
            return
        }
        val type = eventTypeRepository.getEventType(typeId)
        if (type == null) {
            // Deleted meanwhile: nothing to edit, leave the screen.
            state.update { it.copy(isLoading = false, saved = true) }
            return
        }
        storedKinds = type.properties.associate { it.id to it.kind }
        val rows = type.properties.sortedBy { it.sortOrder }.map { property ->
            PropertyRowUi(
                key = property.id,
                draft = property.toDraft(),
                valueCount = eventTypeRepository.countPropertyValues(property.id),
            )
        }
        state.update {
            it.copy(
                isLoading = false,
                isNew = false,
                name = type.name,
                emoji = type.emoji.orEmpty(),
                color = type.color,
                categoryId = type.categoryId,
                properties = rows,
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

    /** Opens the property dialog for a new property. */
    fun onAddProperty() = state.update {
        it.copy(
            propertyEditor = PropertyEditorUi(
                key = null,
                initial = PropertyDraft(name = "", kind = PropertyKind.NUMBER),
                kindLocked = false,
            ),
        )
    }

    /** Opens the property dialog for the property [key] (loads option use counts for stored options). */
    fun onEditProperty(key: String) {
        val row = state.value.properties.firstOrNull { it.key == key } ?: return
        viewModelScope.launch {
            val editor = editorFor(row, error = null)
            state.update { it.copy(propertyEditor = editor) }
        }
    }

    private suspend fun editorFor(row: PropertyRowUi, error: PropertyError?) = PropertyEditorUi(
        key = row.key,
        initial = row.draft,
        kindLocked = row.draft.id != null,
        error = error,
        optionUses = row.draft.options.mapNotNull { option -> option.id }
            .associateWith { id -> eventTypeRepository.countOptionUses(id) },
    )

    /**
     * Applies the dialog result to the list (add or replace). Validates the submitted property against the other
     * ones (`validatePropertyDrafts`, incl. duplicate names); on error keeps the dialog open with
     * [PropertyEditorUi.error] set.
     */
    fun onPropertyEditorSubmit(draft: PropertyDraft) {
        val current = state.value
        val editor = current.propertyEditor ?: return
        val normalized = normalize(draft)
        val others = current.properties.filter { it.key != editor.key }
        // Only the submitted property is judged here: the others are reduced to their names, so the first (and only
        // possible) error is reported for the submitted draft, which is validated last.
        val peers = others.map { it.draft.name }
            .filter { it.isNotBlank() }
            .map { PropertyDraft(name = it, kind = PropertyKind.NUMBER) }
        val error = validatePropertyDrafts(peers + normalized, storedKinds)?.error
        if (error != null) {
            state.update { it.copy(propertyEditor = editor.copy(error = error)) }
            return
        }
        state.update {
            val rows = it.properties
            val index = rows.indexOfFirst { row -> row.key == editor.key }
            val updated = if (index >= 0) {
                rows.toMutableList().also { list -> list[index] = rows[index].copy(draft = normalized) }
            } else {
                rows + PropertyRowUi(key = "new-${++newKeyCounter}", draft = normalized)
            }
            it.copy(properties = updated, propertyEditor = null)
        }
    }

    private fun normalize(draft: PropertyDraft) = draft.copy(
        name = draft.name.trim(),
        unit = if (draft.kind == PropertyKind.NUMBER) draft.unit?.trim()?.ifEmpty { null } else null,
        options = if (draft.kind.isChoice) {
            draft.options.map { OptionDraft(it.id, it.label.trim(), it.archived) }
        } else {
            emptyList()
        },
    )

    fun onPropertyEditorDismiss() = state.update { it.copy(propertyEditor = null) }

    /** Reorders the list (drag and drop). */
    fun onMoveProperty(from: Int, to: Int) = state.update {
        val rows = it.properties
        if (from !in rows.indices || to !in rows.indices || from == to) {
            it
        } else {
            val list = rows.toMutableList()
            list.add(to, list.removeAt(from))
            it.copy(properties = list)
        }
    }

    /** Removes [key]; asks first ([EventTypeEditUiState.pendingPropertyRemoval]) when it has recorded values. */
    fun onRemoveProperty(key: String) = state.update {
        val row = it.properties.firstOrNull { row -> row.key == key } ?: return@update it
        if (row.valueCount > 0) {
            it.copy(pendingPropertyRemoval = PendingPropertyRemovalUi(key, row.draft.name, row.valueCount))
        } else {
            it.copy(properties = it.properties - row)
        }
    }

    fun onConfirmPropertyRemoval() = state.update {
        val pending = it.pendingPropertyRemoval ?: return@update it
        it.copy(
            properties = it.properties.filterNot { row -> row.key == pending.key },
            pendingPropertyRemoval = null,
        )
    }

    fun onDismissPropertyRemoval() = state.update { it.copy(pendingPropertyRemoval = null) }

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
                properties = current.properties.map { it.draft },
            )
            val result = if (typeId == null) {
                eventTypeRepository.create(draft)
            } else {
                eventTypeRepository.update(typeId, draft)
            }
            val invalidEditor = (result as? SaveEventTypeResult.InvalidProperty)?.let { invalid ->
                current.properties.getOrNull(invalid.index)?.let { row -> editorFor(row, invalid.error) }
            }
            state.update {
                when (result) {
                    is SaveEventTypeResult.Success -> it.copy(isSaving = false, saved = true)

                    SaveEventTypeResult.BlankName -> it.copy(isSaving = false, nameError = NameError.BLANK)

                    SaveEventTypeResult.NameTaken -> it.copy(isSaving = false, nameError = NameError.TAKEN)

                    // Deleted concurrently: nothing left to save to.
                    SaveEventTypeResult.NotFound -> it.copy(isSaving = false, saved = true)

                    is SaveEventTypeResult.InvalidProperty -> it.copy(isSaving = false, propertyEditor = invalidEditor)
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
