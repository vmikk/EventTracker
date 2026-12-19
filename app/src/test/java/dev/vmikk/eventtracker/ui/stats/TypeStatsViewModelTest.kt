package dev.vmikk.eventtracker.ui.stats

import androidx.lifecycle.SavedStateHandle
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.stats.PeriodKind
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import dev.vmikk.eventtracker.testing.MainDispatcherRule
import dev.vmikk.eventtracker.testing.fixedClock
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TypeStatsViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val today = LocalDate.of(2026, 12, 17)
    private val store = FakeTrackerStore()
    private val settings = FakeSettingsRepository(AppSettings(weekStart = DayOfWeek.MONDAY))
    private val type = store.addType("Run", id = "type-1")

    private fun vm(
        kind: PeriodKind = PeriodKind.MONTH,
        start: LocalDate = LocalDate.of(2026, 12, 1),
        end: LocalDate = LocalDate.of(2026, 12, 31),
        typeId: String = type.id,
        handle: SavedStateHandle? = null,
    ) = TypeStatsViewModel(
        handle ?: SavedStateHandle(
            mapOf(
                "typeId" to typeId,
                "periodKind" to kind.name,
                "startEpochDay" to start.toEpochDay(),
                "endEpochDay" to end.toEpochDay(),
            ),
        ),
        store.eventTypeRepository,
        store.dayEntryRepository,
        settings,
        fixedClock(today),
    )

    private fun entry(date: LocalDate, state: EntryState = EntryState.HAPPENED, typeId: String = type.id) =
        DayEntry(date.toEpochDay(), typeId, state, updatedAt = 1)

    /** Runs [block] with the state flow being collected (it is only active while subscribed). */
    private fun test(
        vm: TypeStatsViewModel,
        block: suspend (suspend (TypeStatsUiState.() -> Boolean) -> TypeStatsUiState) -> Unit,
    ) = runTest {
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        block { predicate -> vm.uiState.first { !it.isLoading && it.predicate() } }
        job.cancel()
    }

    @Test
    fun `route args become the period and the heatmap year`() = test(vm()) { await ->
        val state = await { true }
        assertEquals(PeriodKind.MONTH, state.period?.kind)
        assertEquals(LocalDate.of(2026, 12, 1), state.period?.start)
        assertEquals(LocalDate.of(2026, 12, 31), state.period?.end)
        assertEquals(2026, state.heatmapYear)
        assertEquals(type, state.type)
        assertNotNull(state.stats)
        assertEquals(365, state.heatmap.size)
        assertEquals(today, state.today)
        assertFalse(state.canGoNext)
        assertFalse(state.canGoNextYear)
    }

    @Test
    fun `missing type reports notFound`() = test(vm(typeId = "missing")) { await ->
        val state = await { true }
        assertTrue(state.notFound)
    }

    @Test
    fun `type deleted while open reports notFound`() = test(vm()) { await ->
        assertFalse(await { true }.notFound)
        store.eventTypeRepository.delete(type.id)
        assertTrue(await { notFound }.notFound)
    }

    @Test
    fun `previous and next period step and respect today`() = runTest {
        val vm = vm()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        vm.uiState.first { !it.isLoading }
        vm.onPreviousPeriod()
        var state = vm.uiState.first { it.period?.start == LocalDate.of(2026, 11, 1) && !it.isLoading }
        assertTrue(state.canGoNext)
        assertEquals(LocalDate.of(2026, 11, 30), state.period?.end)
        vm.onNextPeriod()
        state = vm.uiState.first { it.period?.start == LocalDate.of(2026, 12, 1) && !it.isLoading }
        assertFalse(state.canGoNext)
        vm.onNextPeriod() // no future periods
        assertEquals(LocalDate.of(2026, 12, 1), vm.uiState.first { !it.isLoading }.period?.start)
        job.cancel()
    }

    @Test
    fun `week periods step by weeks`() = runTest {
        val vm = vm(PeriodKind.WEEK, LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 20))
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        assertFalse(vm.uiState.first { !it.isLoading }.canGoNext)
        vm.onPreviousPeriod()
        val state = vm.uiState.first { it.period?.start == LocalDate.of(2026, 12, 7) && !it.isLoading }
        assertEquals(LocalDate.of(2026, 12, 13), state.period?.end)
        assertTrue(state.canGoNext)
        job.cancel()
    }

    @Test
    fun `heatmap year starts at the period end year clamped to the current year`() {
        runTest {
            val past = vm(PeriodKind.YEAR, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 12, 31))
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { past.uiState.collect {} }
            val state = past.uiState.first { !it.isLoading }
            assertEquals(2024, state.heatmapYear)
            assertTrue(state.canGoNextYear)
            assertEquals(366, state.heatmap.size)
            job.cancel()
        }
        runTest {
            val future = vm(PeriodKind.CUSTOM, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1))
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { future.uiState.collect {} }
            assertEquals(2026, future.uiState.first { !it.isLoading }.heatmapYear)
            job.cancel()
        }
    }

    @Test
    fun `heatmap year stepping is clamped to the current year`() = runTest {
        val vm = vm()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        vm.uiState.first { !it.isLoading }
        vm.onHeatmapYearChange(1)
        assertEquals(2026, vm.uiState.first { !it.isLoading }.heatmapYear)
        vm.onHeatmapYearChange(-1)
        var state = vm.uiState.first { it.heatmapYear == 2025 && !it.isLoading }
        assertTrue(state.canGoNextYear)
        vm.onHeatmapYearChange(-2)
        state = vm.uiState.first { it.heatmapYear == 2023 && !it.isLoading }
        assertEquals(365, state.heatmap.size)
        vm.onHeatmapYearChange(10)
        state = vm.uiState.first { it.heatmapYear == 2026 && !it.isLoading }
        assertFalse(state.canGoNextYear)
        job.cancel()
    }

    @Test
    fun `adding an entry updates the stats and heatmap live`() = test(vm()) { await ->
        val before = await { true }
        assertEquals(0, before.stats?.happenedDays)
        store.dayEntryRepository.setState(today.toEpochDay(), type.id, EntryState.HAPPENED)
        val after = await { stats?.happenedDays == 1 }
        assertEquals(1, after.stats?.currentStreak)
        assertEquals(EntryState.HAPPENED, after.heatmap.single { it.date == today }.state)
    }

    @Test
    fun `entries of other types are ignored`() = test(vm()) { await ->
        val other = store.addType("Read")
        store.dayEntryRepository.setState(today.toEpochDay(), other.id, EntryState.HAPPENED)
        store.dayEntryRepository.setState(today.toEpochDay(), type.id, EntryState.NOT_HAPPENED)
        val state = await { stats?.notHappenedDays == 1 }
        assertEquals(0, state.stats?.happenedDays)
    }

    @Test
    fun `period and year survive a restored saved state`() = runTest {
        val handle = SavedStateHandle(
            mapOf(
                "typeId" to type.id,
                "periodKind" to PeriodKind.MONTH.name,
                "startEpochDay" to LocalDate.of(2026, 12, 1).toEpochDay(),
                "endEpochDay" to LocalDate.of(2026, 12, 31).toEpochDay(),
            ),
        )
        val first = vm(handle = handle)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { first.uiState.collect {} }
        first.uiState.first { !it.isLoading }
        first.onPreviousPeriod()
        first.onHeatmapYearChange(-1)
        first.uiState.first { it.period?.start == LocalDate.of(2026, 11, 1) && it.heatmapYear == 2025 && !it.isLoading }
        job.cancel()

        val restored = vm(handle = handle)
        assertEquals(LocalDate.of(2026, 11, 1), restored.uiState.value.period?.start)
        assertEquals(2025, restored.uiState.value.heatmapYear)
    }
}
