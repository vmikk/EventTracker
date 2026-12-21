package dev.vmikk.eventtracker.ui.backup

import dev.vmikk.eventtracker.domain.backup.BackupFile
import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.backup.BackupPreview
import dev.vmikk.eventtracker.domain.backup.BackupProblem
import dev.vmikk.eventtracker.domain.backup.BackupTarget
import dev.vmikk.eventtracker.domain.backup.ConsentRequest
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import dev.vmikk.eventtracker.domain.backup.MIN_PASSPHRASE_LENGTH
import dev.vmikk.eventtracker.domain.backup.RestoreMode
import dev.vmikk.eventtracker.domain.backup.RestoreSummary
import dev.vmikk.eventtracker.domain.model.BackupFrequency
import java.time.Instant
import java.time.ZoneId

/** Where a listed backup lives. */
enum class BackupSource { DRIVE, FOLDER }

/**
 * One backup file; [at] is its modification time, or the time parsed from its name. Drive files also carry
 * `file.deviceName` (shown in the restore list).
 */
data class BackupItem(val file: BackupFile, val at: Instant?, val source: BackupSource = BackupSource.FOLDER)

/** Google Drive section. */
data class DriveState(
    /** Connected account email; null = not connected. */
    val account: String? = null,
    /** connect()/finishConnect() in progress. */
    val connecting: Boolean = false,
    /**
     * Last connect attempt failed: NOT_CONFIGURED → persistent "Google Drive isn't available in this build" text
     * (with Connect still enabled to retry); TRANSIENT → "No connection"; FAILED → generic. Cleared on next attempt.
     */
    val connectError: DestinationProblem? = null,
    val lastBackupAt: Instant? = null,
    val backups: List<BackupItem> = emptyList(),
    val backupsLoading: Boolean = false,
    /** Listing failed; AUTH_REQUIRED shows "Reconnect" instead of a generic error. */
    val backupsError: DestinationProblem? = null,
) {
    val connected: Boolean get() = account != null
}

/** Scheduled backups. */
data class AutoBackupState(
    val enabled: Boolean = false,
    val frequency: BackupFrequency = BackupFrequency.DAILY,
    /** The switch is only enabled when at least one target (Drive or folder) is configured. */
    val available: Boolean = false,
    /** Unresolved "action needed" problem, shown as an error card with a fix action. */
    val issue: BackupIssue? = null,
)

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

    data class DriveConnected(val account: String) : BackupMessage

    data object DriveDisconnected : BackupMessage

    /** "Back up now" finished: [written] targets succeeded, [failed] did not (details in the issue card / errors). */
    data class BackupRun(val written: Set<BackupTarget>, val failed: Set<BackupTarget>) : BackupMessage

    data object Failed : BackupMessage
}

/** Everything the backup screen shows. */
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
    val drive: DriveState = DriveState(),
    val autoBackup: AutoBackupState = AutoBackupState(),
    /** Consent UI to launch (one-shot): the screen launches it, then calls `onConsentLaunched`. */
    val consentRequest: ConsentRequest? = null,
    val confirmDisconnect: Boolean = false,
) {
    val hasFolder: Boolean get() = folderUri != null
    val canBackUp: Boolean get() = (hasFolder || drive.connected) && !busy
}

/** Why a backup passphrase is rejected. */
enum class PassphraseError { TOO_SHORT, MISMATCH }

/** Validation shared by the dialog and the ViewModel; null = acceptable. */
fun validatePassphrase(passphrase: CharSequence, confirmation: CharSequence): PassphraseError? = when {
    passphrase.length < MIN_PASSPHRASE_LENGTH -> PassphraseError.TOO_SHORT
    passphrase.toString() != confirmation.toString() -> PassphraseError.MISMATCH
    else -> null
}
