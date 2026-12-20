package dev.vmikk.eventtracker.data.drive

import dev.vmikk.eventtracker.domain.backup.BACKUP_FILE_MIME
import dev.vmikk.eventtracker.domain.backup.BackupDestination
import dev.vmikk.eventtracker.domain.backup.BackupFile
import dev.vmikk.eventtracker.domain.backup.DestinationException
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import dev.vmikk.eventtracker.domain.backup.isBackupFileName
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Drive appDataFolder as a [BackupDestination]. Each operation: account = `settings.driveAccount` (null →
 * AUTH_REQUIRED) → `authorizer.authorize(account)` (NeedsConsent/Cancelled → AUTH_REQUIRED, Failed → its problem)
 * → API call; on HTTP 401 `clearToken` + authorize + retry once, a second 401 → AUTH_REQUIRED.
 * Error mapping: 403 `storageQuotaExceeded` → NO_SPACE; 403 `rateLimitExceeded`/`userRateLimitExceeded`, 429,
 * 5xx, [java.io.IOException] → TRANSIENT; anything else → FAILED. [delete] ignores 404.
 * [list] keeps only [dev.vmikk.eventtracker.domain.backup.isBackupFileName] names, newest first;
 * [write] uploads with appProperties [DRIVE_PROP_DEVICE] = device name, [DRIVE_PROP_APP_VERSION] = version name.
 */
class GoogleDriveDestination(
    private val authorizer: DriveAuthorizer,
    private val api: DriveApi,
    private val settings: SettingsRepository,
    private val device: DeviceInfo,
) : BackupDestination {
    override suspend fun list(): List<BackupFile> = withDrive { token -> api.listAppDataFiles(token) }
        .filter { isBackupFileName(it.name) }
        .sortedWith(compareByDescending<DriveFile> { it.modifiedTime }.thenByDescending { it.name })
        .map { it.toBackupFile() }

    override suspend fun write(name: String, bytes: ByteArray): BackupFile = withDrive { token ->
        api.upload(
            token,
            name,
            BACKUP_FILE_MIME,
            bytes,
            mapOf(DRIVE_PROP_DEVICE to device.deviceName, DRIVE_PROP_APP_VERSION to device.appVersion),
        )
    }.toBackupFile()

    override suspend fun read(file: BackupFile): ByteArray = withDrive { token -> api.download(token, file.id) }

    override suspend fun delete(file: BackupFile) {
        try {
            withDrive { token -> api.delete(token, file.id) }
        } catch (e: DestinationException) {
            val cause = e.cause
            if (!(cause is DriveApiException && cause.status == 404)) throw e
        }
    }

    private suspend fun <T> withDrive(block: suspend (token: String) -> T): T {
        val account = settings.settings.first().driveAccount
            ?: throw DestinationException(DestinationProblem.AUTH_REQUIRED)
        val token = when (val a = authorizer.authorize(account)) {
            is DriveAuthorization.Granted -> a.accessToken
            else -> throw DestinationException(authProblem(a))
        }
        return callDrive(authorizer, account, token, block)
    }

    private fun DriveFile.toBackupFile() = BackupFile(
        id = id,
        name = name,
        sizeBytes = sizeBytes,
        modifiedAt = modifiedTime,
        deviceName = appProperties[DRIVE_PROP_DEVICE],
    )

    class Factory @Inject constructor(
        private val authorizer: DriveAuthorizer,
        private val api: DriveApi,
        private val settings: SettingsRepository,
        private val device: DeviceInfo,
    ) {
        fun create(): BackupDestination = GoogleDriveDestination(authorizer, api, settings, device)
    }
}

/** What a Drive upload records about this device/app (interface for tests). */
interface DeviceInfo {
    /** e.g. "Google Pixel 9". */
    val deviceName: String
    val appVersion: String
}
