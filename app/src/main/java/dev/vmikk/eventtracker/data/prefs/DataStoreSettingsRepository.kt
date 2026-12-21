package dev.vmikk.eventtracker.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.BackupFrequency
import dev.vmikk.eventtracker.domain.model.ThemeMode
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** [SettingsRepository] backed by Jetpack DataStore preferences. */
@Singleton
class DataStoreSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toAppSettings() }
        .distinctUntilChanged()

    override suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }

    override suspend fun setDynamicColor(enabled: Boolean) = edit { it[Keys.DYNAMIC_COLOR] = enabled }

    override suspend fun setWeekStart(day: DayOfWeek?) = edit {
        if (day == null) it.remove(Keys.WEEK_START) else it[Keys.WEEK_START] = day.value
    }

    override suspend fun setMaxMarkersPerCell(count: Int) = edit {
        it[Keys.MAX_MARKERS] = count.coerceIn(AppSettings.MAX_MARKERS_RANGE)
    }

    override suspend fun setBackupEnabled(enabled: Boolean) = edit { it[Keys.BACKUP_ENABLED] = enabled }

    override suspend fun setBackupFrequency(frequency: BackupFrequency) = edit {
        it[Keys.BACKUP_FREQUENCY] = frequency.name
    }

    override suspend fun setLastBackupSuccessAt(epochMillis: Long?) = edit {
        if (epochMillis == null) it.remove(Keys.LAST_BACKUP_SUCCESS) else it[Keys.LAST_BACKUP_SUCCESS] = epochMillis
    }

    override suspend fun setBackupFolderUri(uri: String?) = edit {
        if (uri == null) it.remove(Keys.BACKUP_FOLDER_URI) else it[Keys.BACKUP_FOLDER_URI] = uri
    }

    override suspend fun setDriveAccount(email: String?) = edit {
        if (email == null) it.remove(Keys.DRIVE_ACCOUNT) else it[Keys.DRIVE_ACCOUNT] = email
    }

    override suspend fun setLastDriveBackupAt(epochMillis: Long?) = edit {
        if (epochMillis == null) it.remove(Keys.LAST_DRIVE_BACKUP) else it[Keys.LAST_DRIVE_BACKUP] = epochMillis
    }

    override suspend fun setBackupIssue(issue: BackupIssue?) = edit {
        if (issue == null) it.remove(Keys.BACKUP_ISSUE) else it[Keys.BACKUP_ISSUE] = issue.name
    }

    override suspend fun setReminderTime(time: LocalTime?) = edit {
        if (time == null) it.remove(Keys.REMINDER_MINUTE) else it[Keys.REMINDER_MINUTE] = time.toSecondOfDay() / 60
    }

    override suspend fun setOnboardingDone(done: Boolean) = edit { it[Keys.ONBOARDING_DONE] = done }

    override suspend fun setAppLockEnabled(enabled: Boolean) = edit { it[Keys.APP_LOCK] = enabled }

    override suspend fun setQuickTileTypeId(id: String?) = edit {
        if (id == null) it.remove(Keys.QUICK_TILE_TYPE) else it[Keys.QUICK_TILE_TYPE] = id
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        dataStore.edit(block)
    }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val WEEK_START = intPreferencesKey("week_start")
        val MAX_MARKERS = intPreferencesKey("max_markers_per_cell")
        val BACKUP_ENABLED = booleanPreferencesKey("backup_enabled")
        val BACKUP_FREQUENCY = stringPreferencesKey("backup_frequency")
        val LAST_BACKUP_SUCCESS = longPreferencesKey("last_backup_success_at")
        val BACKUP_FOLDER_URI = stringPreferencesKey("backup_folder_uri")
        val DRIVE_ACCOUNT = stringPreferencesKey("drive_account")
        val LAST_DRIVE_BACKUP = longPreferencesKey("last_drive_backup_at")
        val BACKUP_ISSUE = stringPreferencesKey("backup_issue")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute_of_day")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        val QUICK_TILE_TYPE = stringPreferencesKey("quick_tile_type_id")
    }

    private fun Preferences.toAppSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = enumOrDefault(this[Keys.THEME_MODE], defaults.themeMode),
            dynamicColor = this[Keys.DYNAMIC_COLOR] ?: defaults.dynamicColor,
            weekStart = this[Keys.WEEK_START]?.takeIf { it in 1..7 }?.let(DayOfWeek::of),
            maxMarkersPerCell = (this[Keys.MAX_MARKERS] ?: defaults.maxMarkersPerCell)
                .coerceIn(AppSettings.MAX_MARKERS_RANGE),
            backupEnabled = this[Keys.BACKUP_ENABLED] ?: defaults.backupEnabled,
            backupFrequency = enumOrDefault(this[Keys.BACKUP_FREQUENCY], defaults.backupFrequency),
            lastBackupSuccessAt = this[Keys.LAST_BACKUP_SUCCESS],
            backupFolderUri = this[Keys.BACKUP_FOLDER_URI],
            driveAccount = this[Keys.DRIVE_ACCOUNT],
            lastDriveBackupAt = this[Keys.LAST_DRIVE_BACKUP],
            backupIssue = this[Keys.BACKUP_ISSUE]?.let { n -> BackupIssue.entries.firstOrNull { it.name == n } },
            reminderTime = this[Keys.REMINDER_MINUTE]
                ?.takeIf { it in 0 until MINUTES_PER_DAY }
                ?.let { LocalTime.of(it / 60, it % 60) },
            onboardingDone = this[Keys.ONBOARDING_DONE] ?: defaults.onboardingDone,
            appLockEnabled = this[Keys.APP_LOCK] ?: defaults.appLockEnabled,
            quickTileTypeId = this[Keys.QUICK_TILE_TYPE],
        )
    }

    private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default

    private companion object {
        const val MINUTES_PER_DAY = 24 * 60
    }
}
