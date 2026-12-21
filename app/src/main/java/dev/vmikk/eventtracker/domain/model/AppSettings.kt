package dev.vmikk.eventtracker.domain.model

import dev.vmikk.eventtracker.domain.backup.BackupIssue
import java.time.DayOfWeek
import java.time.LocalTime

/** Appearance choice; [SYSTEM] follows the device setting. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** How often scheduled automatic backups run. */
enum class BackupFrequency { DAILY, WEEKLY }

/**
 * User preferences. Defaults here are the values used before the user changes anything.
 *
 * @property weekStart first day of the week; `null` follows the device locale.
 * @property backupEnabled automatic (scheduled) backups on/off; they go to every configured target.
 * @property lastBackupSuccessAt last backup written to the local folder (epoch millis).
 * @property backupFolderUri persisted Storage Access Framework tree URI of the local backup folder; `null` = none.
 * @property driveAccount email of the connected Google account; `null` = Google Drive not connected.
 * @property lastDriveBackupAt last backup uploaded to Google Drive (epoch millis).
 * @property backupIssue unresolved "action needed" problem of the last backup run; `null` = none.
 * @property reminderTime daily reminder time; `null` means reminders are off.
 * @property quickTileTypeId event type toggled by the Quick Settings tile; `null` (or an archived/deleted id) = none
 *   chosen. Device-bound: not part of backups.
 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val weekStart: DayOfWeek? = null,
    val maxMarkersPerCell: Int = DEFAULT_MAX_MARKERS,
    val backupEnabled: Boolean = false,
    val backupFrequency: BackupFrequency = BackupFrequency.DAILY,
    val lastBackupSuccessAt: Long? = null,
    val backupFolderUri: String? = null,
    val driveAccount: String? = null,
    val lastDriveBackupAt: Long? = null,
    val backupIssue: BackupIssue? = null,
    val reminderTime: LocalTime? = null,
    val onboardingDone: Boolean = false,
    val appLockEnabled: Boolean = false,
    val quickTileTypeId: String? = null,
) {
    companion object {
        const val DEFAULT_MAX_MARKERS = 3
        val MAX_MARKERS_RANGE = 1..6
    }
}
