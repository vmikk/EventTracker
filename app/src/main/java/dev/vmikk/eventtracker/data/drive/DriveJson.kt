package dev.vmikk.eventtracker.data.drive

import java.time.DateTimeException
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val driveJson = Json { ignoreUnknownKeys = true }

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

@Serializable
internal data class FileListDto(val nextPageToken: String? = null, val files: List<FileDto> = emptyList())

@Serializable
internal data class AboutDto(val user: UserDto? = null)

@Serializable
internal data class UserDto(val emailAddress: String? = null)

@Serializable
internal data class ErrorEnvelopeDto(val error: ErrorDto? = null)

@Serializable
internal data class ErrorDto(val errors: List<ErrorItemDto> = emptyList())

@Serializable
internal data class ErrorItemDto(val reason: String? = null)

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
