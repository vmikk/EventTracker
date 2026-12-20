package dev.vmikk.eventtracker.data.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.BackupFrequency
import dev.vmikk.eventtracker.domain.model.ThemeMode
import java.io.File
import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreSettingsRepositoryTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun TestScope.repository(file: File = tmp.newFile("settings.preferences_pb").also { it.delete() }) =
        DataStoreSettingsRepository(
            PreferenceDataStoreFactory.create(
                scope = backgroundScope.let { it + UnconfinedTestDispatcher(testScheduler) },
                produceFile = { file },
            ),
        )

    @Test
    fun `empty store yields defaults`() = runTest {
        val settings = repository().settings.first()
        assertEquals(AppSettings(), settings)
        assertNull("daily reminder is off by default", settings.reminderTime)
        assertFalse("app lock is off by default", settings.appLockEnabled)
    }

    @Test
    fun `values round-trip`() = runTest {
        val repo = repository()
        repo.setThemeMode(ThemeMode.DARK)
        repo.setDynamicColor(false)
        repo.setWeekStart(DayOfWeek.SUNDAY)
        repo.setMaxMarkersPerCell(5)
        repo.setBackupEnabled(true)
        repo.setBackupFrequency(BackupFrequency.WEEKLY)
        repo.setLastBackupSuccessAt(1_700_000_000_000)
        repo.setReminderTime(LocalTime.of(21, 30))
        repo.setOnboardingDone(true)
        repo.setAppLockEnabled(true)
        repo.setQuickTileTypeId("type-1")

        assertEquals(
            AppSettings(
                themeMode = ThemeMode.DARK,
                dynamicColor = false,
                weekStart = DayOfWeek.SUNDAY,
                maxMarkersPerCell = 5,
                backupEnabled = true,
                backupFrequency = BackupFrequency.WEEKLY,
                lastBackupSuccessAt = 1_700_000_000_000,
                reminderTime = LocalTime.of(21, 30),
                onboardingDone = true,
                appLockEnabled = true,
                quickTileTypeId = "type-1",
            ),
            repo.settings.first(),
        )
    }

    @Test
    fun `nullable values can be cleared and max markers is clamped`() = runTest {
        val repo = repository()
        repo.setWeekStart(DayOfWeek.MONDAY)
        repo.setReminderTime(LocalTime.NOON)
        repo.setWeekStart(null)
        repo.setReminderTime(null)
        repo.setMaxMarkersPerCell(99)
        repo.setQuickTileTypeId("type-1")
        repo.setQuickTileTypeId(null)

        val s = repo.settings.first()
        assertNull(s.weekStart)
        assertNull(s.reminderTime)
        assertNull(s.quickTileTypeId)
        assertEquals(AppSettings.MAX_MARKERS_RANGE.last, s.maxMarkersPerCell)
    }
}
