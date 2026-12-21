package dev.vmikk.eventtracker.domain.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/*
 * Portable backup / export document, schemaVersion 1. The JSON shape is specified in docs/data-model.md
 * ("Portable backup / export JSON"); change both together.
 *
 * Enum-like fields (kind, state, themeMode) are plain strings here so that an unknown name is reported by
 * validation as a clear "invalid content" error instead of a serialization exception. Dates are ISO yyyy-MM-dd.
 */

/** Value of the `format` field that identifies an EventTracker backup. */
const val BACKUP_FORMAT = "eventtracker-backup"

/** Schema version written by this app; newer files are rejected on restore. */
const val BACKUP_SCHEMA_VERSION = 1

/** Root object of a backup JSON file. */
@Serializable
data class BackupDocument(
    val format: String = BACKUP_FORMAT,
    val schemaVersion: Int = BACKUP_SCHEMA_VERSION,
    /** ISO-8601 instant, e.g. `2026-12-19T21:00:00Z`. */
    val exportedAt: String,
    val app: BackupAppInfo? = null,
    val categories: List<BackupCategory> = emptyList(),
    val eventTypes: List<BackupEventType> = emptyList(),
    val dayEntries: List<BackupDayEntry> = emptyList(),
    val customEntries: List<BackupCustomEntry> = emptyList(),
    val settings: BackupSettings? = null,
)

/** Informational only; never used to decide compatibility (that is [BackupDocument.schemaVersion]). */
@Serializable
data class BackupAppInfo(val versionName: String? = null, val dbVersion: Int? = null)

/** Backup form of a [Category]. */
@Serializable
data class BackupCategory(val id: String, val name: String, val sortOrder: Int = 0)

/** Backup form of an [EventType]. */
@Serializable
data class BackupEventType(
    val id: String,
    val name: String,
    val emoji: String? = null,
    val color: Int,
    val categoryId: String? = null,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
    val properties: List<BackupProperty> = emptyList(),
)

/** Backup form of an event property. */
@Serializable
data class BackupProperty(
    val id: String,
    val name: String,
    /** [dev.vmikk.eventtracker.domain.model.PropertyKind] name. */
    val kind: String,
    val unit: String? = null,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
    /** Reserved kind-specific settings; round-tripped verbatim (unknown keys preserved). */
    val config: JsonObject? = null,
    val createdAt: Long? = null,
    val updatedAt: Long? = null,
    val options: List<BackupOption> = emptyList(),
)

/** Backup form of a property option. */
@Serializable
data class BackupOption(val id: String, val label: String, val sortOrder: Int = 0, val archived: Boolean = false)

/** Backup form of a day entry. */
@Serializable
data class BackupDayEntry(
    /** ISO yyyy-MM-dd. */
    val date: String,
    val eventTypeId: String,
    /** [dev.vmikk.eventtracker.domain.model.EntryState] name. */
    val state: String,
    val count: Int = 1,
    val note: String? = null,
    val updatedAt: Long,
    val values: List<BackupValue> = emptyList(),
)

/** Exactly one payload field is set, matching the property's kind (see docs/data-model.md). */
@Serializable
data class BackupValue(
    val propertyId: String,
    val number: Double? = null,
    val minutes: Int? = null,
    val bool: Boolean? = null,
    val optionIds: List<String>? = null,
    val text: String? = null,
)

/** Backup form of a custom entry. */
@Serializable
data class BackupCustomEntry(
    val id: String,
    /** ISO yyyy-MM-dd. */
    val date: String,
    val text: String,
    val note: String? = null,
    val createdAt: Long,
)

/**
 * Portable user preferences, applied on a REPLACE restore. Device-bound settings (backup destination/schedule, app
 * lock, onboarding) are deliberately not part of a backup. Absent themeMode / dynamicColor / maxMarkersPerCell keep
 * the current value; absent weekStart / reminderTime mean "follow locale" / "reminders off" (their defaults).
 */
@Serializable
data class BackupSettings(
    /** [dev.vmikk.eventtracker.domain.model.ThemeMode] name. */
    val themeMode: String? = null,
    val dynamicColor: Boolean? = null,
    /** ISO day-of-week number 1 (Monday)..7; absent = follow locale. */
    val weekStart: Int? = null,
    val maxMarkersPerCell: Int? = null,
    /** "HH:mm"; absent = reminders off. */
    val reminderTime: String? = null,
)

/** JSON configurations for backups: compact for backup files, pretty for user-facing exports. */
object BackupJson {
    val compact: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }
    val pretty: Json = Json(compact) { prettyPrint = true }
}
