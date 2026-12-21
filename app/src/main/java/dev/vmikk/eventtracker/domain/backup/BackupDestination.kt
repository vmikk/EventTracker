package dev.vmikk.eventtracker.domain.backup

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * A place backup files live: a user-chosen local folder (M3) or Google Drive appDataFolder (M4).
 * Every method may throw [DestinationException] (expected, user-actionable or transient failures); anything else is
 * a bug or an unexpected I/O error and is treated as [DestinationProblem.FAILED] by callers.
 */
interface BackupDestination {
    /** Backup files of this app (name matches [isBackupFileName]), newest first. */
    suspend fun list(): List<BackupFile>

    suspend fun write(name: String, bytes: ByteArray): BackupFile

    suspend fun read(file: BackupFile): ByteArray

    suspend fun delete(file: BackupFile)
}

/**
 * @property id destination-specific handle (document URI, Drive file id).
 * @property deviceName model of the device that made the backup, when the destination stores it (Drive does, as an
 *   `appProperties` entry; a local folder does not).
 */
data class BackupFile(
    val id: String,
    val name: String,
    val sizeBytes: Long?,
    val modifiedAt: Instant?,
    val deviceName: String? = null,
)

/** Why a destination operation failed. Decides between "retry later" and "action needed" (see [BackupIssue]). */
enum class DestinationProblem {
    /** Drive: no account connected, or consent revoked/expired — the user must connect again (UI needed). */
    AUTH_REQUIRED,

    /** Drive: this build has no Google OAuth client registered (package + signing SHA-1), or Play services missing. */
    NOT_CONFIGURED,

    /** Drive: the user's Drive storage is full. */
    NO_SPACE,

    /** Local folder: access lost (permission revoked, folder deleted, SD card removed). */
    ACCESS_LOST,

    /** Network down, timeout, HTTP 429/5xx: worth retrying later without user action. */
    TRANSIENT,

    /** Anything else (unexpected HTTP status, malformed response). */
    FAILED,
}

/** Failure of a [BackupDestination] operation, classified by [DestinationProblem]. */
class DestinationException(val problem: DestinationProblem, message: String? = null, cause: Throwable? = null) :
    Exception(message ?: problem.name, cause)

/** Extension of backup files, without the leading dot. */
const val BACKUP_FILE_EXTENSION = "etbk"

/** MIME type used when creating a backup file. */
const val BACKUP_FILE_MIME = "application/octet-stream"

private val fileNameTime = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")

/** `eventtracker-2026-12-19-230512.etbk` in local time. */
fun backupFileName(at: Instant, zone: ZoneId): String =
    "eventtracker-${LocalDateTime.ofInstant(at, zone).format(fileNameTime)}.$BACKUP_FILE_EXTENSION"

/** Whether [name] looks like a file name made by [backupFileName]. */
fun isBackupFileName(name: String): Boolean =
    name.startsWith("eventtracker-") && name.endsWith(".$BACKUP_FILE_EXTENSION")

/** Time encoded in a name made by [backupFileName], or null if it does not parse. */
fun parseBackupFileTime(name: String, zone: ZoneId): Instant? = try {
    LocalDateTime.parse(name.removePrefix("eventtracker-").removeSuffix(".$BACKUP_FILE_EXTENSION"), fileNameTime)
        .atZone(zone)
        .toInstant()
} catch (_: DateTimeException) {
    null
}

/** When this backup was made: the destination's modification time, else the time in its name; null if neither. */
fun BackupFile.madeAt(zone: ZoneId): Instant? = modifiedAt ?: parseBackupFileTime(name, zone)

/** Creates the destination for a user-picked local folder (SAF tree URI). */
fun interface FolderDestinationFactory {
    fun forFolder(treeUri: String): BackupDestination
}
