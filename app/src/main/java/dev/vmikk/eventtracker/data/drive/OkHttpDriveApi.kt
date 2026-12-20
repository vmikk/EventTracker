package dev.vmikk.eventtracker.data.drive

import dev.vmikk.eventtracker.di.IoDispatcher
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** [DriveApi] over OkHttp. [baseUrl] is `https://www.googleapis.com/` in the app, a MockWebServer URL in tests. */
class OkHttpDriveApi(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
    private val io: CoroutineDispatcher,
) : DriveApi {
    @Inject
    constructor(client: OkHttpClient, @IoDispatcher io: CoroutineDispatcher) : this(client, GOOGLE_APIS, io)

    override suspend fun listAppDataFiles(token: String): List<DriveFile> {
        val result = mutableListOf<DriveFile>()
        var pageToken: String? = null
        do {
            val url = filesUrl().newBuilder()
                .addQueryParameter("spaces", "appDataFolder")
                .addQueryParameter("fields", "nextPageToken,files(id,name,size,modifiedTime,appProperties)")
                .addQueryParameter("pageSize", "1000")
                .addQueryParameter("orderBy", "modifiedTime desc")
                .apply { pageToken?.let { addQueryParameter("pageToken", it) } }
                .build()
            val page = executeText(Request.Builder().url(url).get(), token).parse<FileListDto>()
            result += page.files.map { it.toDriveFile() }
            pageToken = page.nextPageToken
        } while (pageToken != null)
        return result
    }

    override suspend fun upload(
        token: String,
        name: String,
        mimeType: String,
        bytes: ByteArray,
        appProperties: Map<String, String>,
    ): DriveFile {
        val metadata = driveJson.encodeToString(UploadMetadataDto(name, listOf(APP_DATA_FOLDER), appProperties))
        val body = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadata.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .addPart(bytes.toRequestBody(mimeType.toMediaType()))
            .build()
        val url = baseUrl.newBuilder()
            .addPathSegments("upload/drive/v3/files")
            .addQueryParameter("uploadType", "multipart")
            .addQueryParameter("fields", FILE_FIELDS)
            .build()
        return executeText(Request.Builder().url(url).post(body), token).parse<FileDto>().toDriveFile()
    }

    override suspend fun download(token: String, fileId: String): ByteArray {
        val url = filesUrl().newBuilder().addPathSegment(fileId).addQueryParameter("alt", "media").build()
        return execute(Request.Builder().url(url).get(), token) { it.bytes() }
    }

    override suspend fun delete(token: String, fileId: String) {
        val url = filesUrl().newBuilder().addPathSegment(fileId).build()
        execute(Request.Builder().url(url).delete(), token) { }
    }

    override suspend fun about(token: String): DriveAbout {
        val url = baseUrl.newBuilder()
            .addPathSegments("drive/v3/about")
            .addQueryParameter("fields", "user(emailAddress)")
            .build()
        val dto = executeText(Request.Builder().url(url).get(), token).parse<AboutDto>()
        return DriveAbout(dto.user?.emailAddress)
    }

    private fun filesUrl(): HttpUrl = baseUrl.newBuilder().addPathSegments("drive/v3/files").build()

    private suspend fun executeText(builder: Request.Builder, token: String): String =
        execute(builder, token) { it.string() }

    /** Runs the request on [io]; non-2xx -> [DriveApiException]; the response body is always closed. */
    private suspend fun <T> execute(builder: Request.Builder, token: String, read: (okhttp3.ResponseBody) -> T): T =
        withContext(io) {
            val call = client.newCall(builder.header("Authorization", "Bearer $token").build())
            suspendCancellableCoroutine { continuation ->
                // Cancelling the coroutine aborts the blocking execute() below from the cancelling thread.
                continuation.invokeOnCancellation { call.cancel() }
                val outcome = runCatching {
                    call.execute().use { response ->
                        if (!response.isSuccessful) {
                            val text = try {
                                response.body.string()
                            } catch (_: IOException) {
                                ""
                            }
                            throw DriveApiException(response.code, parseErrorReason(text))
                        }
                        read(response.body)
                    }
                }
                continuation.resumeWith(outcome)
            }
        }

    private inline fun <reified T> String.parse(): T = try {
        driveJson.decodeFromString<T>(this)
    } catch (e: SerializationException) {
        throw IOException("Malformed Drive response", e)
    }

    companion object {
        val GOOGLE_APIS: HttpUrl = "https://www.googleapis.com/".toHttpUrl()
        private const val APP_DATA_FOLDER = "appDataFolder"
        private const val FILE_FIELDS = "id,name,size,modifiedTime,appProperties"
    }
}
