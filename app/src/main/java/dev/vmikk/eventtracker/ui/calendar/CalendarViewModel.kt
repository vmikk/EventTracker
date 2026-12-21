package dev.vmikk.eventtracker.ui.calendar

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.repository.CustomEntryRepository
import dev.vmikk.eventtracker.domain.repository.DayEntryRepository
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch

/**
 * Calendar screen logic. Everything displayed derives from repository flows (never reloaded manually);
 * user-driven state (visible month, selection, filter, open sheet) lives in [user] and is partly saved in
 * [SavedStateHandle].
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val eventTypeRepository: EventTypeRepository,
    private val dayEntryRepository: DayEntryRepository,
    private val customEntryRepository: CustomEntryRepository,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {

    private data class UserState(
        val visibleMonth: YearMonth,
        val selectedDate: LocalDate,
        val activeFilter: Set<String> = emptySet(),
        val sheetDate: LocalDate? = null,
        val menuDate: LocalDate? = null,
    )

    private class Reference(val types: List<EventType>, val counts: Map<String, Int>, val settings: AppSettings)

    private class RangeData(
        val month: YearMonth,
        val weekStart: DayOfWeek,
        val dayEntries: List<DayEntry>,
        val customEntries: List<CustomEntry>,
    )

    private class SelectedData(val date: LocalDate, val dayEntries: List<DayEntry>, val customs: List<CustomEntry>)

    private val user = MutableStateFlow(restoreUserState())

    /** Two-pane layout active (see [onPaneModeChanged]); deliberately not saved. */
    private var inlinePane = false

    private val reference: Flow<Reference> = combine(
        eventTypeRepository.observeEventTypes(includeArchived = true),
        dayEntryRepository.observeHappenedCounts(),
        settingsRepository.settings,
    ) { types, counts, settings -> Reference(types, counts, settings) }

    private val rangeData: Flow<RangeData> = combine(
        settingsRepository.settings.map { resolveWeekStart(it.weekStart) }.distinctUntilChanged(),
        user.map { it.visibleMonth }.distinctUntilChanged(),
    ) { weekStart, month -> weekStart to month }
        .flatMapLatest { (weekStart, month) ->
            val range = visibleRange(month, weekStart)
            val from = range.start.toEpochDay()
            val to = range.endInclusive.toEpochDay()
            combine(
                dayEntryRepository.observeRange(from, to),
                customEntryRepository.observeRange(from, to),
            ) { days, customs -> RangeData(month, weekStart, days, customs) }
        }

    private val selectedData: Flow<SelectedData> = user.map { it.selectedDate }.distinctUntilChanged()
        .flatMapLatest { date ->
            combine(
                dayEntryRepository.observeDay(date.toEpochDay()),
                customEntryRepository.observeDay(date.toEpochDay()),
            ) { days, customs -> SelectedData(date, days, customs) }
        }

    private val initialState = CalendarUiState(
        today = LocalDate.now(clock),
        visibleMonth = user.value.visibleMonth,
        selectedDate = user.value.selectedDate,
        weekStart = resolveWeekStart(null),
        maxMarkers = AppSettings.DEFAULT_MAX_MARKERS,
        sheetDate = user.value.sheetDate,
    )

    val uiState: StateFlow<CalendarUiState> = combine(
        rangeData,
        selectedData,
        reference,
        user,
        ::compute,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initialState)

    private fun compute(range: RangeData, selected: SelectedData, ref: Reference, u: UserState): CalendarUiState {
        val today = LocalDate.now(clock)
        val ordered = orderTypesForDisplay(ref.types)
        val knownIds = ref.types.mapTo(HashSet()) { it.id }
        val filter = u.activeFilter.filterTo(HashSet()) { it in knownIds }
        val maxMarkers = ref.settings.maxMarkersPerCell.coerceIn(AppSettings.MAX_MARKERS_RANGE)
        val markersByDay = groupMarkersByDay(ordered, range.dayEntries, range.customEntries, filter)
        val months = (-1L..1L).associate { offset ->
            val month = range.month.plusMonths(offset)
            month to buildMonthGrid(month, range.weekStart, today, maxMarkers, markersByDay)
        }
        val quickTypes = rankQuickTypes(ref.types, ref.counts)
        val menu = u.menuDate?.let { date ->
            val happened = range.dayEntries
                .filter { it.epochDay == date.toEpochDay() && it.state == EntryState.HAPPENED }
                .mapTo(HashSet()) { it.eventTypeId }
            QuickMenuUi(date, quickTypes.map { QuickMenuItemUi(it, it.id in happened) })
        }
        return CalendarUiState(
            today = today,
            visibleMonth = u.visibleMonth,
            selectedDate = u.selectedDate,
            weekStart = range.weekStart,
            maxMarkers = maxMarkers,
            months = months,
            filterTypes = ref.types.filter { !it.archived },
            activeFilter = filter,
            selectedDay = DayPreviewUi(
                selected.date,
                buildMarkers(ordered, selected.dayEntries, selected.customs),
            ),
            quickTypes = quickTypes,
            sheetDate = u.sheetDate,
            quickMenu = menu,
        )
    }

    /** Pager settled on [month]. */
    fun onMonthVisible(month: YearMonth) = updateUser { it.copy(visibleMonth = month) }

    /** Tap on a day: selects it and opens its day sheet. */
    fun onDayClick(date: LocalDate) = updateUser {
        it.copy(selectedDate = date, sheetDate = sheetFor(date), visibleMonth = YearMonth.from(date))
    }

    /** Long press on a day: opens its quick action menu. */
    fun onDayLongPress(date: LocalDate) = updateUser { it.copy(menuDate = date) }

    fun onQuickMenuDismiss() = updateUser { it.copy(menuDate = null) }

    /** "Today" button / FAB: jumps to the current month and opens today's sheet when [openSheet]. */
    fun onTodayClick(openSheet: Boolean) {
        val today = LocalDate.now(clock)
        updateUser {
            it.copy(
                visibleMonth = YearMonth.from(today),
                selectedDate = today,
                sheetDate = if (openSheet) sheetFor(today) else it.sheetDate,
            )
        }
    }

    /** Long-press menu item: sets [typeId] to HAPPENED on [date] (or back to unset if it already is). */
    fun onQuickToggle(date: LocalDate, typeId: String) {
        updateUser { it.copy(menuDate = null) }
        viewModelScope.launch {
            val epochDay = date.toEpochDay()
            val current = dayEntryRepository.observeDay(epochDay).first().firstOrNull { it.eventTypeId == typeId }
            val next = if (current?.state == EntryState.HAPPENED) null else EntryState.HAPPENED
            dayEntryRepository.setState(epochDay, typeId, next)
        }
    }

    fun onToggleFilter(typeId: String) = updateUser {
        it.copy(activeFilter = if (typeId in it.activeFilter) it.activeFilter - typeId else it.activeFilter + typeId)
    }

    fun onClearFilter() = updateUser { it.copy(activeFilter = emptySet()) }

    /** The day sheet navigated to another date (prev/next arrows). */
    fun onSheetDateChange(date: LocalDate) = updateUser {
        it.copy(sheetDate = sheetFor(date), selectedDate = date, visibleMonth = YearMonth.from(date))
    }

    fun onSheetDismiss() = updateUser { it.copy(sheetDate = null) }

    /**
     * The layout reports whether the selected day is shown inline next to the calendar (two-pane, see
     * `WindowLayout.twoPane`) instead of in the modal day sheet. Called on every layout change, also with an
     * unchanged value. Two-pane contract (T6.1):
     * - while [twoPane], `sheetDate` is always null: [onDayClick], [onTodayClick] (also with `openSheet = true`) and
     *   [onSheetDateChange] only select the date (moving `visibleMonth` exactly as they do today); the inline pane
     *   shows `selectedDate`;
     * - switching to two-pane while a sheet is open closes it (its date already is the selected date, so the pane
     *   shows the same day);
     * - switching back to single-pane never opens the sheet by itself;
     * - the mode is not saved in [SavedStateHandle] (the layout reports it again after recreation).
     */
    fun onPaneModeChanged(twoPane: Boolean) {
        inlinePane = twoPane
        if (twoPane && user.value.sheetDate != null) updateUser { it.copy(sheetDate = null) }
    }

    /** The sheet date to store when opening the sheet for [date]: none while the day is shown inline. */
    private fun sheetFor(date: LocalDate): LocalDate? = if (inlinePane) null else date

    private fun updateUser(transform: (UserState) -> UserState) {
        val updated = user.updateAndGet(transform)
        savedStateHandle[KEY_MONTH] = updated.visibleMonth.toString()
        savedStateHandle[KEY_SELECTED] = updated.selectedDate.toEpochDay()
        savedStateHandle[KEY_SHEET] = updated.sheetDate?.toEpochDay()
    }

    private fun restoreUserState(): UserState {
        val today = LocalDate.now(clock)
        val month = savedStateHandle.get<String>(KEY_MONTH)?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
        val selected = savedStateHandle.get<Long>(KEY_SELECTED)?.let { LocalDate.ofEpochDay(it) }
        val sheet = savedStateHandle.get<Long>(KEY_SHEET)?.let { LocalDate.ofEpochDay(it) }
        val selectedDate = selected ?: today
        return UserState(
            visibleMonth = month ?: YearMonth.from(selectedDate),
            selectedDate = selectedDate,
            sheetDate = sheet,
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val KEY_MONTH = "visibleMonth"
        const val KEY_SELECTED = "selectedDate"
        const val KEY_SHEET = "sheetDate"
    }
}
