package dev.vmikk.eventtracker.data.drive

import dev.vmikk.eventtracker.di.IoDispatcher
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

/** [DriveApi] over OkHttp. [baseUrl] is `https://www.googleapis.com/` in the app, a MockWebServer URL in tests. */
class OkHttpDriveApi(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
    private val io: CoroutineDispatcher,
) : DriveApi {
    @Inject
    constructor(client: OkHttpClient, @IoDispatcher io: CoroutineDispatcher) : this(client, GOOGLE_APIS, io)

    override suspend fun listAppDataFiles(token: String): List<DriveFile> = TODO("T4.2")

    override suspend fun upload(
        token: String,
        name: String,
        mimeType: String,
        bytes: ByteArray,
        appProperties: Map<String, String>,
    ): DriveFile = TODO("T4.2")

    override suspend fun download(token: String, fileId: String): ByteArray = TODO("T4.2")

    override suspend fun delete(token: String, fileId: String): Unit = TODO("T4.2")

    override suspend fun about(token: String): DriveAbout = TODO("T4.2")

    companion object {
        val GOOGLE_APIS: HttpUrl = "https://www.googleapis.com/".toHttpUrl()
    }
}
