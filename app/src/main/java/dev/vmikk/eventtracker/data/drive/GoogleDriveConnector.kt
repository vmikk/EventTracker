package dev.vmikk.eventtracker.data.drive

import dev.vmikk.eventtracker.domain.backup.BackupDestination
import dev.vmikk.eventtracker.domain.backup.DestinationException
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import dev.vmikk.eventtracker.domain.backup.DriveConnectResult
import dev.vmikk.eventtracker.domain.backup.DriveConnector
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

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
    override suspend fun connect(): DriveConnectResult =
        handle(authorizer.authorize(settings.settings.first().driveAccount))

    override suspend fun finishConnect(consentResult: Any?): DriveConnectResult =
        when (val a = authorizer.fromConsentResult(consentResult)) {
            // Consent was just given; asking for it again means something is wrong.
            is DriveAuthorization.NeedsConsent -> DriveConnectResult.Failed(DestinationProblem.FAILED)

            else -> handle(a)
        }

    override suspend fun disconnect() {
        settings.settings.first().driveAccount?.let { account ->
            try {
                authorizer.revoke(account)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Best effort: offline or already revoked; the account is forgotten locally regardless.
            }
        }
        settings.setDriveAccount(null)
        settings.setLastDriveBackupAt(null)
    }

    private suspend fun handle(authorization: DriveAuthorization): DriveConnectResult = when (authorization) {
        is DriveAuthorization.Granted -> learnAccount(authorization.accessToken)
        is DriveAuthorization.NeedsConsent -> DriveConnectResult.NeedsConsent(authorization.request)
        DriveAuthorization.Cancelled -> DriveConnectResult.Cancelled
        is DriveAuthorization.Failed -> DriveConnectResult.Failed(authorization.problem)
    }

    private suspend fun learnAccount(token: String): DriveConnectResult {
        val account = settings.settings.first().driveAccount
        val about = try {
            callDrive(authorizer, account, token) { api.about(it) }
        } catch (e: DestinationException) {
            // AUTH_REQUIRED (token rejected twice / consent needed again) is not a connect-time outcome.
            val problem = if (e.problem == DestinationProblem.AUTH_REQUIRED) DestinationProblem.FAILED else e.problem
            return DriveConnectResult.Failed(problem)
        }
        val email = about.email
        if (email.isNullOrBlank()) return DriveConnectResult.Failed(DestinationProblem.FAILED)
        settings.setDriveAccount(email)
        return DriveConnectResult.Connected(email)
    }

    override fun destination(): BackupDestination = destinationFactory.create()
}
