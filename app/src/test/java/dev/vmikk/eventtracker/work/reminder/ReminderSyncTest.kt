package dev.vmikk.eventtracker.work.reminder

import dev.vmikk.eventtracker.domain.model.ThemeMode
import dev.vmikk.eventtracker.testing.FakeReminderScheduler
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import java.time.LocalTime
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderSyncTest {
    @Test
    fun `applies the setting at start, on each distinct change and on reapply`() = runTest(UnconfinedTestDispatcher()) {
        val settings = FakeSettingsRepository()
        val scheduler = FakeReminderScheduler()
        val sync = ReminderSync(settings, scheduler, backgroundScope)

        sync.start()
        settings.setReminderTime(LocalTime.of(21, 0))
        settings.setThemeMode(ThemeMode.DARK) // unrelated: no re-apply
        settings.setReminderTime(null)
        sync.reapply()

        assertEquals(listOf(null, LocalTime.of(21, 0), null, null), scheduler.applied)
    }
}
