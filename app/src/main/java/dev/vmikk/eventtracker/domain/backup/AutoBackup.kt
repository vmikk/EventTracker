package dev.vmikk.eventtracker.domain.backup

import dev.vmikk.eventtracker.domain.model.BackupFrequency
import java.time.Instant

/** Where backups go. A run writes to every configured target: Drive when an account is connected, the folder when set. */
enum class BackupTarget { DRIVE, FOLDER }

/**
 * Something the user has to fix before backups work again ("Action needed"). Persisted in settings
 * (`AppSettings.backupIssue`), shown on the Backup screen and — for scheduled runs — as a notification.
 */
enum class BackupIssue {
    /** Drive consent needed again (revoked, expired, account removed from device). Fix: reconnect. */
    DRIVE_AUTH_REQUIRED,

    /** No OAuth client for this build / Play services missing. Fix: none in-app (developer setup); disconnect. */
    DRIVE_NOT_CONFIGURED,

    /** Drive storage full. Fix: free space in Google Drive. */
    DRIVE_NO_SPACE,

    /** The backup folder is no longer accessible. Fix: pick the folder again. */
    FOLDER_UNAVAILABLE,

    /**
     * Encryption is on but the stored passphrase cannot be read on this device (Keystore key gone). Nothing was
     * backed up — the runner never silently falls back to an unencrypted backup. Fix: set the passphrase again.
     */
    PASSPHRASE_UNAVAILABLE,
}

/** What started a backup run. */
enum class BackupTrigger {
    /** "Back up now" button. */
    MANUAL,

    /** Safety backup right before a REPLACE restore. */
    BEFORE_RESTORE,

    /** WorkManager periodic run. */
    SCHEDULED,
}

/** Per-target outcome of one run. */
sealed interface TargetOutcome {
    data class Written(val file: BackupFile, val prunedFiles: Int) : TargetOutcome

    /** User action needed for this target. */
    data class ActionNeeded(val issue: BackupIssue) : TargetOutcome

    /** Network/server trouble or an unexpected error; a scheduled run is retried later. */
    data class Failed(val problem: DestinationProblem) : TargetOutcome
}

/**
 * Result of [BackupRunner.run].
 * @property issue set when the run as a whole could not start (PASSPHRASE_UNAVAILABLE); then [outcomes] is empty.
 */
data class BackupRunResult(
    val at: Instant,
    val outcomes: Map<BackupTarget, TargetOutcome>,
    val issue: BackupIssue? = null,
) {
    val noTargets: Boolean get() = outcomes.isEmpty() && issue == null
    val anyWritten: Boolean get() = outcomes.values.any { it is TargetOutcome.Written }
    val allWritten: Boolean get() = outcomes.isNotEmpty() && outcomes.values.all { it is TargetOutcome.Written }

    /** Every issue of this run: the run-level one plus per-target ones. */
    val issues: List<BackupIssue>
        get() = listOfNotNull(issue) + outcomes.values.filterIsInstance<TargetOutcome.ActionNeeded>().map { it.issue }

    /** True when a later retry could succeed without user action (some target failed transiently). */
    val retryable: Boolean
        get() = outcomes.values.any { it is TargetOutcome.Failed && it.problem == DestinationProblem.TRANSIENT }
}

/**
 * The one backup pipeline (used by the Backup screen, the safety backup before REPLACE and the worker):
 *
 * 0. Targets: DRIVE if `settings.driveAccount != null`, FOLDER if `settings.backupFolderUri != null`. None → return
 *    at once (`noTargets`): no passphrase read, no backup built, settings untouched.
 * 1. Passphrase: if `PassphraseStore.hasPassphrase` but `get()` returns null → result with
 *    `issue = PASSPHRASE_UNAVAILABLE`, nothing written. Otherwise build ONE backup (`BackupService.createBackup`),
 *    wipe the passphrase.
 * 2. For each target, independently: write `backupFileName(now)`; then list + delete what [selectBackupsToDelete]
 *    picks (retention failures are ignored: the backup itself succeeded). Map [DestinationException] problems: AUTH_REQUIRED →
 *    DRIVE_AUTH_REQUIRED, NOT_CONFIGURED → DRIVE_NOT_CONFIGURED, NO_SPACE → DRIVE_NO_SPACE, ACCESS_LOST →
 *    FOLDER_UNAVAILABLE (ActionNeeded); TRANSIENT/FAILED → Failed. Any other exception (not cancellation) → Failed(FAILED).
 * 3. Settings: DRIVE written → `lastDriveBackupAt = now`; FOLDER written → `lastBackupSuccessAt = now`.
 *    `backupIssue` = first of [BackupRunResult.issues], or null when the run had none (a run fixes a stale issue);
 *    left unchanged when no target is configured.
 *
 * Never throws except [kotlin.coroutines.cancellation.CancellationException]. Runs are serialized (a mutex): a
 * manual run while the worker runs waits for it.
 */
interface BackupRunner {
    suspend fun run(trigger: BackupTrigger): BackupRunResult
}

/** Applies the auto-backup schedule (WorkManager unique periodic work). Idempotent. */
interface BackupScheduler {
    /** Schedules periodic backups ([frequency], needs network when [needsNetwork]) or cancels them when ![enabled]. */
    fun apply(enabled: Boolean, frequency: BackupFrequency, needsNetwork: Boolean)
}

/** The "Backup — action needed" notification. */
interface BackupNotifier {
    /** Shows/updates the notification for [issue] (no-op without notification permission). Tap opens the Backup screen. */
    fun showActionNeeded(issue: BackupIssue)

    fun clear()
}
