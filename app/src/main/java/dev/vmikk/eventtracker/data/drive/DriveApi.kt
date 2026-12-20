package dev.vmikk.eventtracker.data.drive

import java.io.IOException
import java.time.Instant

/** A file in the app's Drive appDataFolder (subset of the Drive v3 `File` resource). */
data class DriveFile(
    val id: String,
    val name: String,
    val sizeBytes: Long?,
    val modifiedTime: Instant?,
    val appProperties: Map<String, String> = emptyMap(),
)

/** From Drive v3 `about.get?fields=user(emailAddress)`. */
data class DriveAbout(val email: String?)

/**
 * Non-2xx Drive response. [status] is the HTTP status; [reason] is `error.errors[0].reason` from the JSON error body
 * when present (e.g. `storageQuotaExceeded`, `rateLimitExceeded`, `userRateLimitExceeded`, `authError`).
 * Network failures are plain [IOException]s, not this class.
 */
class DriveApiException(val status: Int, val reason: String?, message: String? = null) :
    IOException(message ?: "Drive HTTP $status${reason?.let { " ($it)" }.orEmpty()}")

/**
 * Minimal Google Drive REST v3 client for the appDataFolder space. Every call takes an OAuth access token
 * (`Authorization: Bearer <token>`); token handling and retries live in the caller (`GoogleDriveDestination`).
 * Suspending; does its I/O off the main thread. Throws [DriveApiException] / [IOException].
 */
interface DriveApi {
    /**
     * `GET drive/v3/files?spaces=appDataFolder&fields=nextPageToken,files(id,name,size,modifiedTime,appProperties)
     * &pageSize=1000&orderBy=modifiedTime desc`, following `nextPageToken` until all pages are read.
     */
    suspend fun listAppDataFiles(token: String): List<DriveFile>

    /**
     * `POST upload/drive/v3/files?uploadType=multipart&fields=id,name,size,modifiedTime,appProperties`, body
     * `multipart/related`: part 1 JSON metadata `{"name", "parents":["appDataFolder"], "appProperties"}`, part 2 the
     * bytes with [mimeType].
     */
    suspend fun upload(
        token: String,
        name: String,
        mimeType: String,
        bytes: ByteArray,
        appProperties: Map<String, String>,
    ): DriveFile

    /** `GET drive/v3/files/{id}?alt=media`. */
    suspend fun download(token: String, fileId: String): ByteArray

    /** `DELETE drive/v3/files/{id}` (204). A 404 is reported as [DriveApiException] like any other status. */
    suspend fun delete(token: String, fileId: String)

    /** `GET drive/v3/about?fields=user(emailAddress)`. */
    suspend fun about(token: String): DriveAbout
}

/** `appProperties` key holding the model of the device that uploaded a backup. */
const val DRIVE_PROP_DEVICE = "device"

/** `appProperties` key holding the app version that uploaded a backup. */
const val DRIVE_PROP_APP_VERSION = "appVersion"
