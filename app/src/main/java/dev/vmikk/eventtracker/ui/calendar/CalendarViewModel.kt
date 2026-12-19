package dev.vmikk.eventtracker.ui.calendar

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.repository.CustomEntryRepository
import dev.vmikk.eventtracker.domain.repository.DayEntryRepository
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** CONTRACT (T1.1) — implementation is T1.3. Public API must not change without the lead's approval. */
@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val eventTypeRepository: EventTypeRepository,
    private val dayEntryRepository: DayEntryRepository,
    private val customEntryRepository: CustomEntryRepository,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {

    private val initialToday = LocalDate.now(clock)

    val uiState: StateFlow<CalendarUiState> = MutableStateFlow(
        CalendarUiState(
            today = initialToday,
            visibleMonth = YearMonth.from(initialToday),
            selectedDate = initialToday,
            weekStart = DayOfWeek.MONDAY,
            maxMarkers = 3,
        ),
    )

    /** Pager settled on [month]. */
    fun onMonthVisible(month: YearMonth) {}

    /** Tap on a day: selects it and opens its day sheet. */
    fun onDayClick(date: LocalDate) {}

    /** "Today" button / FAB: jumps to the current month and opens today's sheet when [openSheet]. */
    fun onTodayClick(openSheet: Boolean) {}

    /** Long-press menu item: sets [typeId] to HAPPENED on [date] (or back to unset if it already is). */
    fun onQuickToggle(date: LocalDate, typeId: String) {}

    fun onToggleFilter(typeId: String) {}

    fun onClearFilter() {}

    /** The day sheet navigated to another date (prev/next arrows). */
    fun onSheetDateChange(date: LocalDate) {}

    fun onSheetDismiss() {}
}
