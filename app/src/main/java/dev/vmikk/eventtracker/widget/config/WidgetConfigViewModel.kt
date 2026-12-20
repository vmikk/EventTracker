package dev.vmikk.eventtracker.widget.config

import android.appwidget.AppWidgetManager
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import dev.vmikk.eventtracker.domain.widget.WidgetConfigRepository
import dev.vmikk.eventtracker.widget.MAX_TYPES
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State of [WidgetConfigScreen].
 * @property types active event types in the user's order; `null` while loading.
 * @property chooseMode "Choose event types" selected (otherwise "Automatic").
 * @property checkedIds checked type ids (kept when switching modes; may contain ids that are no longer active).
 * @property saving the save is in progress (further taps are ignored).
 */
data class WidgetConfigUiState(
    val types: List<EventType>? = null,
    val chooseMode: Boolean = false,
    val checkedIds: Set<String> = emptySet(),
    val saving: Boolean = false,
) {
    /** Nothing interactive until the initial choice and the types are read. */
    val loading: Boolean get() = types == null

    /** Checked ids that are active types, in the user's order. */
    val selectedIdsInOrder: List<String>
        get() = types.orEmpty().map { it.id }.filter { it in checkedIds }

    /** The list is available only when there is something to choose from. */
    val hasTypes: Boolean get() = !types.isNullOrEmpty()

    /** More types cannot be checked (the widget never shows more than [MAX_TYPES]). */
    val limitReached: Boolean get() = selectedIdsInOrder.size >= MAX_TYPES

    /** Save is possible: loaded, idle, and in Choose mode at least one type is checked. */
    val canSave: Boolean
        get() = !loading && !saving && (!chooseMode || !hasTypes || selectedIdsInOrder.isNotEmpty())

    /** Whether the checkbox of [id] can be toggled. */
    fun isEnabled(id: String): Boolean = !saving && (id in checkedIds || !limitReached)
}

/** ViewModel of the widget configuration screen; the widget id comes from the activity's intent extras. */
@HiltViewModel
class WidgetConfigViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val widgetConfig: WidgetConfigRepository,
    eventTypes: EventTypeRepository,
) : ViewModel() {
    private val appWidgetId: Int =
        savedStateHandle.get<Int>(AppWidgetManager.EXTRA_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID

    private val _uiState = MutableStateFlow(WidgetConfigUiState())

    /** Current UI state. */
    val uiState: StateFlow<WidgetConfigUiState> = _uiState.asStateFlow()

    private val savedEvents = Channel<Unit>(Channel.BUFFERED)

    /** One-shot signal emitted once the choice has been written; the screen turns it into `onSaved()`. */
    val saved = savedEvents.receiveAsFlow()

    init {
        viewModelScope.launch {
            val initial = widgetConfig.observeTypeIds(appWidgetId).first()
            var first = true
            eventTypes.observeEventTypes(includeArchived = false).collect { types ->
                _uiState.update { current ->
                    if (first) {
                        current.copy(
                            types = types,
                            chooseMode = initial != null,
                            checkedIds = initial.orEmpty().toSet(),
                        )
                    } else {
                        current.copy(types = types)
                    }
                }
                first = false
            }
        }
    }

    /** "Automatic" selected. */
    fun onAutomaticSelected() = _uiState.update { it.copy(chooseMode = false) }

    /** "Choose event types" selected; the earlier checked set is kept. */
    fun onChooseSelected() = _uiState.update { it.copy(chooseMode = true) }

    /** Toggles the type [id]; checking is ignored once [MAX_TYPES] types are checked. */
    fun onTypeToggled(id: String) = _uiState.update { state ->
        when {
            state.saving -> state
            id in state.checkedIds -> state.copy(checkedIds = state.checkedIds - id)
            state.limitReached -> state
            else -> state.copy(checkedIds = state.checkedIds + id)
        }
    }

    /** Writes the choice (`null` = automatic; otherwise the checked ids in the user's order), then signals [saved]. */
    fun onSave() {
        val state = _uiState.value
        if (!state.canSave) return
        _uiState.update { it.copy(saving = true) }
        val ids = if (state.chooseMode && state.hasTypes) state.selectedIdsInOrder else null
        viewModelScope.launch {
            try {
                widgetConfig.setTypeIds(appWidgetId, ids)
                savedEvents.send(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(saving = false) }
            }
        }
    }
}
