package dev.vmikk.eventtracker.testing

import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.BackupFrequency
import dev.vmikk.eventtracker.domain.model.ThemeMode
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** In-memory [SettingsRepository] for ViewModel tests. */
class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: StateFlow<AppSettings> = state

    override suspend fun setThemeMode(mode: ThemeMode) = state.update { it.copy(themeMode = mode) }
    override suspend fun setDynamicColor(enabled: Boolean) = state.update { it.copy(dynamicColor = enabled) }
    override suspend fun setWeekStart(day: DayOfWeek?) = state.update { it.copy(weekStart = day) }
    override suspend fun setMaxMarkersPerCell(count: Int) =
        state.update { it.copy(maxMarkersPerCell = count.coerceIn(AppSettings.MAX_MARKERS_RANGE)) }
    override suspend fun setBackupEnabled(enabled: Boolean) = state.update { it.copy(backupEnabled = enabled) }
    override suspend fun setBackupFrequency(frequency: BackupFrequency) =
        state.update { it.copy(backupFrequency = frequency) }
    override suspend fun setLastBackupSuccessAt(epochMillis: Long?) =
        state.update { it.copy(lastBackupSuccessAt = epochMillis) }
    override suspend fun setBackupFolderUri(uri: String?) = state.update { it.copy(backupFolderUri = uri) }
    override suspend fun setDriveAccount(email: String?) = state.update { it.copy(driveAccount = email) }
    override suspend fun setLastDriveBackupAt(epochMillis: Long?) =
        state.update { it.copy(lastDriveBackupAt = epochMillis) }
    override suspend fun setBackupIssue(issue: BackupIssue?) = state.update { it.copy(backupIssue = issue) }
    override suspend fun setReminderTime(time: LocalTime?) = state.update { it.copy(reminderTime = time) }
    override suspend fun setOnboardingDone(done: Boolean) = state.update { it.copy(onboardingDone = done) }
    override suspend fun setAppLockEnabled(enabled: Boolean) = state.update { it.copy(appLockEnabled = enabled) }
    override suspend fun setQuickTileTypeId(id: String?) = state.update { it.copy(quickTileTypeId = id) }
}
