package dev.vmikk.eventtracker.ui.day

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.model.AddCustomEntryResult
import dev.vmikk.eventtracker.domain.model.ConvertCustomEntryResult
import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.PropertyValue
import dev.vmikk.eventtracker.domain.model.next
import dev.vmikk.eventtracker.domain.model.normalizeCustomText
import dev.vmikk.eventtracker.domain.repository.CustomEntryRepository
import dev.vmikk.eventtracker.domain.repository.DayEntryRepository
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** State holder of the day sheet. All data derives from repository flows; edits persist immediately. */
@HiltViewModel
class DaySheetViewModel @Inject constructor(
    private val eventTypeRepository: EventTypeRepository,
    private val dayEntryRepository: DayEntryRepository,
    private val customEntryRepository: CustomEntryRepository,
    private val clock: Clock,
) : ViewModel() {

    private data class Transient(
        val input: String = "",
        val suggestions: List<String> = emptyList(),
        val valuePrompt: ValuePromptUi? = null,
        val detailEditor: EntryDetailUi? = null,
        val message: DaySheetMessage? = null,
    )

    private data class DayData(
        val date: LocalDate,
        val chips: List<DayChipUi>,
        val customEntries: List<CustomEntry>,
    )

    private val date = MutableStateFlow<LocalDate?>(null)
    private val transient = MutableStateFlow(Transient())
    private val writeMutex = Mutex()
    private var suggestionJob: Job? = null
    private var lastDeleted: CustomEntry? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val dayData = date.flatMapLatest { day ->
        if (day == null) {
            emptyFlow()
        } else {
            val epochDay = day.toEpochDay()
            combine(
                eventTypeRepository.observeEventTypes(includeArchived = false),
                dayEntryRepository.observeDay(epochDay),
                customEntryRepository.observeDay(epochDay),
            ) { types, entries, customs ->
                val byType = entries.associateBy { it.eventTypeId }
                DayData(
                    date = day,
                    chips = types.map { type ->
                        val entry = byType[type.id]
                        DayChipUi(
                            type = type,
                            state = entry?.state,
                            count = entry?.count ?: 1,
                            values = entry?.values.orEmpty(),
                            note = entry?.note,
                        )
                    },
                    customEntries = customs,
                )
            }
        }
    }

    val uiState: StateFlow<DaySheetUiState> = combine(dayData, transient) { data, t ->
        DaySheetUiState(
            date = data.date,
            isToday = data.date == LocalDate.now(clock),
            isLoading = false,
            chips = data.chips,
            customEntries = data.customEntries,
            customInput = t.input,
            suggestions = t.suggestions,
            valuePrompt = t.valuePrompt,
            detailEditor = t.detailEditor,
            message = t.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DaySheetUiState())

    /** Called by the sheet whenever its `date` parameter changes. Clears input, prompts and editors. */
    fun setDate(date: LocalDate) {
        if (this.date.value == date) return
        suggestionJob?.cancel()
        this.date.value = date
        transient.update {
            it.copy(input = "", suggestions = emptyList(), valuePrompt = null, detailEditor = null)
        }
    }

    /** Cycles unset → HAPPENED → NOT_HAPPENED → unset. Going to HAPPENED on a type with active properties opens the prompt. */
    fun onChipClick(typeId: String) {
        val epochDay = currentEpochDay() ?: return
        transient.update { it.copy(valuePrompt = null) }
        viewModelScope.launch {
            writeMutex.withLock {
                val type = eventTypeRepository.getEventType(typeId) ?: return@launch
                val entry = findEntry(epochDay, typeId)
                val next = entry?.state.next()
                dayEntryRepository.setState(epochDay, typeId, next)
                if (next == EntryState.HAPPENED && type.activeProperties.isNotEmpty()) {
                    transient.update { it.copy(valuePrompt = ValuePromptUi(type, entry?.values.orEmpty())) }
                }
            }
        }
    }

    fun onChipLongClick(typeId: String) {
        val epochDay = currentEpochDay() ?: return
        viewModelScope.launch {
            val type = eventTypeRepository.getEventType(typeId) ?: return@launch
            val entry = findEntry(epochDay, typeId)
            val editor = EntryDetailUi(
                type = type,
                state = entry?.state,
                count = entry?.count ?: 1,
                values = entry?.values.orEmpty(),
                note = entry?.note,
            )
            transient.update { it.copy(detailEditor = editor, valuePrompt = null) }
        }
    }

    /**
     * Saves the prompt's values (property id → value; properties left empty are simply absent). Values of
     * properties not shown in the prompt (archived) are kept. Use [onValuePromptDismiss] to skip.
     */
    fun onValuesSubmit(typeId: String, values: Map<String, PropertyValue>) {
        val epochDay = currentEpochDay()
        transient.update { it.copy(valuePrompt = null) }
        if (epochDay == null) return
        viewModelScope.launch {
            writeMutex.withLock {
                val entry = findEntry(epochDay, typeId)
                val type = eventTypeRepository.getEventType(typeId) ?: return@launch
                dayEntryRepository.upsertDetails(
                    epochDay = epochDay,
                    eventTypeId = typeId,
                    state = EntryState.HAPPENED,
                    count = entry?.count ?: 1,
                    values = mergeValues(type, entry?.values.orEmpty(), values),
                    note = entry?.note,
                )
            }
        }
    }

    fun onValuePromptDismiss() {
        transient.update { it.copy(valuePrompt = null) }
    }

    /**
     * [state] null = unset (deletes the entry). [values] holds the edited active properties; values of archived
     * properties are kept. Values are dropped unless [state] is HAPPENED.
     */
    fun onDetailSave(
        typeId: String,
        state: EntryState?,
        count: Int,
        values: Map<String, PropertyValue>,
        note: String?,
    ) {
        val epochDay = currentEpochDay()
        transient.update { it.copy(detailEditor = null) }
        if (epochDay == null) return
        viewModelScope.launch {
            writeMutex.withLock {
                if (state == null) {
                    dayEntryRepository.setState(epochDay, typeId, null)
                } else {
                    val type = eventTypeRepository.getEventType(typeId) ?: return@launch
                    val happened = state == EntryState.HAPPENED
                    val stored = findEntry(epochDay, typeId)?.values.orEmpty()
                    dayEntryRepository.upsertDetails(
                        epochDay = epochDay,
                        eventTypeId = typeId,
                        state = state,
                        count = if (happened) count.coerceAtLeast(1) else 1,
                        values = if (happened) mergeValues(type, stored, values) else emptyMap(),
                        note = note,
                    )
                }
            }
        }
    }

    /** Edited values replace those of active properties; stored values of archived properties are kept. */
    private fun mergeValues(
        type: EventType,
        stored: Map<String, PropertyValue>,
        edited: Map<String, PropertyValue>,
    ): Map<String, PropertyValue> {
        val activeIds = type.activeProperties.map { it.id }.toSet()
        return stored.filterKeys { it !in activeIds } + edited.filterKeys { it in activeIds }
    }

    fun onDetailDismiss() {
        transient.update { it.copy(detailEditor = null) }
    }

    fun onCustomInputChange(text: String) {
        transient.update { it.copy(input = text) }
        suggestionJob?.cancel()
        if (text.isBlank()) {
            transient.update { it.copy(suggestions = emptyList()) }
            return
        }
        val epochDay = currentEpochDay() ?: return
        suggestionJob = viewModelScope.launch {
            delay(SUGGESTION_DEBOUNCE_MS)
            val onDay = customEntryRepository.observeDay(epochDay).first().map { it.textNorm }.toSet()
            val typed = normalizeCustomText(text)
            val filtered = customEntryRepository.suggestions(text, SUGGESTION_FETCH)
                .filter { suggestion ->
                    val norm = normalizeCustomText(suggestion)
                    norm !in onDay && norm != typed
                }
                .take(SUGGESTION_LIMIT)
            // Ignore a stale result if the input changed meanwhile.
            transient.update { if (it.input == text) it.copy(suggestions = filtered) else it }
        }
    }

    /** Adds [DaySheetUiState.customInput]; on success clears the input. */
    fun onAddCustom() {
        addCustom(transient.value.input)
    }

    /** Picking a suggestion adds it immediately. */
    fun onSuggestionClick(text: String) {
        addCustom(text)
    }

    private fun addCustom(text: String) {
        val epochDay = currentEpochDay() ?: return
        viewModelScope.launch {
            when (val result = customEntryRepository.add(epochDay, text)) {
                is AddCustomEntryResult.Added -> {
                    suggestionJob?.cancel()
                    transient.update { it.copy(input = "", suggestions = emptyList()) }
                }

                is AddCustomEntryResult.Duplicate ->
                    transient.update { it.copy(message = DaySheetMessage.Duplicate(result.existing.text)) }

                AddCustomEntryResult.Blank -> Unit
            }
        }
    }

    fun onDeleteCustom(id: String) {
        viewModelScope.launch {
            val entry = customEntryRepository.delete(id) ?: return@launch
            lastDeleted = entry
            transient.update { it.copy(message = DaySheetMessage.Deleted(entry)) }
        }
    }

    fun onUndoDelete() {
        val entry = lastDeleted ?: return
        lastDeleted = null
        viewModelScope.launch {
            customEntryRepository.restore(entry)
            transient.update { if (it.message is DaySheetMessage.Deleted) it.copy(message = null) else it }
        }
    }

    fun onConvertCustom(id: String) {
        viewModelScope.launch {
            val result = customEntryRepository.convertToEventType(id)
            if (result is ConvertCustomEntryResult.Converted) {
                transient.update {
                    it.copy(message = DaySheetMessage.Converted(result.eventType.name, result.convertedCount))
                }
            }
        }
    }

    fun onMessageShown() {
        transient.update { it.copy(message = null) }
    }

    private fun currentEpochDay(): Long? = date.value?.toEpochDay()

    private suspend fun findEntry(epochDay: Long, typeId: String) =
        dayEntryRepository.observeDay(epochDay).first().firstOrNull { it.eventTypeId == typeId }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val SUGGESTION_DEBOUNCE_MS = 150L
        const val SUGGESTION_LIMIT = 5
        const val SUGGESTION_FETCH = 10
    }
}
