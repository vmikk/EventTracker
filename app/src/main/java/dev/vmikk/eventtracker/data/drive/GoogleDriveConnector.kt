package dev.vmikk.eventtracker.data.drive

import dev.vmikk.eventtracker.domain.backup.BackupDestination
import dev.vmikk.eventtracker.domain.backup.DriveConnectResult
import dev.vmikk.eventtracker.domain.backup.DriveConnector
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import javax.inject.Inject

/**
 * [DriveConnector] over [DriveAuthorizer] + [DriveApi]. Connect: authorize(account = stored or null) → Granted →
 * `about` → store email; NeedsConsent → pass through; Failed/Cancelled → mapped. If `about` returns no email the
 * connection fails (FAILED): the account must be known for silent authorization later.
 */
class GoogleDriveConnector @Inject constructor(
    private val authorizer: DriveAuthorizer,
    private val api: DriveApi,
    private val settings: SettingsRepository,
    private val destinationFactory: GoogleDriveDestination.Factory,
) : DriveConnector {
    override suspend fun connect(): DriveConnectResult = TODO("T4.2")

    override suspend fun finishConnect(consentResult: Any?): DriveConnectResult = TODO("T4.2")

    override suspend fun disconnect(): Unit = TODO("T4.2")

    override fun destination(): BackupDestination = destinationFactory.create()
}
