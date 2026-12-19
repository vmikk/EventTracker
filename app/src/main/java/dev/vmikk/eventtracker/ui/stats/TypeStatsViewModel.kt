package dev.vmikk.eventtracker.ui.stats

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.repository.DayEntryRepository
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import dev.vmikk.eventtracker.domain.stats.PeriodKind
import dev.vmikk.eventtracker.domain.stats.StatsPeriod
import dev.vmikk.eventtracker.domain.stats.computeTypeStats
import dev.vmikk.eventtracker.domain.stats.yearHeatmap
import dev.vmikk.eventtracker.ui.calendar.resolveWeekStart
import dev.vmikk.eventtracker.ui.navigation.TypeStatsRoute
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch

/**
 * Detail stats of one type; args from [dev.vmikk.eventtracker.ui.navigation.TypeStatsRoute] via `toRoute()`.
 * Heatmap year starts at the year of the period's end (clamped to the current year). The shown period and heatmap
 * year are kept in the [SavedStateHandle].
 */
@HiltViewModel
class TypeStatsViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val eventTypeRepository: EventTypeRepository,
    private val dayEntryRepository: DayEntryRepository,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {

    private data class UserState(val period: StatsPeriod, val heatmapYear: Int)

    private val route = savedStateHandle.toRoute<TypeStatsRoute>()
    private val typeId: String = route.typeId

    private val user = MutableStateFlow(restoreUserState())

    private val weekStart: Flow<DayOfWeek> =
        settingsRepository.settings.map { resolveWeekStart(it.weekStart) }.distinctUntilChanged()

    private val entries: Flow<List<DayEntry>> =
        dayEntryRepository.observeRange(Long.MIN_VALUE, Long.MAX_VALUE)
            .map { all -> all.filter { it.eventTypeId == typeId } }

    private val initialState = user.value.let { u ->
        TypeStatsUiState(
            today = LocalDate.now(clock),
            weekStart = resolveWeekStart(null),
            period = u.period,
            heatmapYear = u.heatmapYear,
        )
    }

    val uiState: StateFlow<TypeStatsUiState> = combine(
        eventTypeRepository.observeEventType(typeId),
        entries,
        weekStart,
        user,
        ::compute,
    ).flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initialState)

    private fun compute(
        type: EventType?,
        entries: List<DayEntry>,
        weekStart: DayOfWeek,
        u: UserState,
    ): TypeStatsUiState {
        val today = LocalDate.now(clock)
        if (type == null) {
            return TypeStatsUiState(isLoading = false, notFound = true, today = today, weekStart = weekStart)
        }
        return TypeStatsUiState(
            isLoading = false,
            today = today,
            weekStart = weekStart,
            type = type,
            period = u.period,
            canGoNext = !u.period.shifted(1, weekStart).start.isAfter(today),
            stats = computeTypeStats(type, entries, u.period, today, clock.zone),
            heatmapYear = u.heatmapYear,
            canGoNextYear = u.heatmapYear < today.year,
            heatmap = yearHeatmap(entries, u.heatmapYear, today),
        )
    }

    fun onPreviousPeriod() = shiftPeriod(-1)

    fun onNextPeriod() = shiftPeriod(1)

    private fun shiftPeriod(steps: Int) {
        viewModelScope.launch {
            val weekStart = resolveWeekStart(settingsRepository.settings.first().weekStart)
            val today = LocalDate.now(clock)
            update { u ->
                val next = u.period.shifted(steps, weekStart)
                if (steps > 0 && next.start.isAfter(today)) u else u.copy(period = next)
            }
        }
    }

    /** [delta] years; never beyond the current year. */
    fun onHeatmapYearChange(delta: Int) {
        val currentYear = LocalDate.now(clock).year
        update { u -> u.copy(heatmapYear = (u.heatmapYear + delta).coerceIn(MIN_YEAR, currentYear)) }
    }

    private fun update(transform: (UserState) -> UserState) {
        val updated = user.updateAndGet(transform)
        savedStateHandle[KEY_KIND] = updated.period.kind.name
        savedStateHandle[KEY_START] = updated.period.start.toEpochDay()
        savedStateHandle[KEY_END] = updated.period.end.toEpochDay()
        savedStateHandle[KEY_YEAR] = updated.heatmapYear
    }

    private fun restoreUserState(): UserState {
        val kind = savedStateHandle.get<String>(KEY_KIND) ?: route.periodKind
        val start = savedStateHandle.get<Long>(KEY_START) ?: route.startEpochDay
        val end = savedStateHandle.get<Long>(KEY_END) ?: route.endEpochDay
        val period = StatsPeriod(PeriodKind.valueOf(kind), LocalDate.ofEpochDay(start), LocalDate.ofEpochDay(end))
        val year = savedStateHandle.get<Int>(KEY_YEAR) ?: period.end.year.coerceAtMost(LocalDate.now(clock).year)
        return UserState(period, year)
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val MIN_YEAR = 1900
        const val KEY_KIND = "kind"
        const val KEY_START = "start"
        const val KEY_END = "end"
        const val KEY_YEAR = "year"
    }
}
