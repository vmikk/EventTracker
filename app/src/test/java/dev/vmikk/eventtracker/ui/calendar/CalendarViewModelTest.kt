package dev.vmikk.eventtracker.ui.calendar

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import dev.vmikk.eventtracker.testing.MainDispatcherRule
import dev.vmikk.eventtracker.testing.fixedClock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val today = LocalDate.of(2026, 12, 17)
    private val store = FakeTrackerStore()
    private val settings = FakeSettingsRepository(AppSettings(weekStart = DayOfWeek.MONDAY))

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle()) = CalendarViewModel(
        handle,
        store.eventTypeRepository,
        store.dayEntryRepository,
        store.customEntryRepository,
        settings,
        fixedClock(today),
    )

    private fun TestScope.started(vm: CalendarViewModel): CalendarViewModel {
        val unconfined = UnconfinedTestDispatcher(testScheduler)
        vm.uiState.onEach { }.launchIn(backgroundScope + unconfined)
        return vm
    }

    private fun CalendarUiState.cell(date: LocalDate) =
        months.values.flatMap { it.weeks.flatten() }.first { it.date == date }

    @Test
    fun `initial state`() = runTest {
        val state = started(viewModel()).uiState.value
        assertEquals(today, state.today)
        assertEquals(YearMonth.of(2026, 12), state.visibleMonth)
        assertEquals(today, state.selectedDate)
        assertNull(state.sheetDate)
        assertEquals(DayOfWeek.MONDAY, state.weekStart)
        assertEquals(3, state.maxMarkers)
    }

    @Test
    fun `months map holds visible month and neighbours`() = runTest {
        val vm = started(viewModel())
        assertEquals(
            setOf(YearMonth.of(2026, 11), YearMonth.of(2026, 12), YearMonth.of(2027, 1)),
            vm.uiState.value.months.keys,
        )
        vm.onMonthVisible(YearMonth.of(2027, 3))
        assertEquals(YearMonth.of(2027, 3), vm.uiState.value.visibleMonth)
        assertEquals(
            setOf(YearMonth.of(2027, 2), YearMonth.of(2027, 3), YearMonth.of(2027, 4)),
            vm.uiState.value.months.keys,
        )
        assertEquals(today, vm.uiState.value.selectedDate)
    }

    @Test
    fun `live update after writing an entry`() = runTest {
        val type = store.addType("Workout", "🏋️")
        val vm = started(viewModel())
        assertTrue(vm.uiState.value.cell(today).markers.isEmpty())
        store.dayEntryRepository.setState(today.toEpochDay(), type.id, EntryState.HAPPENED)
        store.customEntryRepository.add(today.toEpochDay(), "Dentist")
        val markers = vm.uiState.value.cell(today).markers
        assertEquals(2, markers.size)
        assertEquals(EntryState.HAPPENED, (markers[0] as MarkerUi.Event).state)
        assertEquals("Dentist", (markers[1] as MarkerUi.Custom).text)
        assertEquals(2, vm.uiState.value.selectedDay.items.size)
    }

    @Test
    fun `archived types are still shown after active ones`() = runTest {
        val archived = store.addType("Old", archived = true)
        val active = store.addType("New")
        store.dayEntryRepository.setState(today.toEpochDay(), archived.id, EntryState.HAPPENED)
        store.dayEntryRepository.setState(today.toEpochDay(), active.id, EntryState.NOT_HAPPENED)
        val vm = started(viewModel())
        val ids = vm.uiState.value.cell(today).markers.map { (it as MarkerUi.Event).typeId }
        assertEquals(listOf(active.id, archived.id), ids)
        assertEquals(listOf(active.id), vm.uiState.value.filterTypes.map { it.id })
    }

    @Test
    fun `week start from settings`() = runTest {
        val vm = started(viewModel())
        assertEquals(
            DayOfWeek.MONDAY,
            vm.uiState.value.months.getValue(YearMonth.of(2026, 12)).weeks[0][0].date.dayOfWeek,
        )
        settings.setWeekStart(DayOfWeek.SUNDAY)
        assertEquals(DayOfWeek.SUNDAY, vm.uiState.value.weekStart)
        assertEquals(
            DayOfWeek.SUNDAY,
            vm.uiState.value.months.getValue(YearMonth.of(2026, 12)).weeks[0][0].date.dayOfWeek,
        )
    }

    @Test
    fun `null week start follows locale`() = runTest {
        settings.setWeekStart(null)
        val vm = started(viewModel())
        assertEquals(resolveWeekStart(null), vm.uiState.value.weekStart)
    }

    @Test
    fun `max markers from settings`() = runTest {
        val type = store.addType("A")
        val other = store.addType("B")
        listOf(type, other).forEach {
            store.dayEntryRepository.setState(today.toEpochDay(), it.id, EntryState.HAPPENED)
        }
        val vm = started(viewModel())
        settings.setMaxMarkersPerCell(1)
        assertEquals(1, vm.uiState.value.maxMarkers)
        assertEquals(1, vm.uiState.value.cell(today).markers.size)
        assertEquals(1, vm.uiState.value.cell(today).overflowCount)
    }

    @Test
    fun `quick types ranked by happened count`() = runTest {
        val a = store.addType("A")
        val b = store.addType("B")
        val c = store.addType("C")
        store.addType("D")
        store.addType("Hidden", archived = true)
        listOf(0L, 1L).forEach { store.dayEntryRepository.setState(today.toEpochDay() - it, c.id, EntryState.HAPPENED) }
        store.dayEntryRepository.setState(today.toEpochDay(), b.id, EntryState.HAPPENED)
        val vm = started(viewModel())
        assertEquals(listOf(c.id, b.id, a.id), vm.uiState.value.quickTypes.map { it.id })
    }

    @Test
    fun `quick toggle both directions`() = runTest {
        val type = store.addType("A")
        val vm = started(viewModel())
        vm.onDayLongPress(today)
        assertEquals(false, vm.uiState.value.quickMenu?.items?.single()?.happened)
        vm.onQuickToggle(today, type.id)
        assertEquals(EntryState.HAPPENED, store.dayEntries.value.single().state)
        assertNull(vm.uiState.value.quickMenu)
        vm.onDayLongPress(today)
        assertEquals(true, vm.uiState.value.quickMenu?.items?.single()?.happened)
        vm.onQuickToggle(today, type.id)
        assertTrue(store.dayEntries.value.isEmpty())
        // NOT_HAPPENED becomes HAPPENED
        store.dayEntryRepository.setState(today.toEpochDay(), type.id, EntryState.NOT_HAPPENED)
        vm.onQuickToggle(today, type.id)
        assertEquals(EntryState.HAPPENED, store.dayEntries.value.single().state)
    }

    @Test
    fun `day click selects, opens sheet and follows month`() = runTest {
        val vm = started(viewModel())
        val date = LocalDate.of(2026, 12, 3)
        vm.onDayClick(date)
        assertEquals(date, vm.uiState.value.selectedDate)
        assertEquals(date, vm.uiState.value.sheetDate)
        assertEquals(YearMonth.of(2026, 12), vm.uiState.value.visibleMonth)
        vm.onDayClick(LocalDate.of(2027, 1, 2))
        assertEquals(YearMonth.of(2027, 1), vm.uiState.value.visibleMonth)
    }

    @Test
    fun `sheet date change dismiss and today click`() = runTest {
        val vm = started(viewModel())
        vm.onSheetDateChange(LocalDate.of(2027, 2, 1))
        assertEquals(LocalDate.of(2027, 2, 1), vm.uiState.value.sheetDate)
        assertEquals(LocalDate.of(2027, 2, 1), vm.uiState.value.selectedDate)
        assertEquals(YearMonth.of(2027, 2), vm.uiState.value.visibleMonth)
        vm.onSheetDismiss()
        assertNull(vm.uiState.value.sheetDate)
        vm.onTodayClick(openSheet = false)
        assertEquals(YearMonth.of(2026, 12), vm.uiState.value.visibleMonth)
        assertEquals(today, vm.uiState.value.selectedDate)
        assertNull(vm.uiState.value.sheetDate)
        vm.onTodayClick(openSheet = true)
        assertEquals(today, vm.uiState.value.sheetDate)
    }

    @Test
    fun `two-pane day click selects without sheet`() = runTest {
        val vm = started(viewModel())
        vm.onPaneModeChanged(true)
        val date = LocalDate.of(2027, 1, 2)
        vm.onDayClick(date)
        assertEquals(date, vm.uiState.value.selectedDate)
        assertEquals(YearMonth.of(2027, 1), vm.uiState.value.visibleMonth)
        assertNull(vm.uiState.value.sheetDate)
    }

    @Test
    fun `switching to two-pane closes open sheet and keeps selection, switching back does not reopen`() = runTest {
        val vm = started(viewModel())
        val date = LocalDate.of(2026, 12, 3)
        vm.onDayClick(date)
        assertEquals(date, vm.uiState.value.sheetDate)
        vm.onPaneModeChanged(true)
        assertNull(vm.uiState.value.sheetDate)
        assertEquals(date, vm.uiState.value.selectedDate)
        vm.onPaneModeChanged(true)
        vm.onPaneModeChanged(false)
        assertNull(vm.uiState.value.sheetDate)
        assertEquals(date, vm.uiState.value.selectedDate)
        vm.onDayClick(date)
        assertEquals(date, vm.uiState.value.sheetDate)
    }

    @Test
    fun `two-pane today click selects today without sheet`() = runTest {
        val vm = started(viewModel())
        vm.onPaneModeChanged(true)
        vm.onDayClick(LocalDate.of(2027, 2, 1))
        vm.onTodayClick(openSheet = true)
        assertEquals(today, vm.uiState.value.selectedDate)
        assertEquals(YearMonth.of(2026, 12), vm.uiState.value.visibleMonth)
        assertNull(vm.uiState.value.sheetDate)
    }

    @Test
    fun `two-pane sheet date change moves selection without sheet`() = runTest {
        val vm = started(viewModel())
        vm.onPaneModeChanged(true)
        vm.onSheetDateChange(LocalDate.of(2027, 2, 1))
        assertEquals(LocalDate.of(2027, 2, 1), vm.uiState.value.selectedDate)
        assertEquals(YearMonth.of(2027, 2), vm.uiState.value.visibleMonth)
        assertNull(vm.uiState.value.sheetDate)
    }

    @Test
    fun `filter toggle and clear`() = runTest {
        val a = store.addType("A")
        val b = store.addType("B")
        listOf(a, b).forEach { store.dayEntryRepository.setState(today.toEpochDay(), it.id, EntryState.HAPPENED) }
        store.customEntryRepository.add(today.toEpochDay(), "x")
        val vm = started(viewModel())
        assertEquals(3, vm.uiState.value.cell(today).markers.size)
        vm.onToggleFilter(b.id)
        assertEquals(setOf(b.id), vm.uiState.value.activeFilter)
        assertEquals(listOf(b.id), vm.uiState.value.cell(today).markers.map { (it as MarkerUi.Event).typeId })
        vm.onToggleFilter(b.id)
        assertTrue(vm.uiState.value.activeFilter.isEmpty())
        vm.onToggleFilter(a.id)
        vm.onClearFilter()
        assertEquals(3, vm.uiState.value.cell(today).markers.size)
    }

    @Test
    fun `selection survives via saved state`() = runTest {
        val handle = SavedStateHandle()
        val vm = started(viewModel(handle))
        vm.onDayClick(LocalDate.of(2027, 1, 5))
        val restored = started(viewModel(handle)).uiState.value
        assertEquals(LocalDate.of(2027, 1, 5), restored.selectedDate)
        assertEquals(LocalDate.of(2027, 1, 5), restored.sheetDate)
        assertEquals(YearMonth.of(2027, 1), restored.visibleMonth)
    }

    @Test
    fun `state flow emits updates`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            awaitItem()
            vm.onDayClick(LocalDate.of(2026, 12, 2))
            var item = awaitItem()
            while (item.sheetDate == null) item = awaitItem()
            assertEquals(LocalDate.of(2026, 12, 2), item.selectedDate)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
