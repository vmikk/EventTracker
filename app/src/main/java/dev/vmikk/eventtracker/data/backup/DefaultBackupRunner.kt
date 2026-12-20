package dev.vmikk.eventtracker.data.backup

import dev.vmikk.eventtracker.domain.backup.BackupRunResult
import dev.vmikk.eventtracker.domain.backup.BackupRunner
import dev.vmikk.eventtracker.domain.backup.BackupService
import dev.vmikk.eventtracker.domain.backup.BackupTrigger
import dev.vmikk.eventtracker.domain.backup.DriveConnector
import dev.vmikk.eventtracker.domain.backup.FolderDestinationFactory
import dev.vmikk.eventtracker.domain.backup.PassphraseStore
import dev.vmikk.eventtracker.domain.backup.RetentionPolicy
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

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

    override suspend fun run(trigger: BackupTrigger): BackupRunResult = TODO("T4.3")
}
