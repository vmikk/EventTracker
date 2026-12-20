package dev.vmikk.eventtracker.data.drive

import dev.vmikk.eventtracker.domain.backup.BackupDestination
import dev.vmikk.eventtracker.domain.backup.BackupFile
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import javax.inject.Inject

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
    override suspend fun list(): List<BackupFile> = TODO("T4.2")

    override suspend fun write(name: String, bytes: ByteArray): BackupFile = TODO("T4.2")

    override suspend fun read(file: BackupFile): ByteArray = TODO("T4.2")

    override suspend fun delete(file: BackupFile): Unit = TODO("T4.2")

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
