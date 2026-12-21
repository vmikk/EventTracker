package dev.vmikk.eventtracker.data.drive

import dev.vmikk.eventtracker.domain.backup.ConsentRequest
import dev.vmikk.eventtracker.domain.backup.DestinationProblem

/** OAuth scope of the hidden per-app Drive folder (non-sensitive scope). */
const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"

/** Result of asking for access to Google Drive. */
sealed interface DriveAuthorization {
    data class Granted(val accessToken: String) : DriveAuthorization

    /** UI needed (account chooser / consent). Silent callers (the worker) treat this as AUTH_REQUIRED. */
    data class NeedsConsent(val request: ConsentRequest) : DriveAuthorization

    /** The user backed out of the consent UI. */
    data object Cancelled : DriveAuthorization

    /** [problem]: NOT_CONFIGURED (no OAuth client / no Play services), TRANSIENT (network), FAILED. */
    data class Failed(val problem: DestinationProblem) : DriveAuthorization
}

/**
 * Google authorization for [DRIVE_APPDATA_SCOPE] (Identity `AuthorizationClient`). Interface so the connector and
 * destination are unit-testable without Play services.
 */
interface DriveAuthorizer {
    /** Silent: returns a token, or [DriveAuthorization.NeedsConsent]. [account] = email to authorize (null = let the user pick). */
    suspend fun authorize(account: String?): DriveAuthorization

    /** Reads the consent activity's result `Intent` ([data]; null → Cancelled). */
    suspend fun fromConsentResult(data: Any?): DriveAuthorization

    /** Drops a cached token that Drive rejected (HTTP 401) so the next [authorize] fetches a fresh one. */
    suspend fun clearToken(token: String)

    /** Revokes the app's grant for [account]. Throws on failure (callers treat it as best effort). */
    suspend fun revoke(account: String)
}
