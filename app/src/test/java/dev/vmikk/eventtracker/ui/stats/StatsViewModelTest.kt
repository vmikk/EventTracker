package dev.vmikk.eventtracker.ui.stats

import androidx.lifecycle.SavedStateHandle
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.stats.PeriodKind
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import dev.vmikk.eventtracker.testing.MainDispatcherRule
import dev.vmikk.eventtracker.testing.fixedClock
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class StatsViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val today = LocalDate.of(2026, 12, 17)
    private val store = FakeTrackerStore()
    private val settings = FakeSettingsRepository(AppSettings(weekStart = DayOfWeek.MONDAY))

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle()) = StatsViewModel(
        handle,
        store.eventTypeRepository,
        store.dayEntryRepository,
        store.customEntryRepository,
        settings,
        fixedClock(today),
    )

    /** Stats are computed on `Dispatchers.Default`, so tests wait for the state they expect. */
    private suspend fun StatsViewModel.await(predicate: (StatsUiState) -> Boolean): StatsUiState =
        uiState.first { !it.isLoading && predicate(it) }

    private suspend fun StatsViewModel.awaitPeriod(kind: PeriodKind, start: LocalDate, end: LocalDate) =
        await { it.period?.kind == kind && it.period.start == start && it.period.end == end }

    private suspend fun mark(date: LocalDate, typeId: String, state: EntryState = EntryState.HAPPENED) =
        store.dayEntryRepository.setState(date.toEpochDay(), typeId, state)

    @Test
    fun `starts loading`() {
        val state = viewModel().uiState.value
        assertTrue(state.isLoading)
        assertNull(state.period)
    }

    @Test
    fun `initial period is the month containing today`() = runTest {
        val state = viewModel().await { true }
        assertEquals(PeriodKind.MONTH, state.period?.kind)
        assertEquals(LocalDate.of(2026, 12, 1), state.period?.start)
        assertEquals(LocalDate.of(2026, 12, 31), state.period?.end)
        assertEquals(today, state.today)
        assertEquals(DayOfWeek.MONDAY, state.weekStart)
        assertFalse(state.canGoNext)
    }

    @Test
    fun `kind switch uses the period start and the configured week start`() = runTest {
        val vm = viewModel()
        vm.await { true }
        vm.onPeriodKindChange(PeriodKind.WEEK)
        // Dec 1, 2026 is a Tuesday: the Monday-based week starts on Nov 30.
        vm.awaitPeriod(PeriodKind.WEEK, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 6))
        vm.onPeriodKindChange(PeriodKind.CUSTOM)
        vm.awaitPeriod(PeriodKind.CUSTOM, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 6))
    }

    @Test
    fun `year and week kinds contain the current start`() = runTest {
        val vm = viewModel()
        vm.await { true }
        vm.onPeriodKindChange(PeriodKind.YEAR)
        vm.awaitPeriod(PeriodKind.YEAR, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
        vm.onPeriodKindChange(PeriodKind.WEEK)
        // The year starts on Thursday Jan 1; its Monday-based week is Dec 29, 2025 - Jan 4, 2026.
        val week = vm.awaitPeriod(PeriodKind.WEEK, LocalDate.of(2025, 12, 29), LocalDate.of(2026, 1, 4))
        assertEquals(DayOfWeek.MONDAY, week.weekStart)
    }

    @Test
    fun `previous and next period with canGoNext`() = runTest {
        val vm = viewModel()
        vm.await { true }
        vm.onPreviousPeriod()
        val november = vm.awaitPeriod(PeriodKind.MONTH, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))
        assertTrue(november.canGoNext)
        vm.onNextPeriod()
        val december = vm.awaitPeriod(PeriodKind.MONTH, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
        assertFalse(december.canGoNext)
        vm.onNextPeriod() // no-op: January 2027 is in the future
        assertEquals(LocalDate.of(2026, 12, 1), vm.await { true }.period?.start)
    }

    @Test
    fun `week canGoNext only while the next week has started`() = runTest {
        val vm = viewModel()
        vm.await { true }
        vm.onPeriodKindChange(PeriodKind.WEEK)
        val thisWeek = vm.awaitPeriod(PeriodKind.WEEK, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 6))
        assertTrue(thisWeek.canGoNext)
        vm.onToday()
        val current = vm.awaitPeriod(PeriodKind.WEEK, LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 20))
        assertFalse(current.canGoNext)
    }

    @Test
    fun `custom range is swapped and clamped to today`() = runTest {
        val vm = viewModel()
        vm.await { true }
        vm.onCustomRange(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 10))
        vm.awaitPeriod(PeriodKind.CUSTOM, LocalDate.of(2026, 12, 10), today)
        vm.onCustomRange(LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 30))
        vm.awaitPeriod(PeriodKind.CUSTOM, today, today)
        vm.onCustomRange(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 5))
        vm.awaitPeriod(PeriodKind.CUSTOM, LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 5))
    }

    @Test
    fun `custom period steps by its own length and onToday keeps the length`() = runTest {
        val vm = viewModel()
        vm.await { true }
        vm.onCustomRange(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 5))
        vm.awaitPeriod(PeriodKind.CUSTOM, LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 5))
        vm.onPreviousPeriod()
        vm.awaitPeriod(PeriodKind.CUSTOM, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 2))
        vm.onToday()
        vm.awaitPeriod(PeriodKind.CUSTOM, LocalDate.of(2026, 12, 15), today)
    }

    @Test
    fun `onToday returns to the current period of the kind`() = runTest {
        val vm = viewModel()
        vm.await { true }
        vm.onPreviousPeriod()
        vm.onPreviousPeriod()
        vm.awaitPeriod(PeriodKind.MONTH, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31))
        vm.onToday()
        vm.awaitPeriod(PeriodKind.MONTH, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
    }

    @Test
    fun `period is restored from the saved state`() = runTest {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.await { true }
        vm.onPreviousPeriod()
        vm.awaitPeriod(PeriodKind.MONTH, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))
        val restored = viewModel(handle).await { true }
        assertEquals(LocalDate.of(2026, 11, 1), restored.period?.start)
    }

    @Test
    fun `cards list active types then archived types with entries in the period`() = runTest {
        val first = store.addType("A")
        val second = store.addType("B")
        val archivedUsed = store.addType("Old used", archived = true)
        val archivedUnused = store.addType("Old unused", archived = true)
        mark(today, archivedUsed.id)
        mark(LocalDate.of(2026, 10, 3), archivedUnused.id)
        val vm = viewModel()
        val state = vm.await { it.cards.isNotEmpty() }
        assertEquals(listOf(first.id, second.id, archivedUsed.id), state.cards.map { it.type.id })
        vm.onPreviousPeriod()
        val november = vm.awaitPeriod(PeriodKind.MONTH, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))
        assertEquals(listOf(first.id, second.id), november.cards.map { it.type.id })
    }

    @Test
    fun `card stats use the whole period and all history for streaks`() = runTest {
        val type = store.addType("Run")
        mark(today, type.id)
        mark(today.minusDays(1), type.id)
        mark(today.minusDays(40), type.id)
        mark(today.minusDays(2), type.id, EntryState.NOT_HAPPENED)
        val stats = viewModel().await { it.cards.firstOrNull()?.stats?.happenedDays == 2 }.cards.single().stats
        assertEquals(1, stats.notHappenedDays)
        assertEquals(2, stats.currentStreak)
        assertEquals(2, stats.bestStreak)
    }

    @Test
    fun `live update when an entry is added`() = runTest {
        val type = store.addType("Run")
        val vm = viewModel()
        assertEquals(0, vm.await { it.cards.size == 1 }.cards.single().stats.happenedDays)
        mark(today, type.id)
        assertEquals(1, vm.await { it.cards.single().stats.happenedDays == 1 }.cards.single().stats.happenedDays)
    }

    @Test
    fun `week start follows settings`() = runTest {
        val vm = viewModel()
        vm.await { true }
        settings.setWeekStart(DayOfWeek.SUNDAY)
        assertEquals(DayOfWeek.SUNDAY, vm.await { it.weekStart == DayOfWeek.SUNDAY }.weekStart)
    }

    @Test
    fun `custom frequencies cover only the period`() = runTest {
        store.customEntryRepository.add(today.toEpochDay(), "Dentist")
        store.customEntryRepository.add(today.minusDays(1).toEpochDay(), "dentist")
        store.customEntryRepository.add(today.minusDays(2).toEpochDay(), "Cinema")
        store.customEntryRepository.add(LocalDate.of(2026, 11, 20).toEpochDay(), "Concert")
        val vm = viewModel()
        val december = vm.await { it.customFrequencies.size == 2 }
        assertEquals(listOf("dentist" to 2, "cinema" to 1), december.customFrequencies.map { it.textNorm to it.days })
        vm.onPreviousPeriod()
        val november = vm.await { it.period?.start == LocalDate.of(2026, 11, 1) }
        assertEquals(listOf("concert"), november.customFrequencies.map { it.textNorm })
    }
}
