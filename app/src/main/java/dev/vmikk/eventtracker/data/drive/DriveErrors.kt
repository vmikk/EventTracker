package dev.vmikk.eventtracker.data.drive

import dev.vmikk.eventtracker.domain.backup.DestinationException
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import java.io.IOException
import kotlinx.coroutines.CancellationException

private val TRANSIENT_REASONS = setOf("rateLimitExceeded", "userRateLimitExceeded")

/** Maps a non-401 Drive HTTP failure to a [DestinationProblem]. */
internal fun DriveApiException.toProblem(): DestinationProblem = when {
    status == 403 && reason == "storageQuotaExceeded" -> DestinationProblem.NO_SPACE
    status == 403 && reason in TRANSIENT_REASONS -> DestinationProblem.TRANSIENT
    status == 429 || status in 500..599 -> DestinationProblem.TRANSIENT
    else -> DestinationProblem.FAILED
}

/** Maps a [DriveAuthorization] that is not granted to the backup problem it represents. */
internal fun authProblem(authorization: DriveAuthorization): DestinationProblem = when (authorization) {
    is DriveAuthorization.Granted -> error("Granted is not a problem")
    is DriveAuthorization.NeedsConsent, DriveAuthorization.Cancelled -> DestinationProblem.AUTH_REQUIRED
    is DriveAuthorization.Failed -> authorization.problem
}

/**
 * Runs [block] with [firstToken]; on HTTP 401 drops that token, authorizes [account] again and retries once.
 * A second 401 is AUTH_REQUIRED. Only [DestinationException] (never raw [DriveApiException] / [IOException])
 * escapes; cancellation passes through.
 */
internal suspend fun <T> callDrive(
    authorizer: DriveAuthorizer,
    account: String?,
    firstToken: String,
    block: suspend (token: String) -> T,
): T {
    try {
        return attempt(firstToken, block)
    } catch (e: UnauthorizedException) {
        // Best effort: if the cached token cannot be dropped, authorize() below may return it again and the retry
        // then ends in AUTH_REQUIRED, which is still the right outcome.
        try {
            authorizer.clearToken(firstToken)
        } catch (c: CancellationException) {
            throw c
        } catch (_: Exception) {
        }
    }
    val second = when (val a = authorizer.authorize(account)) {
        is DriveAuthorization.Granted -> a.accessToken
        else -> throw DestinationException(authProblem(a))
    }
    try {
        return attempt(second, block)
    } catch (e: UnauthorizedException) {
        throw DestinationException(DestinationProblem.AUTH_REQUIRED, cause = e.cause)
    }
}

private class UnauthorizedException(cause: Throwable) : Exception(cause)

private suspend fun <T> attempt(token: String, block: suspend (String) -> T): T = try {
    block(token)
} catch (e: CancellationException) {
    throw e
} catch (e: DriveApiException) {
    if (e.status == 401) throw UnauthorizedException(e)
    throw DestinationException(e.toProblem(), cause = e)
} catch (e: IOException) {
    throw DestinationException(DestinationProblem.TRANSIENT, cause = e)
}
