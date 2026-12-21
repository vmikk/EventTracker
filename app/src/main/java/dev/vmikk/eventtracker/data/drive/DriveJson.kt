package dev.vmikk.eventtracker.data.drive

import java.time.DateTimeException
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** JSON parser for Drive REST responses; unknown fields are ignored. */
internal val driveJson = Json { ignoreUnknownKeys = true }

/** Subset of a Drive file resource. */
@Serializable
internal data class FileDto(
    val id: String,
    val name: String = "",
    val size: String? = null,
    val modifiedTime: String? = null,
    val appProperties: Map<String, String> = emptyMap(),
) {
    fun toDriveFile() = DriveFile(
        id = id,
        name = name,
        sizeBytes = size?.toLongOrNull(),
        modifiedTime = modifiedTime?.let { runCatching { Instant.parse(it) }.getOrNull() },
        appProperties = appProperties,
    )
}

/** One page of a Drive file listing. */
@Serializable
internal data class FileListDto(val nextPageToken: String? = null, val files: List<FileDto> = emptyList())

/** Response of the Drive `about` endpoint. */
@Serializable
internal data class AboutDto(val user: UserDto? = null)

/** The signed-in user in a Drive `about` response. */
@Serializable
internal data class UserDto(val emailAddress: String? = null)

/** Top-level error body returned by the Drive API. */
@Serializable
internal data class ErrorEnvelopeDto(val error: ErrorDto? = null)

/** Error details inside a Drive error body. */
@Serializable
internal data class ErrorDto(val errors: List<ErrorItemDto> = emptyList())

/** One reported reason inside a Drive error. */
@Serializable
internal data class ErrorItemDto(val reason: String? = null)

/** Metadata sent along with a Drive upload. */
@Serializable
internal data class UploadMetadataDto(
    val name: String,
    val parents: List<String>,
    val appProperties: Map<String, String>,
)

/** `error.errors[0].reason`, or null when the body is absent / not a Drive error document. */
internal fun parseErrorReason(body: String): String? = try {
    driveJson.decodeFromString<ErrorEnvelopeDto>(body).error?.errors?.firstOrNull()?.reason
} catch (_: kotlinx.serialization.SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}
