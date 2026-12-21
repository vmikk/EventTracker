package dev.vmikk.eventtracker.domain.backup

import java.time.Instant
import java.time.LocalDate

/** Why a backup could not be read or restored. The UI maps each to a message. */
enum class BackupProblem {
    /** Not a backup of this app (unknown container/JSON, wrong `format`). */
    NOT_A_BACKUP,

    /** `schemaVersion` (or container version) newer than this app understands: update the app. */
    NEWER_FORMAT,

    /** Truncated / damaged file (bad gzip, bad JSON, bad container header). */
    CORRUPT,

    /** Encrypted and no passphrase was given. */
    PASSPHRASE_REQUIRED,

    /** Encrypted and the passphrase is wrong — or the encrypted data was tampered with (GCM cannot tell apart). */
    WRONG_PASSPHRASE,

    /** Parsed, but the content breaks the rules (unknown enum name, dangling reference, duplicate id, …). */
    INVALID_CONTENT,
}

/** Failure while reading or restoring a backup, classified by [BackupProblem]. */
class BackupException(val problem: BackupProblem, message: String? = null, cause: Throwable? = null) :
    Exception(message ?: problem.name, cause)

/** How a restore combines the backup with the data already on the device. */
enum class RestoreMode {
    /** Delete all tracked data, then insert the backup's data (and apply its portable settings). */
    REPLACE,

    /** Keep current data and add the backup's (see [BackupRepository.restore] for the rules). Settings untouched. */
    MERGE,
}

/** What a backup contains; shown before the user confirms a restore. */
data class BackupPreview(
    val exportedAt: Instant?,
    val appVersion: String?,
    val encrypted: Boolean,
    val eventTypes: Int,
    val properties: Int,
    val dayEntries: Int,
    val customEntries: Int,
    /** Earliest/latest date of any day or custom entry; null when there are none. */
    val firstDate: LocalDate?,
    val lastDate: LocalDate?,
)

/** Result of a successful restore. Counts are rows written (inserted or updated), not rows in the backup. */
data class RestoreSummary(
    val eventTypes: Int,
    val dayEntries: Int,
    val customEntries: Int,
    /** Property values dropped because they did not match their property (wrong kind, unknown option, …). */
    val droppedValues: Int = 0,
)

/** A backup file that was read and validated, ready to preview and restore. */
class OpenedBackup(val document: BackupDocument, val preview: BackupPreview)
