package dev.vmikk.eventtracker.data.lock

import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import dev.vmikk.eventtracker.testing.MutableClock
import java.time.Instant
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcessAppLockTest {
    private val clock = MutableClock(Instant.parse("2026-12-20T10:00:00Z"))

    private fun TestScope.newLock(enabled: Boolean, settings: FakeSettingsRepository) =
        ProcessAppLock(settings, clock, backgroundScope).also { it.observeSettings() }
            .also { assertTrue(enabled == settings.settings.value.appLockEnabled) }

    private fun settings(enabled: Boolean) = FakeSettingsRepository(AppSettings(appLockEnabled = enabled))

    private fun ProcessAppLock.background(seconds: Long) {
        onBackground()
        clock.instant = clock.instant.plusSeconds(seconds)
        onForeground()
    }

    @Test
    fun `cold start with lock enabled is locked`() = runTest(UnconfinedTestDispatcher()) {
        assertTrue(newLock(true, settings(true)).locked.value)
    }

    @Test
    fun `disabled is never locked`() = runTest(UnconfinedTestDispatcher()) {
        val lock = newLock(false, settings(false))
        assertFalse(lock.locked.value)
        lock.background(3600)
        assertFalse(lock.locked.value)
    }

    @Test
    fun `unlock unlocks`() = runTest(UnconfinedTestDispatcher()) {
        val lock = newLock(true, settings(true))
        lock.onUnlocked()
        assertFalse(lock.locked.value)
    }

    @Test
    fun `background 59 seconds stays unlocked`() = runTest(UnconfinedTestDispatcher()) {
        val lock = newLock(true, settings(true))
        lock.onUnlocked()
        lock.background(59)
        assertFalse(lock.locked.value)
    }

    @Test
    fun `background 61 seconds locks`() = runTest(UnconfinedTestDispatcher()) {
        val lock = newLock(true, settings(true))
        lock.onUnlocked()
        lock.background(61)
        assertTrue(lock.locked.value)
    }

    @Test
    fun `enabling mid session does not lock`() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings(false)
        val lock = newLock(false, settings)
        settings.setAppLockEnabled(true)
        assertFalse(lock.locked.value)
        lock.background(30)
        assertFalse(lock.locked.value)
        lock.background(61)
        assertTrue(lock.locked.value)
    }

    @Test
    fun `disabling while locked unlocks`() = runTest(UnconfinedTestDispatcher()) {
        val settings = settings(true)
        val lock = newLock(true, settings)
        assertTrue(lock.locked.value)
        settings.setAppLockEnabled(false)
        assertFalse(lock.locked.value)
    }

    @Test
    fun `foreground without prior background does not lock`() = runTest(UnconfinedTestDispatcher()) {
        val lock = newLock(true, settings(true))
        lock.onUnlocked()
        lock.onForeground()
        assertFalse(lock.locked.value)
    }
}
