package dev.vmikk.eventtracker.domain.backup

/**
 * Opaque handle to the platform consent / account-chooser UI that Google authorization asks the app to show.
 * On Android [platformHandle] is a `PendingIntent`; the screen launches its `intentSender`
 * (`ActivityResultContracts.StartIntentSenderForResult`) and hands the result `Intent` back to
 * [DriveConnector.finishConnect]. Kept opaque so the domain and ViewModels stay free of Android types.
 */
class ConsentRequest(val platformHandle: Any)

/** Outcome of connecting (or re-connecting) Google Drive. */
sealed interface DriveConnectResult {
    /** Authorized; [account] (email) is stored in settings and used for all later silent authorizations. */
    data class Connected(val account: String) : DriveConnectResult

    /** The user must pick an account / consent: launch [request], then call [DriveConnector.finishConnect]. */
    data class NeedsConsent(val request: ConsentRequest) : DriveConnectResult

    /** The user backed out of the consent UI (or it returned no data). Nothing changed. */
    data object Cancelled : DriveConnectResult

    /** Connecting failed; [problem] is NOT_CONFIGURED, TRANSIENT or FAILED. */
    data class Failed(val problem: DestinationProblem) : DriveConnectResult
}

/**
 * Google Drive (appDataFolder, scope `drive.appdata`) as a backup destination.
 *
 * Connecting = Identity `AuthorizationClient.authorize` → (consent UI if needed) → access token →
 * Drive `about.get` to learn the account email → `settings.driveAccount = email`. "Connected" means an account is
 * stored; it does not guarantee the grant is still valid (the user can revoke it in their Google account at any time,
 * which surfaces as [DestinationProblem.AUTH_REQUIRED] on the next operation).
 */
interface DriveConnector {
    /** Starts connecting. Never shows UI itself. Interactive callers only (the worker never connects). */
    suspend fun connect(): DriveConnectResult

    /**
     * Completes [connect] after the consent UI returned. [consentResult] is the result `Intent` (null when the
     * activity result carried no data, e.g. the user pressed back → [DriveConnectResult.Cancelled]).
     */
    suspend fun finishConnect(consentResult: Any?): DriveConnectResult

    /**
     * Revokes the app's Drive access for the stored account (best effort: offline → only forgotten locally) and
     * clears `settings.driveAccount` / `lastDriveBackupAt`. Backup files already in Drive are NOT deleted (they are
     * removed by Google only if the user removes the app's access from their Google account).
     */
    suspend fun disconnect()

    /**
     * The Drive destination for the stored account. Operations authorize silently each time (tokens are cached by
     * Play services), retry once with a fresh token on HTTP 401, and throw [DestinationException]:
     * AUTH_REQUIRED (no account stored or consent needed again), NOT_CONFIGURED, NO_SPACE, TRANSIENT, FAILED.
     * Uploaded files carry the device model, read back into [BackupFile.deviceName].
     */
    fun destination(): BackupDestination
}
