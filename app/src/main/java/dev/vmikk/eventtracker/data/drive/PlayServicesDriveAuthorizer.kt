package dev.vmikk.eventtracker.data.drive

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vmikk.eventtracker.domain.backup.ConsentRequest
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import javax.inject.Inject
import kotlinx.coroutines.tasks.await

/**
 * [DriveAuthorizer] over Google Identity Services. Play services caches tokens and refreshes them; we only clear one
 * that Drive rejected. Misconfiguration (no Android OAuth client for this package + signing SHA-1) is reported by Play
 * services as `DEVELOPER_ERROR`, either from `authorize` or from the consent result.
 */
class PlayServicesDriveAuthorizer @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : DriveAuthorizer {
    private val client get() = Identity.getAuthorizationClient(context)
    private val scopes = listOf(Scope(DRIVE_APPDATA_SCOPE))

    override suspend fun authorize(account: String?): DriveAuthorization {
        if (!playServicesAvailable()) return DriveAuthorization.Failed(DestinationProblem.NOT_CONFIGURED)
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(scopes)
            .apply { if (account != null) setAccount(googleAccount(account)) }
            .build()
        return guarded { client.authorize(request).await().toAuthorization() }
    }

    override suspend fun fromConsentResult(data: Any?): DriveAuthorization {
        val intent = data as? Intent ?: return DriveAuthorization.Cancelled
        return guarded { client.getAuthorizationResultFromIntent(intent).toAuthorization() }
    }

    override suspend fun clearToken(token: String) {
        client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await()
    }

    override suspend fun revoke(account: String) {
        val request = RevokeAccessRequest.builder().setAccount(googleAccount(account)).setScopes(scopes).build()
        client.revokeAccess(request).await()
    }

    private fun AuthorizationResult.toAuthorization(): DriveAuthorization {
        val pending = pendingIntent
        val token = accessToken
        return when {
            hasResolution() && pending != null -> DriveAuthorization.NeedsConsent(ConsentRequest(pending))
            token != null -> DriveAuthorization.Granted(token)
            else -> DriveAuthorization.Failed(DestinationProblem.FAILED)
        }
    }

    private inline fun guarded(block: () -> DriveAuthorization): DriveAuthorization = try {
        block()
    } catch (e: ApiException) {
        when (e.statusCode) {
            CommonStatusCodes.CANCELED -> DriveAuthorization.Cancelled

            CommonStatusCodes.DEVELOPER_ERROR, CommonStatusCodes.API_NOT_CONNECTED ->
                DriveAuthorization.Failed(DestinationProblem.NOT_CONFIGURED)

            CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT, CommonStatusCodes.INTERRUPTED ->
                DriveAuthorization.Failed(DestinationProblem.TRANSIENT)

            else -> DriveAuthorization.Failed(DestinationProblem.FAILED)
        }
    }

    private fun playServicesAvailable(): Boolean =
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

    private fun googleAccount(email: String) = Account(email, GOOGLE_ACCOUNT_TYPE)

    private companion object {
        const val GOOGLE_ACCOUNT_TYPE = "com.google"
    }
}
