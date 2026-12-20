package dev.vmikk.eventtracker.data.drive

import dev.vmikk.eventtracker.domain.backup.BACKUP_FILE_MIME
import dev.vmikk.eventtracker.domain.backup.BackupFile
import dev.vmikk.eventtracker.domain.backup.DestinationException
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GoogleDriveDestinationTest {
    private val authorizer = FakeDriveAuthorizer()
    private val api = FakeDriveApi()
    private val settings = FakeSettingsRepository(AppSettings(driveAccount = "me@example.com"))
    private val destination = GoogleDriveDestination(authorizer, api, settings, FakeDeviceInfo())

    private suspend fun problemOf(block: suspend () -> Unit): DestinationProblem {
        try {
            block()
        } catch (e: DestinationException) {
            return e.problem
        }
        fail("expected DestinationException")
        error("unreachable")
    }

    private val file = BackupFile("id1", "eventtracker-2026-01-01-000000.etbk", 1, null)

    @Test
    fun noAccount_authRequired_apiUntouched() = runTest {
        settings.setDriveAccount(null)
        assertEquals(DestinationProblem.AUTH_REQUIRED, problemOf { destination.list() })
        assertTrue(api.tokensUsed.isEmpty())
        assertTrue(authorizer.authorizedAccounts.isEmpty())
    }

    @Test
    fun needsConsent_authRequired() = runTest {
        authorizer.authorizeResult = DriveAuthorization.NeedsConsent(consentRequest())
        assertEquals(DestinationProblem.AUTH_REQUIRED, problemOf { destination.list() })
        assertTrue(api.tokensUsed.isEmpty())
    }

    @Test
    fun authorizerFailure_passesThrough() = runTest {
        authorizer.authorizeResult = DriveAuthorization.Failed(DestinationProblem.NOT_CONFIGURED)
        assertEquals(DestinationProblem.NOT_CONFIGURED, problemOf { destination.list() })
    }

    @Test
    fun unauthorized_clearsTokenAndRetriesWithNewToken() = runTest {
        api.failure = { if (it == "t1") apiError(401) else null }
        destination.list()
        assertEquals(listOf("t1"), authorizer.clearedTokens)
        assertEquals(listOf("t1", "t2"), api.tokensUsed)
        assertEquals(listOf<String?>("me@example.com", "me@example.com"), authorizer.authorizedAccounts)
    }

    @Test
    fun unauthorized_clearTokenFailureIsIgnored() = runTest {
        authorizer.clearTokenError = IllegalStateException("play services")
        api.failure = { if (it == "t1") apiError(401) else null }
        destination.list()
        assertEquals(listOf("t1", "t2"), api.tokensUsed)
    }

    @Test
    fun unauthorizedTwice_authRequired() = runTest {
        api.failure = { apiError(401) }
        assertEquals(DestinationProblem.AUTH_REQUIRED, problemOf { destination.list() })
        assertEquals(listOf("t1"), authorizer.clearedTokens)
    }

    @Test
    fun errorMapping() = runTest {
        val cases = listOf(
            apiError(403, "storageQuotaExceeded") to DestinationProblem.NO_SPACE,
            apiError(403, "rateLimitExceeded") to DestinationProblem.TRANSIENT,
            apiError(403, "userRateLimitExceeded") to DestinationProblem.TRANSIENT,
            apiError(403, "other") to DestinationProblem.FAILED,
            apiError(429) to DestinationProblem.TRANSIENT,
            apiError(503) to DestinationProblem.TRANSIENT,
            networkError() to DestinationProblem.TRANSIENT,
            apiError(400) to DestinationProblem.FAILED,
            apiError(404) to DestinationProblem.FAILED,
        )
        for ((error, expected) in cases) {
            api.failure = { error }
            assertEquals(error.toString(), expected, problemOf { destination.list() })
        }
    }

    @Test
    fun delete_ignores404_butNotOthers() = runTest {
        api.failure = { apiError(404) }
        destination.delete(file)
        api.failure = { apiError(500) }
        assertEquals(DestinationProblem.TRANSIENT, problemOf { destination.delete(file) })
    }

    @Test
    fun delete_callsApi() = runTest {
        destination.delete(file)
        assertEquals(listOf("id1"), api.deleted)
    }

    @Test
    fun read_returnsBytes() = runTest {
        assertEquals(api.downloadBytes.toList(), destination.read(file).toList())
    }

    @Test
    fun list_filtersForeignNamesAndSortsNewestFirst() = runTest {
        fun f(id: String, name: String, t: Long?, device: String? = null) = DriveFile(
            id,
            name,
            10,
            t?.let { Instant.ofEpochSecond(it) },
            device?.let { mapOf(DRIVE_PROP_DEVICE to it) } ?: emptyMap(),
        )
        api.files = listOf(
            f("1", "eventtracker-a.etbk", 100),
            f("2", "notes.txt", 500),
            f("3", "eventtracker-c.etbk", 300, "Pixel"),
            f("4", "eventtracker-b.etbk", 300),
            f("5", "eventtracker-z.zip", 900),
        )
        val result = destination.list()
        assertEquals(listOf("3", "4", "1"), result.map { it.id })
        assertEquals("Pixel", result.first().deviceName)
        assertEquals(Instant.ofEpochSecond(300), result.first().modifiedAt)
    }

    @Test
    fun write_sendsAppPropertiesAndReturnsBackupFile() = runTest {
        val result = destination.write("eventtracker-x.etbk", byteArrayOf(1, 2))
        val (name, mime, props) = api.uploaded!!
        assertEquals("eventtracker-x.etbk", name)
        assertEquals(BACKUP_FILE_MIME, mime)
        assertEquals(mapOf(DRIVE_PROP_DEVICE to "Google Pixel 9", DRIVE_PROP_APP_VERSION to "1.2.3"), props)
        assertEquals(BackupFile("new", name, 2, Instant.EPOCH, "Google Pixel 9"), result)
    }
}
