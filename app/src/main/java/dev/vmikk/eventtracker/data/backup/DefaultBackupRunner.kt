package dev.vmikk.eventtracker.data.backup

import dev.vmikk.eventtracker.domain.backup.BackupDestination
import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.backup.BackupRunResult
import dev.vmikk.eventtracker.domain.backup.BackupRunner
import dev.vmikk.eventtracker.domain.backup.BackupService
import dev.vmikk.eventtracker.domain.backup.BackupTarget
import dev.vmikk.eventtracker.domain.backup.BackupTrigger
import dev.vmikk.eventtracker.domain.backup.DestinationException
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import dev.vmikk.eventtracker.domain.backup.DriveConnector
import dev.vmikk.eventtracker.domain.backup.FolderDestinationFactory
import dev.vmikk.eventtracker.domain.backup.PassphraseStore
import dev.vmikk.eventtracker.domain.backup.RetentionPolicy
import dev.vmikk.eventtracker.domain.backup.TargetOutcome
import dev.vmikk.eventtracker.domain.backup.backupFileName
import dev.vmikk.eventtracker.domain.backup.selectBackupsToDelete
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** See [BackupRunner] for the exact pipeline. Singleton so its mutex serializes runs app-wide. */
@Singleton
class DefaultBackupRunner @Inject constructor(
    private val backupService: BackupService,
    private val passphraseStore: PassphraseStore,
    private val settings: SettingsRepository,
    private val driveConnector: DriveConnector,
    private val folderDestinationFactory: FolderDestinationFactory,
    private val clock: Clock,
) : BackupRunner {
    /** Not injected (no configuration UI yet); tests may override. */
    internal var retention: RetentionPolicy = RetentionPolicy()

    private val mutex = Mutex()

    override suspend fun run(trigger: BackupTrigger): BackupRunResult = mutex.withLock { runLocked() }

    private suspend fun runLocked(): BackupRunResult {
        val now = Instant.now(clock)
        val current = settings.settings.first()
        val targets = buildList {
            if (current.driveAccount != null) add(BackupTarget.DRIVE)
            if (current.backupFolderUri != null) add(BackupTarget.FOLDER)
        }
        if (targets.isEmpty()) return BackupRunResult(now, emptyMap())

        val bytes = try {
            createBackupBytes() ?: return finish(now, targets, emptyMap(), BackupIssue.PASSPHRASE_UNAVAILABLE)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            val failed = targets.associateWith<BackupTarget, TargetOutcome> {
                TargetOutcome.Failed(DestinationProblem.FAILED)
            }
            return finish(now, targets, failed, null)
        }

        val outcomes = linkedMapOf<BackupTarget, TargetOutcome>()
        for (target in targets) {
            outcomes[target] = writeTo(target, current.backupFolderUri, bytes, now)
        }
        return finish(now, targets, outcomes, null)
    }

    /** The backup bytes, or null when encryption is on but the passphrase cannot be read. */
    private suspend fun createBackupBytes(): ByteArray? {
        val passphrase = if (passphraseStore.hasPassphrase.first()) {
            passphraseStore.get() ?: return null
        } else {
            null
        }
        try {
            return backupService.createBackup(passphrase)
        } finally {
            passphrase?.fill('\u0000')
        }
    }

    private suspend fun finish(
        now: Instant,
        targets: List<BackupTarget>,
        outcomes: Map<BackupTarget, TargetOutcome>,
        issue: BackupIssue?,
    ): BackupRunResult {
        val result = BackupRunResult(now, outcomes, issue)
        if (outcomes[BackupTarget.DRIVE] is TargetOutcome.Written) settings.setLastDriveBackupAt(now.toEpochMilli())
        if (outcomes[BackupTarget.FOLDER] is TargetOutcome.Written) settings.setLastBackupSuccessAt(now.toEpochMilli())
        if (targets.isNotEmpty()) settings.setBackupIssue(result.issues.firstOrNull())
        return result
    }

    private suspend fun writeTo(
        target: BackupTarget,
        folderUri: String?,
        bytes: ByteArray,
        now: Instant,
    ): TargetOutcome = try {
        val destination = when (target) {
            BackupTarget.DRIVE -> driveConnector.destination()
            BackupTarget.FOLDER -> folderDestinationFactory.forFolder(requireNotNull(folderUri))
        }
        val file = destination.write(backupFileName(now, clock.zone), bytes)
        TargetOutcome.Written(file, prune(destination, now))
    } catch (e: CancellationException) {
        throw e
    } catch (e: DestinationException) {
        when (e.problem) {
            DestinationProblem.AUTH_REQUIRED -> TargetOutcome.ActionNeeded(BackupIssue.DRIVE_AUTH_REQUIRED)
            DestinationProblem.NOT_CONFIGURED -> TargetOutcome.ActionNeeded(BackupIssue.DRIVE_NOT_CONFIGURED)
            DestinationProblem.NO_SPACE -> TargetOutcome.ActionNeeded(BackupIssue.DRIVE_NO_SPACE)
            DestinationProblem.ACCESS_LOST -> TargetOutcome.ActionNeeded(BackupIssue.FOLDER_UNAVAILABLE)
            DestinationProblem.TRANSIENT, DestinationProblem.FAILED -> TargetOutcome.Failed(e.problem)
        }
    } catch (_: Exception) {
        TargetOutcome.Failed(DestinationProblem.FAILED)
    }

    /** Deletes what the retention policy no longer needs; failures are ignored. Returns how many were deleted. */
    private suspend fun prune(destination: BackupDestination, now: Instant): Int {
        val doomed = try {
            selectBackupsToDelete(destination.list(), now, clock.zone, retention)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return 0
        }
        var deleted = 0
        for (file in doomed) {
            try {
                destination.delete(file)
                deleted++
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Retention is best effort: the backup itself was written.
            }
        }
        return deleted
    }
}
