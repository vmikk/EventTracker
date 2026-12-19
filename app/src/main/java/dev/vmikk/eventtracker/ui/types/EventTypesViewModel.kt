package dev.vmikk.eventtracker.ui.types

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** CONTRACT (T1.1) — implementation is T1.5. Public API must not change without the lead's approval. */
@HiltViewModel
class EventTypesViewModel @Inject constructor(
    private val eventTypeRepository: EventTypeRepository,
) : ViewModel() {

    val uiState: StateFlow<EventTypesUiState> = MutableStateFlow(EventTypesUiState())

    /** Drag in progress: moves within [EventTypesUiState.active] in memory only. */
    fun onMove(fromIndex: Int, toIndex: Int) {}

    /** Drag finished: persists the current order. */
    fun onMoveFinished() {}

    fun onArchive(id: String) {}

    fun onUnarchive(id: String) {}

    /** Loads the entry count and shows the confirmation. */
    fun onRequestDelete(id: String) {}

    fun onConfirmDelete() {}

    fun onDismissDelete() {}

    fun onMessageShown() {}
}
