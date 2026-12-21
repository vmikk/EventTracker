package dev.vmikk.eventtracker.ui.navigation

import kotlinx.serialization.Serializable

/** Type-safe Navigation-Compose routes. */
@Serializable
data object CalendarRoute

/** Route to the stats screen. */
@Serializable
data object StatsRoute

/** Route to the settings screen. */
@Serializable
data object SettingsRoute

/** Deep link to [SettingsRoute] (Quick Settings tile with no type chosen; explicit ACTION_VIEW intent). */
const val SETTINGS_DEEP_LINK = "eventtracker://settings"

/** First-launch onboarding; the start destination while `AppSettings.onboardingDone` is false. */
@Serializable
data object OnboardingRoute

/** Event-type management list; reachable from Settings and from the day sheet. */
@Serializable
data object EventTypesRoute

/** Create (`typeId == null`) or edit an event type. */
@Serializable
data class EventTypeEditRoute(val typeId: String? = null)

/**
 * Stats of one event type. The period the user was looking at is passed along ([periodKind] = `PeriodKind.name`,
 * inclusive epoch-day range) so the detail opens on the same period.
 */
@Serializable
data class TypeStatsRoute(
    val typeId: String,
    val periodKind: String,
    val startEpochDay: Long,
    val endEpochDay: Long,
)

/** Backup & restore: Google Drive + local folder backups, auto backup, encryption, restore/import from a file. */
@Serializable
data object BackupRoute

/** Deep link to [BackupRoute] (used by the "Backup — action needed" notification via an explicit ACTION_VIEW intent). */
const val BACKUP_DEEP_LINK = "eventtracker://backup"

/** Export to JSON / CSV / TSV for a date range. */
@Serializable
data object ExportRoute
