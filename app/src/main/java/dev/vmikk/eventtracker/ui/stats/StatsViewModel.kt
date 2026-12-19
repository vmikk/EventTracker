package dev.vmikk.eventtracker.ui.stats

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.model.CustomEntry
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.repository.CustomEntryRepository
import dev.vmikk.eventtracker.domain.repository.DayEntryRepository
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import dev.vmikk.eventtracker.domain.stats.PeriodKind
import dev.vmikk.eventtracker.domain.stats.StatsPeriod
import dev.vmikk.eventtracker.domain.stats.computeTypeStats
import dev.vmikk.eventtracker.domain.stats.customFrequencies
import dev.vmikk.eventtracker.ui.calendar.orderTypesForDisplay
import dev.vmikk.eventtracker.ui.calendar.resolveWeekStart
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Stats overview. Initial period: the MONTH containing today. The period survives process death via
 * [SavedStateHandle]. Week start comes from settings (`resolveWeekStart`). Data is observed live (Room flows), so edits
 * elsewhere update the stats. Stats are computed off the main thread (`Dispatchers.Default` or an injected dispatcher).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StatsViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val eventTypeRepository: EventTypeRepository,
    private val dayEntryRepository: DayEntryRepository,
    private val customEntryRepository: CustomEntryRepository,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {
    private val weekStart = MutableStateFlow(resolveWeekStart(null))
    private val period = MutableStateFlow(restorePeriod())

    init {
        viewModelScope.launch {
            settingsRepository.settings.map { resolveWeekStart(it.weekStart) }.collect { weekStart.value = it }
        }
    }

    private class Loaded(
        val types: List<EventType>,
        val dayEntries: List<DayEntry>,
        val customEntries: List<CustomEntry>,
    )

    private val data: Flow<Pair<StatsPeriod, Loaded>> = period.flatMapLatest { p ->
        combine(
            eventTypeRepository.observeEventTypes(includeArchived = true),
            dayEntryRepository.observeRange(Long.MIN_VALUE, Long.MAX_VALUE),
            customEntryRepository.observeRange(p.start.toEpochDay(), p.end.toEpochDay()),
        ) { types, days, customs -> p to Loaded(types, days, customs) }
    }

    val uiState: StateFlow<StatsUiState> = combine(data, weekStart) { (p, loaded), week -> compute(p, loaded, week) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), StatsUiState())

    private fun compute(period: StatsPeriod, loaded: Loaded, week: DayOfWeek): StatsUiState {
        val today = LocalDate.now(clock)
        val byType = loaded.dayEntries.groupBy { it.eventTypeId }
        val inPeriod = HashSet<String>()
        loaded.dayEntries.forEach { if (it.epochDay in period) inPeriod += it.eventTypeId }
        val cards = orderTypesForDisplay(loaded.types)
            .filter { !it.archived || it.id in inPeriod }
            .map { type ->
                TypeStatsCardUi(type, computeTypeStats(type, byType[type.id].orEmpty(), period, today, clock.zone))
            }
        return StatsUiState(
            isLoading = false,
            today = today,
            weekStart = week,
            period = period,
            canGoNext = canGoNext(period, week, today),
            cards = cards,
            customFrequencies = customFrequencies(loaded.customEntries, period),
        )
    }

    private fun canGoNext(period: StatsPeriod, week: DayOfWeek, today: LocalDate): Boolean =
        !period.shifted(1, week).start.isAfter(today)

    /**
     * Switches to the period of [kind] containing the current period's start (or today, if that is later). CUSTOM
     * keeps the shown dates (end clamped to today) so the range can then be adjusted with [onCustomRange].
     */
    fun onPeriodKindChange(kind: PeriodKind) {
        val today = LocalDate.now(clock)
        val current = period.value
        if (kind == PeriodKind.CUSTOM) {
            // Keeps the shown dates as an editable custom range (never beyond today).
            val end = minOf(current.end, today)
            setPeriod(StatsPeriod(kind, minOf(current.start, end), end))
        } else {
            setPeriod(StatsPeriod.containing(kind, minOf(current.start, today), weekStart.value))
        }
    }

    fun onPreviousPeriod() = setPeriod(period.value.shifted(-1, weekStart.value))

    /** No-op when [StatsUiState.canGoNext] is false. */
    fun onNextPeriod() {
        val today = LocalDate.now(clock)
        if (canGoNext(period.value, weekStart.value, today)) setPeriod(period.value.shifted(1, weekStart.value))
    }

    /** Custom range (swapped if reversed, end clamped to today). */
    fun onCustomRange(start: LocalDate, end: LocalDate) {
        val today = LocalDate.now(clock)
        val lo = minOf(start, end)
        val hi = maxOf(start, end)
        val clampedEnd = minOf(hi, today)
        setPeriod(StatsPeriod(PeriodKind.CUSTOM, minOf(lo, clampedEnd), clampedEnd))
    }

    /** Back to the period of the current kind that contains today. */
    fun onToday() {
        val today = LocalDate.now(clock)
        val current = period.value
        setPeriod(
            if (current.kind == PeriodKind.CUSTOM) {
                StatsPeriod(PeriodKind.CUSTOM, today.minusDays(current.dayCount - 1L), today)
            } else {
                StatsPeriod.containing(current.kind, today, weekStart.value)
            },
        )
    }

    private fun setPeriod(value: StatsPeriod) {
        period.update { value }
        savedStateHandle[KEY_KIND] = value.kind.name
        savedStateHandle[KEY_START] = value.start.toEpochDay()
        savedStateHandle[KEY_END] = value.end.toEpochDay()
    }

    private fun restorePeriod(): StatsPeriod {
        val today = LocalDate.now(clock)
        val kind = savedStateHandle.get<String>(KEY_KIND)?.let { runCatching { PeriodKind.valueOf(it) }.getOrNull() }
        val start = savedStateHandle.get<Long>(KEY_START)
        val end = savedStateHandle.get<Long>(KEY_END)
        return if (kind != null && start != null && end != null && start <= end) {
            StatsPeriod(kind, LocalDate.ofEpochDay(start), LocalDate.ofEpochDay(end))
        } else {
            StatsPeriod.containing(PeriodKind.MONTH, today, weekStart.value)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val KEY_KIND = "periodKind"
        const val KEY_START = "periodStart"
        const val KEY_END = "periodEnd"
    }
}
