package dev.vmikk.eventtracker.domain.model

import java.time.DayOfWeek
import java.time.LocalTime

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class BackupFrequency { DAILY, WEEKLY }

/**
 * User preferences. Defaults here are the values used before the user changes anything.
 *
 * @property weekStart first day of the week; `null` follows the device locale.
 * @property backupFolderUri persisted Storage Access Framework tree URI of the local backup folder; `null` = none.
 * @property reminderTime daily reminder time; `null` means reminders are off.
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
    val reminderTime: LocalTime? = null,
    val onboardingDone: Boolean = false,
    val appLockEnabled: Boolean = false,
) {
    companion object {
        const val DEFAULT_MAX_MARKERS = 3
        val MAX_MARKERS_RANGE = 1..6
    }
}
