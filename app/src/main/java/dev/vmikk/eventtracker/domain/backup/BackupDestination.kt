package dev.vmikk.eventtracker.domain.backup

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A place backup files live: a user-chosen local folder (M3) or Google Drive appDataFolder (M4). */
interface BackupDestination {
    /** Backup files of this app (name matches [isBackupFileName]), newest first. */
    suspend fun list(): List<BackupFile>

    suspend fun write(name: String, bytes: ByteArray): BackupFile

    suspend fun read(file: BackupFile): ByteArray

    suspend fun delete(file: BackupFile)
}

/** @property id destination-specific handle (document URI, Drive file id). */
data class BackupFile(val id: String, val name: String, val sizeBytes: Long?, val modifiedAt: Instant?)

const val BACKUP_FILE_EXTENSION = "etbk"
const val BACKUP_FILE_MIME = "application/octet-stream"

private val fileNameTime = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")

/** `eventtracker-2026-12-19-230512.etbk` in local time. */
fun backupFileName(at: Instant, zone: ZoneId): String =
    "eventtracker-${LocalDateTime.ofInstant(at, zone).format(fileNameTime)}.$BACKUP_FILE_EXTENSION"

fun isBackupFileName(name: String): Boolean =
    name.startsWith("eventtracker-") && name.endsWith(".$BACKUP_FILE_EXTENSION")

/** Creates the destination for a user-picked local folder (SAF tree URI). */
fun interface FolderDestinationFactory {
    fun forFolder(treeUri: String): BackupDestination
}
