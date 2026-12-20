package dev.vmikk.eventtracker.ui.navigation

import kotlinx.serialization.Serializable

/** Type-safe Navigation-Compose routes. */
@Serializable
data object CalendarRoute

@Serializable
data object StatsRoute

@Serializable
data object SettingsRoute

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

/** Backup & restore: local folder backups, encryption passphrase, restore/import from a file. */
@Serializable
data object BackupRoute

/** Export to JSON / CSV / TSV for a date range. */
@Serializable
data object ExportRoute
