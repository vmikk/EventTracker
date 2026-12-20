package dev.vmikk.eventtracker.domain.repository

import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.BackupFrequency
import dev.vmikk.eventtracker.domain.model.ThemeMode
import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow

/** Persistent user preferences. [settings] emits on every change. */
interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setDynamicColor(enabled: Boolean)

    /** `null` = follow locale. */
    suspend fun setWeekStart(day: DayOfWeek?)

    /** Clamped to [AppSettings.MAX_MARKERS_RANGE]. */
    suspend fun setMaxMarkersPerCell(count: Int)
    suspend fun setBackupEnabled(enabled: Boolean)
    suspend fun setBackupFrequency(frequency: BackupFrequency)
    suspend fun setLastBackupSuccessAt(epochMillis: Long?)
    suspend fun setBackupFolderUri(uri: String?)
    suspend fun setDriveAccount(email: String?)
    suspend fun setLastDriveBackupAt(epochMillis: Long?)
    suspend fun setBackupIssue(issue: BackupIssue?)

    /** `null` = reminders off. */
    suspend fun setReminderTime(time: LocalTime?)
    suspend fun setOnboardingDone(done: Boolean)
    suspend fun setAppLockEnabled(enabled: Boolean)

    /** `null` = no type chosen for the Quick Settings tile. */
    suspend fun setQuickTileTypeId(id: String?)
}
