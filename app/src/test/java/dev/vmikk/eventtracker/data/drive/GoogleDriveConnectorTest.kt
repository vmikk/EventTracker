package dev.vmikk.eventtracker.data.drive

import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import dev.vmikk.eventtracker.domain.backup.DriveConnectResult
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleDriveConnectorTest {
    private val authorizer = FakeDriveAuthorizer()
    private val api = FakeDriveApi()
    private val settings = FakeSettingsRepository()
    private val connector = GoogleDriveConnector(
        authorizer,
        api,
        settings,
        GoogleDriveDestination.Factory(authorizer, api, settings, FakeDeviceInfo()),
    )

    @Test
    fun firstConnect_usesNullAccount_storesEmail() = runTest {
        val result = connector.connect()
        assertEquals(listOf<String?>(null), authorizer.authorizedAccounts)
        assertEquals(DriveConnectResult.Connected("me@example.com"), result)
        assertEquals("me@example.com", settings.settings.value.driveAccount)
        assertEquals(listOf("t1"), api.tokensUsed)
    }

    @Test
    fun reconnect_usesStoredAccount() = runTest {
        settings.setDriveAccount("old@example.com")
        connector.connect()
        assertEquals(listOf<String?>("old@example.com"), authorizer.authorizedAccounts)
    }

    @Test
    fun blankEmail_failsAndStoresNothing() = runTest {
        api.email = " "
        assertEquals(DriveConnectResult.Failed(DestinationProblem.FAILED), connector.connect())
        assertNull(settings.settings.value.driveAccount)
        api.email = null
        assertEquals(DriveConnectResult.Failed(DestinationProblem.FAILED), connector.connect())
        assertNull(settings.settings.value.driveAccount)
    }

    @Test
    fun authorizationOutcomes_areMapped() = runTest {
        val request = consentRequest()
        authorizer.authorizeResult = DriveAuthorization.NeedsConsent(request)
        assertSame(request, (connector.connect() as DriveConnectResult.NeedsConsent).request)
        authorizer.authorizeResult = DriveAuthorization.Cancelled
        assertEquals(DriveConnectResult.Cancelled, connector.connect())
        authorizer.authorizeResult = DriveAuthorization.Failed(DestinationProblem.NOT_CONFIGURED)
        assertEquals(DriveConnectResult.Failed(DestinationProblem.NOT_CONFIGURED), connector.connect())
        assertTrue(api.tokensUsed.isEmpty())
    }

    @Test
    fun aboutErrors_areMapped() = runTest {
        api.failure = { networkError() }
        assertEquals(DriveConnectResult.Failed(DestinationProblem.TRANSIENT), connector.connect())
        api.failure = { apiError(403) }
        assertEquals(DriveConnectResult.Failed(DestinationProblem.FAILED), connector.connect())
        assertNull(settings.settings.value.driveAccount)
    }

    @Test
    fun about401_retriesOnceWithNewToken() = runTest {
        api.failure = { if (it == "t1") apiError(401) else null }
        assertEquals(DriveConnectResult.Connected("me@example.com"), connector.connect())
        assertEquals(listOf("t1"), authorizer.clearedTokens)
        assertEquals(listOf("t1", "t2"), api.tokensUsed)
    }

    @Test
    fun about401Twice_failed() = runTest {
        api.failure = { apiError(401) }
        assertEquals(DriveConnectResult.Failed(DestinationProblem.FAILED), connector.connect())
    }

    @Test
    fun finishConnect_null_isCancelled() = runTest {
        assertEquals(DriveConnectResult.Cancelled, connector.finishConnect(null))
        assertNull(authorizer.consentData)
    }

    @Test
    fun finishConnect_granted_connects() = runTest {
        authorizer.consentResult = DriveAuthorization.Granted("tok")
        assertEquals(DriveConnectResult.Connected("me@example.com"), connector.finishConnect("intent"))
        assertEquals("me@example.com", settings.settings.value.driveAccount)
        assertEquals(listOf("tok"), api.tokensUsed)
    }

    @Test
    fun finishConnect_needsConsentAgain_failed() = runTest {
        authorizer.consentResult = DriveAuthorization.NeedsConsent(consentRequest())
        assertEquals(DriveConnectResult.Failed(DestinationProblem.FAILED), connector.finishConnect("intent"))
    }

    @Test
    fun disconnect_revokesAndClears() = runTest {
        settings.setDriveAccount("me@example.com")
        settings.setLastDriveBackupAt(5)
        connector.disconnect()
        assertEquals(listOf("me@example.com"), authorizer.revoked)
        assertEquals(AppSettings(), settings.settings.value)
    }

    @Test
    fun disconnect_revokeFails_stillCleared() = runTest {
        settings.setDriveAccount("me@example.com")
        settings.setLastDriveBackupAt(5)
        authorizer.revokeError = java.io.IOException("offline")
        connector.disconnect()
        assertNull(settings.settings.value.driveAccount)
        assertNull(settings.settings.value.lastDriveBackupAt)
    }

    @Test
    fun disconnect_withoutAccount_noRevoke() = runTest {
        connector.disconnect()
        assertTrue(authorizer.revoked.isEmpty())
    }
}
