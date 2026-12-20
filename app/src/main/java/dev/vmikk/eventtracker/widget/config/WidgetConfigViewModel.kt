package dev.vmikk.eventtracker.widget.config

import android.appwidget.AppWidgetManager
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import dev.vmikk.eventtracker.domain.widget.WidgetConfig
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
 * @property chosenIds checked type ids in WIDGET order (check = append; reorderable) (kept when switching modes; may contain ids that are no longer active).
 * @property showText draw the date and type names on the widget (off = icons only).
 * @property saving the save is in progress (further taps are ignored).
 */
data class WidgetConfigUiState(
    val types: List<EventType>? = null,
    val chooseMode: Boolean = false,
    val chosenIds: List<String> = emptyList(),
    val saving: Boolean = false,
    val showText: Boolean = true,
) {
    /** Nothing interactive until the initial choice and the types are read. */
    val loading: Boolean get() = types == null

    /** Checked ids that are active types, in widget order (what Save writes). */
    val selectedIdsInOrder: List<String>
        get() {
            val active = types.orEmpty().mapTo(HashSet()) { it.id }
            return chosenIds.filter { it in active }
        }

    /** The checked types in widget order (the reorderable "On the widget" list). */
    val chosenTypes: List<EventType>
        get() {
            val byId = types.orEmpty().associateBy { it.id }
            return chosenIds.mapNotNull { byId[it] }
        }

    /** Active types that are not checked, in the user's order. */
    val otherTypes: List<EventType>
        get() = types.orEmpty().filter { it.id !in chosenIds }

    /** The list is available only when there is something to choose from. */
    val hasTypes: Boolean get() = !types.isNullOrEmpty()

    /** More types cannot be checked (the widget never shows more than [MAX_TYPES]). */
    val limitReached: Boolean get() = selectedIdsInOrder.size >= MAX_TYPES

    /** Save is possible: loaded, idle, and in Choose mode at least one type is checked. */
    val canSave: Boolean
        get() = !loading && !saving && (!chooseMode || !hasTypes || selectedIdsInOrder.isNotEmpty())

    /** Whether the checkbox of [id] can be toggled. */
    fun isEnabled(id: String): Boolean = !saving && (id in chosenIds || !limitReached)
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
            val config = widgetConfig.observe(appWidgetId).first()
            val initial = config.typeIds
            var first = true
            eventTypes.observeEventTypes(includeArchived = false).collect { types ->
                _uiState.update { current ->
                    if (first) {
                        current.copy(
                            types = types,
                            chooseMode = initial != null,
                            chosenIds = initial.orEmpty(),
                            showText = config.showText,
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
            id in state.chosenIds -> state.copy(chosenIds = state.chosenIds - id)
            state.limitReached -> state
            else -> state.copy(chosenIds = state.chosenIds + id)
        }
    }

    /** "Show date and names" checkbox. */
    fun onShowTextChanged(show: Boolean) = _uiState.update { if (it.saving) it else it.copy(showText = show) }

    /** Moves the checked type at [from] to [to] (indices into [WidgetConfigUiState.chosenTypes]). */
    fun onMove(from: Int, to: Int) = _uiState.update { state ->
        val ids = state.selectedIdsInOrder.toMutableList()
        if (state.saving || from !in ids.indices || to !in ids.indices || from == to) return@update state
        ids.add(to, ids.removeAt(from))
        state.copy(chosenIds = ids)
    }

    /** Writes the choice (`null` = automatic; otherwise the checked ids in widget order), then signals [saved]. */
    fun onSave() {
        val state = _uiState.value
        if (!state.canSave) return
        _uiState.update { it.copy(saving = true) }
        val ids = if (state.chooseMode && state.hasTypes) state.selectedIdsInOrder else null
        viewModelScope.launch {
            try {
                widgetConfig.set(appWidgetId, WidgetConfig(typeIds = ids, showText = state.showText))
                savedEvents.send(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(saving = false) }
            }
        }
    }
}
