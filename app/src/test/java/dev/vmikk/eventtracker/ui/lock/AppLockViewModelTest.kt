package dev.vmikk.eventtracker.ui.lock

import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.testing.FakeAppLock
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import dev.vmikk.eventtracker.testing.MainDispatcherRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AppLockViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    @Test
    fun `unknown before settings are read`() {
        val gate = MutableStateFlow<AppSettings?>(null)
        val repo = object : dev.vmikk.eventtracker.domain.repository.SettingsRepository by FakeSettingsRepository() {
            override val settings = flow { gate.collect { s -> if (s != null) emit(s) } }
        }
        val vm = AppLockViewModel(FakeAppLock(true), repo)
        assertEquals(AppLockUiState.Unknown, vm.uiState.value)
        gate.value = AppSettings(appLockEnabled = true)
        assertEquals(AppLockUiState.Locked, vm.uiState.value)
    }

    @Test
    fun `unlocked when disabled even if lock reports locked`() = runTest {
        val vm = AppLockViewModel(FakeAppLock(true), FakeSettingsRepository(AppSettings(appLockEnabled = false)))
        assertEquals(AppLockUiState.Unlocked, vm.uiState.value)
        assertFalse(vm.appLockEnabled.value)
    }

    @Test
    fun `follows app lock when enabled`() = runTest {
        val lock = FakeAppLock(true)
        val vm = AppLockViewModel(lock, FakeSettingsRepository(AppSettings(appLockEnabled = true)))
        assertEquals(AppLockUiState.Locked, vm.uiState.value)
        vm.onAuthenticated()
        assertEquals(1, lock.unlocks)
        assertEquals(AppLockUiState.Unlocked, vm.uiState.value)
        lock.state.value = true
        assertEquals(AppLockUiState.Locked, vm.uiState.value)
    }

    @Test
    fun `auto prompt fires once per lock and re-arms after unlock`() = runTest {
        val lock = FakeAppLock(true)
        val vm = AppLockViewModel(lock, FakeSettingsRepository(AppSettings(appLockEnabled = true)))
        assertTrue(vm.consumeAutoPrompt())
        assertFalse(vm.consumeAutoPrompt())
        lock.onUnlocked()
        lock.state.value = true
        assertTrue(vm.consumeAutoPrompt())
        assertFalse(vm.consumeAutoPrompt())
    }
}
