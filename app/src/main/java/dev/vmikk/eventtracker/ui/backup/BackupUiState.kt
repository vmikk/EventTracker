package dev.vmikk.eventtracker.ui.backup

import dev.vmikk.eventtracker.domain.backup.BACKUP_FILE_EXTENSION
import dev.vmikk.eventtracker.domain.backup.BackupFile
import dev.vmikk.eventtracker.domain.backup.BackupPreview
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import dev.vmikk.eventtracker.domain.backup.MIN_PASSPHRASE_LENGTH
import dev.vmikk.eventtracker.domain.backup.RestoreMode
import dev.vmikk.eventtracker.domain.backup.RestoreSummary
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One backup file in the chosen folder; [at] is its modification time, or the time parsed from its name. */
data class BackupItem(val file: BackupFile, val at: Instant?)

/** Dialogs of the encryption section. The typed passphrase never enters the state. */
sealed interface EncryptionDialog {
    /** Ask for a new passphrase (turning encryption on, or [change]ing it). */
    data class SetPassphrase(val change: Boolean) : EncryptionDialog

    data object ConfirmDisable : EncryptionDialog
}

/** Where the restore flow currently is; null in [BackupUiState] means no restore in progress. */
sealed interface RestoreStep {
    /** The backup is encrypted. [wrong] = a passphrase (stored or typed) was already tried and did not work. */
    data class AskPassphrase(val wrong: Boolean) : RestoreStep

    data class Preview(val preview: BackupPreview, val mode: RestoreMode) : RestoreStep

    data class Problem(val problem: BackupProblem) : RestoreStep

    /** REPLACE was aborted because the safety backup of the current data could not be written. */
    data object SafetyBackupFailed : RestoreStep
}

/** One-shot snackbar messages, consumed with `onMessageShown`. */
sealed interface BackupMessage {
    data object BackupSaved : BackupMessage

    data object FileSaved : BackupMessage

    data object PassphraseSaved : BackupMessage

    data object EncryptionDisabled : BackupMessage

    data class Restored(val summary: RestoreSummary) : BackupMessage

    data object Failed : BackupMessage
}

data class BackupUiState(
    val isLoading: Boolean = true,
    val folderUri: String? = null,
    /** Display name of the folder; null while unknown (or when the provider reports none). */
    val folderName: String? = null,
    val lastBackupAt: Instant? = null,
    val zone: ZoneId = ZoneId.systemDefault(),
    val encrypted: Boolean = false,
    val backups: List<BackupItem> = emptyList(),
    /** The folder could not be listed (permission lost, folder deleted). */
    val backupsError: Boolean = false,
    val busy: Boolean = false,
    val encryptionDialog: EncryptionDialog? = null,
    val restoreStep: RestoreStep? = null,
    val message: BackupMessage? = null,
) {
    val hasFolder: Boolean get() = folderUri != null
    val canBackUp: Boolean get() = hasFolder && !busy
}

enum class PassphraseError { TOO_SHORT, MISMATCH }

/** Validation shared by the dialog and the ViewModel; null = acceptable. */
fun validatePassphrase(passphrase: CharSequence, confirmation: CharSequence): PassphraseError? = when {
    passphrase.length < MIN_PASSPHRASE_LENGTH -> PassphraseError.TOO_SHORT
    passphrase.toString() != confirmation.toString() -> PassphraseError.MISMATCH
    else -> null
}

private val fileNameTime = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")

/** Time encoded in a name made by `backupFileName`, or null if it does not parse. */
fun parseBackupFileTime(name: String, zone: ZoneId): Instant? = try {
    LocalDateTime.parse(name.removePrefix("eventtracker-").removeSuffix(".$BACKUP_FILE_EXTENSION"), fileNameTime)
        .atZone(zone)
        .toInstant()
} catch (_: DateTimeException) {
    null
}
