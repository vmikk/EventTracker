package dev.vmikk.eventtracker.ui.types

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.SaveEventTypeResult
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** State holder of the event-type management list. */
@HiltViewModel
class EventTypesViewModel @Inject constructor(
    private val eventTypeRepository: EventTypeRepository,
) : ViewModel() {

    /** Latest repository snapshot (active + archived). */
    private val types = MutableStateFlow<List<EventType>?>(null)

    /** Local order of active ids while a drag is in progress / being persisted. */
    private val orderOverride = MutableStateFlow<List<String>?>(null)
    private var dragging = false
    private val pendingDelete = MutableStateFlow<PendingDeleteUi?>(null)
    private val message = MutableStateFlow<EventTypesMessage?>(null)

    val uiState: StateFlow<EventTypesUiState> = combine(
        types,
        eventTypeRepository.observeCategories(),
        orderOverride,
        pendingDelete,
        message,
    ) { all, categories, override, delete, msg ->
        if (all == null) {
            EventTypesUiState(isLoading = true)
        } else {
            val names = categories.associate { it.id to it.name }
            fun row(type: EventType) = EventTypeRowUi(type, type.categoryId?.let(names::get))
            EventTypesUiState(
                isLoading = false,
                active = orderActive(all.filterNot { it.archived }, override).map(::row),
                archived = all.filter { it.archived }.sortedBy { it.name.lowercase() }.map(::row),
                pendingDelete = delete,
                message = msg,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), EventTypesUiState())

    init {
        viewModelScope.launch {
            eventTypeRepository.observeEventTypes(includeArchived = true).collect { list ->
                types.value = list
                dropOverrideIfPersisted()
            }
        }
    }

    /** Drag in progress: moves within [EventTypesUiState.active] in memory only. */
    fun onMove(fromIndex: Int, toIndex: Int) {
        val ids = currentActiveIds().toMutableList()
        if (fromIndex !in ids.indices || toIndex !in ids.indices || fromIndex == toIndex) return
        ids.add(toIndex, ids.removeAt(fromIndex))
        dragging = true
        orderOverride.value = ids
    }

    /** Drag finished: persists the current order. */
    fun onMoveFinished() {
        dragging = false
        val ids = orderOverride.value ?: return
        viewModelScope.launch {
            eventTypeRepository.reorder(ids)
            dropOverrideIfPersisted()
        }
    }

    fun onArchive(id: String) {
        viewModelScope.launch { eventTypeRepository.setArchived(id, archived = true) }
    }

    fun onUnarchive(id: String) {
        viewModelScope.launch {
            val result = eventTypeRepository.setArchived(id, archived = false)
            if (result is SaveEventTypeResult.NameTaken) {
                val name = types.value?.firstOrNull { it.id == id }?.name ?: return@launch
                message.value = EventTypesMessage.UnarchiveNameTaken(name)
            }
        }
    }

    /** Loads the entry count and shows the confirmation. */
    fun onRequestDelete(id: String) {
        viewModelScope.launch {
            val type = eventTypeRepository.getEventType(id) ?: return@launch
            pendingDelete.value = PendingDeleteUi(type, eventTypeRepository.countDayEntries(id))
        }
    }

    fun onConfirmDelete() {
        val pending = pendingDelete.value ?: return
        pendingDelete.value = null
        viewModelScope.launch { eventTypeRepository.delete(pending.type.id) }
    }

    fun onDismissDelete() {
        pendingDelete.value = null
    }

    fun onMessageShown() {
        message.update { null }
    }

    private fun repoActiveIds(): List<String> =
        orderActive(types.value.orEmpty().filterNot { it.archived }, null).map { it.id }

    private fun currentActiveIds(): List<String> =
        orderActive(types.value.orEmpty().filterNot { it.archived }, orderOverride.value).map { it.id }

    private fun dropOverrideIfPersisted() {
        val override = orderOverride.value ?: return
        if (!dragging && override == repoActiveIds()) orderOverride.value = null
    }

    /** Applies [override] to [active]; ids missing from it keep repository order at the end. */
    private fun orderActive(active: List<EventType>, override: List<String>?): List<EventType> {
        val sorted = active.sortedBy { it.sortOrder }
        if (override == null) return sorted
        val byId = sorted.associateBy { it.id }
        val ordered = override.mapNotNull(byId::get)
        return ordered + sorted.filter { it.id !in override }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
