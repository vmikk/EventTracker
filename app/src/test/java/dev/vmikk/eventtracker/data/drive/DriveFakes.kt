package dev.vmikk.eventtracker.data.drive

import dev.vmikk.eventtracker.domain.backup.ConsentRequest
import java.io.IOException
import java.time.Instant

class FakeDeviceInfo(
    override val deviceName: String = "Google Pixel 9",
    override val appVersion: String = "1.2.3",
) : DeviceInfo

class FakeDriveAuthorizer : DriveAuthorizer {
    private var issued = 0
    var authorizeResult: DriveAuthorization? = null
    var consentResult: DriveAuthorization = DriveAuthorization.Cancelled
    val authorizedAccounts = mutableListOf<String?>()
    val clearedTokens = mutableListOf<String>()
    val revoked = mutableListOf<String>()
    var revokeError: Exception? = null
    var consentData: Any? = "unset"
    var clearTokenError: Exception? = null

    override suspend fun authorize(account: String?): DriveAuthorization {
        authorizedAccounts += account
        return authorizeResult ?: DriveAuthorization.Granted("t${++issued}")
    }

    override suspend fun fromConsentResult(data: Any?): DriveAuthorization {
        consentData = data
        return consentResult
    }

    override suspend fun clearToken(token: String) {
        clearTokenError?.let { throw it }
        clearedTokens += token
    }

    override suspend fun revoke(account: String) {
        revokeError?.let { throw it }
        revoked += account
    }
}

class FakeDriveApi : DriveApi {
    var files: List<DriveFile> = emptyList()
    var failure: ((token: String) -> Throwable?) = { null }
    var email: String? = "me@example.com"
    val tokensUsed = mutableListOf<String>()
    var uploaded: Triple<String, String, Map<String, String>>? = null
    val deleted = mutableListOf<String>()
    var downloadBytes = byteArrayOf(1, 2, 3)

    private fun enter(token: String) {
        tokensUsed += token
        failure(token)?.let { throw it }
    }

    override suspend fun listAppDataFiles(token: String): List<DriveFile> {
        enter(token)
        return files
    }

    override suspend fun upload(
        token: String,
        name: String,
        mimeType: String,
        bytes: ByteArray,
        appProperties: Map<String, String>,
    ): DriveFile {
        enter(token)
        uploaded = Triple(name, mimeType, appProperties)
        return DriveFile("new", name, bytes.size.toLong(), Instant.EPOCH, appProperties)
    }

    override suspend fun download(token: String, fileId: String): ByteArray {
        enter(token)
        return downloadBytes
    }

    override suspend fun delete(token: String, fileId: String) {
        enter(token)
        deleted += fileId
    }

    override suspend fun about(token: String): DriveAbout {
        enter(token)
        return DriveAbout(email)
    }
}

fun consentRequest() = ConsentRequest(Any())

fun apiError(status: Int, reason: String? = null) = DriveApiException(status, reason)

fun networkError() = IOException("offline")
