package dev.vmikk.eventtracker.ui.settings

import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.ThemeMode
import dev.vmikk.eventtracker.testing.FakeAppLockAvailability
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import dev.vmikk.eventtracker.testing.MainDispatcherRule
import dev.vmikk.eventtracker.testing.MutableClock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val store = FakeTrackerStore()
    private val lock = FakeAppLockAvailability()
    private val clock = MutableClock(Instant.parse("2026-12-22T12:00:00Z"))

    private fun kotlinx.coroutines.test.TestScope.vm(
        initial: AppSettings = AppSettings(),
    ): Pair<SettingsViewModel, FakeSettingsRepository> {
        val repo = FakeSettingsRepository(initial)
        val vm = SettingsViewModel(repo, store.eventTypeRepository, lock, clock)
        // Keep the WhileSubscribed state flow active for the whole test.
        vm.uiState.launchIn(backgroundScope)
        return vm to repo
    }

    @Test
    fun `emits stored settings`() = runTest(UnconfinedTestDispatcher()) {
        val (vm, _) = vm(
            AppSettings(
                themeMode = ThemeMode.DARK,
                dynamicColor = false,
                weekStart = DayOfWeek.SUNDAY,
                maxMarkersPerCell = 5,
                reminderTime = LocalTime.of(7, 30),
                appLockEnabled = true,
            ),
        )

        assertEquals(
            SettingsUiState(
                isLoading = false,
                themeMode = ThemeMode.DARK,
                dynamicColor = false,
                weekStart = DayOfWeek.SUNDAY,
                maxMarkersPerCell = 5,
                reminderTime = LocalTime.of(7, 30),
                appLockEnabled = true,
            ),
            vm.uiState.value,
        )
    }

    @Test
    fun `selecting theme and dynamic color updates state`() = runTest(UnconfinedTestDispatcher()) {
        val (vm, _) = vm()

        vm.onThemeModeSelected(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, vm.uiState.value.themeMode)

        vm.onDynamicColorChanged(false)
        assertFalse(vm.uiState.value.dynamicColor)
    }

    @Test
    fun `week start can be set and reset to device default`() = runTest(UnconfinedTestDispatcher()) {
        val (vm, repo) = vm()

        vm.onWeekStartSelected(DayOfWeek.WEDNESDAY)
        assertEquals(DayOfWeek.WEDNESDAY, vm.uiState.value.weekStart)
        assertEquals(DayOfWeek.WEDNESDAY, repo.settings.first().weekStart)

        vm.onWeekStartSelected(null)
        assertNull(vm.uiState.value.weekStart)
        assertNull(repo.settings.first().weekStart)
    }

    @Test
    fun `max markers is persisted and clamped to the range`() = runTest(UnconfinedTestDispatcher()) {
        val (vm, repo) = vm()

        vm.onMaxMarkersChanged(5)
        assertEquals(5, repo.settings.first().maxMarkersPerCell)

        vm.onMaxMarkersChanged(99)
        assertEquals(AppSettings.MAX_MARKERS_RANGE.last, vm.uiState.value.maxMarkersPerCell)

        vm.onMaxMarkersChanged(-4)
        assertEquals(AppSettings.MAX_MARKERS_RANGE.first, vm.uiState.value.maxMarkersPerCell)
    }

    @Test
    fun `reminder on with permission uses the default time`() = runTest(UnconfinedTestDispatcher()) {
        val (vm, repo) = vm()

        vm.onReminderToggled(enabled = true, permissionGranted = true)

        assertEquals(LocalTime.of(20, 0), repo.settings.first().reminderTime)
        assertTrue(vm.uiState.value.remindersEnabled)
        assertFalse(vm.uiState.value.reminderPermissionNeeded)
    }

    @Test
    fun `reminder on without permission stays off and asks for permission`() = runTest(UnconfinedTestDispatcher()) {
        val (vm, repo) = vm()

        vm.onReminderToggled(enabled = true, permissionGranted = false)

        assertNull(repo.settings.first().reminderTime)
        assertFalse(vm.uiState.value.remindersEnabled)
        assertTrue(vm.uiState.value.reminderPermissionNeeded)

        vm.onReminderPermissionHintDismissed()
        assertFalse(vm.uiState.value.reminderPermissionNeeded)
    }

    @Test
    fun `reminder off clears the time and the permission hint`() = runTest(UnconfinedTestDispatcher()) {
        val (vm, repo) = vm(AppSettings(reminderTime = LocalTime.of(9, 15)))

        vm.onReminderToggled(enabled = false, permissionGranted = true)

        assertNull(repo.settings.first().reminderTime)
        assertFalse(vm.uiState.value.remindersEnabled)
    }

    @Test
    fun `reminder time change is persisted`() = runTest(UnconfinedTestDispatcher()) {
        val (vm, repo) = vm(AppSettings(reminderTime = LocalTime.of(20, 0)))

        vm.onReminderTimeChanged(LocalTime.of(6, 45))

        assertEquals(LocalTime.of(6, 45), repo.settings.first().reminderTime)
        assertEquals(LocalTime.of(6, 45), vm.uiState.value.reminderTime)
    }

    @Test
    fun `tile type can be chosen and cleared`() = runTest(UnconfinedTestDispatcher()) {
        val gym = store.addType("Gym", emoji = "🏋️")
        val (vm, repo) = vm()
        assertNull(vm.uiState.value.tileType)

        vm.onTileTypeSelected(gym.id)
        assertEquals(gym.id, repo.settings.first().quickTileTypeId)
        assertEquals(TileTypeUi(gym.id, "Gym", "🏋️", gym.color), vm.uiState.value.tileType)

        vm.onTileTypeSelected(null)
        assertNull(vm.uiState.value.tileType)
        assertNull(repo.settings.first().quickTileTypeId)
    }

    @Test
    fun `archived or deleted tile type shows as not set`() = runTest(UnconfinedTestDispatcher()) {
        val gym = store.addType("Gym")
        val run = store.addType("Run")
        val (vm, _) = vm(AppSettings(quickTileTypeId = gym.id))
        assertEquals(gym.id, vm.uiState.value.tileType?.id)

        store.eventTypeRepository.setArchived(gym.id, true)
        assertNull(vm.uiState.value.tileType)

        store.eventTypeRepository.setArchived(gym.id, false)
        assertEquals(gym.id, vm.uiState.value.tileType?.id)

        vm.onTileTypeSelected(run.id)
        store.eventTypeRepository.delete(run.id)
        assertNull(vm.uiState.value.tileType)
    }

    @Test
    fun `dialog lists active types in order`() = runTest(UnconfinedTestDispatcher()) {
        store.addType("Gym")
        store.addType("Old", archived = true)
        store.addType("Run")
        store.addType("Yoga")
        val (vm, _) = vm()

        assertEquals(listOf("Gym", "Run", "Yoga"), vm.uiState.value.activeTypes.map { it.name })

        store.eventTypeRepository.reorder(listOf("type-4", "type-1", "type-3"))
        assertEquals(listOf("Yoga", "Gym", "Run"), vm.uiState.value.activeTypes.map { it.name })
    }

    @Test
    fun `app lock toggles when available`() = runTest(UnconfinedTestDispatcher()) {
        val (vm, repo) = vm()

        vm.onAppLockToggled(true)
        assertTrue(repo.settings.first().appLockEnabled)
        assertTrue(vm.uiState.value.appLockEnabled)

        vm.onAppLockToggled(false)
        assertFalse(repo.settings.first().appLockEnabled)
    }

    @Test
    fun `app lock cannot be enabled when unavailable but can be disabled`() = runTest(UnconfinedTestDispatcher()) {
        lock.available = false
        val (vm, repo) = vm()
        assertFalse(vm.uiState.value.appLockAvailable)

        vm.onAppLockToggled(true)
        assertFalse(repo.settings.first().appLockEnabled)

        repo.setAppLockEnabled(true)
        vm.onAppLockToggled(false)
        assertFalse(repo.settings.first().appLockEnabled)
    }

    @Test
    fun `availability refresh picks up a newly set screen lock`() = runTest(UnconfinedTestDispatcher()) {
        lock.available = false
        val (vm, _) = vm()
        assertFalse(vm.uiState.value.appLockAvailable)

        lock.available = true
        vm.refreshAppLockAvailability()

        assertTrue(vm.uiState.value.appLockAvailable)
    }

    @Test
    fun `week days start from the locale's first day`() {
        assertEquals(DayOfWeek.SUNDAY, weekDaysInLocaleOrder(Locale.US).first())
        assertEquals(DayOfWeek.MONDAY, weekDaysInLocaleOrder(Locale.FRANCE).first())
        assertEquals(DayOfWeek.entries.toSet(), weekDaysInLocaleOrder(Locale.FRANCE).toSet())
        assertEquals(7, weekDaysInLocaleOrder(Locale.US).size)
    }

    private fun SettingsViewModel.tapVersion(times: Int, gapMs: Long) = repeat(times) {
        clock.instant = clock.instant.plusMillis(gapMs)
        onVersionTap()
    }

    @Test
    fun `fourth quick version tap starts the egg`() = runTest(UnconfinedTestDispatcher()) {
        val (vm, _) = vm()

        vm.tapVersion(times = 3, gapMs = 300)
        assertFalse(vm.uiState.value.versionEggActive)

        vm.tapVersion(times = 1, gapMs = 300)
        assertTrue(vm.uiState.value.versionEggActive)
    }

    @Test
    fun `slow version taps do not start the egg`() = runTest(UnconfinedTestDispatcher()) {
        val (vm, _) = vm()

        vm.tapVersion(times = 8, gapMs = 1_000)

        assertFalse(vm.uiState.value.versionEggActive)
    }

    @Test
    fun `egg can be started again after it finished`() = runTest(UnconfinedTestDispatcher()) {
        val (vm, _) = vm()
        vm.tapVersion(times = 4, gapMs = 300)

        // Taps while it plays do not count towards the next round.
        vm.tapVersion(times = 3, gapMs = 300)
        vm.onVersionEggFinished()
        assertFalse(vm.uiState.value.versionEggActive)
        vm.tapVersion(times = 3, gapMs = 300)
        assertFalse(vm.uiState.value.versionEggActive)

        vm.tapVersion(times = 1, gapMs = 300)
        assertTrue(vm.uiState.value.versionEggActive)
    }
}
