package dev.vmikk.eventtracker.data.backup

import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.backup.BackupService
import dev.vmikk.eventtracker.domain.backup.BackupTarget
import dev.vmikk.eventtracker.domain.backup.BackupTrigger
import dev.vmikk.eventtracker.domain.backup.DestinationException
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import dev.vmikk.eventtracker.domain.backup.PassphraseStore
import dev.vmikk.eventtracker.domain.backup.RetentionPolicy
import dev.vmikk.eventtracker.domain.backup.TargetOutcome
import dev.vmikk.eventtracker.domain.backup.backupFileName
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.testing.CallLog
import dev.vmikk.eventtracker.testing.FakeBackupDestination
import dev.vmikk.eventtracker.testing.FakeBackupService
import dev.vmikk.eventtracker.testing.FakeDriveConnector
import dev.vmikk.eventtracker.testing.FakeFolderDestinationFactory
import dev.vmikk.eventtracker.testing.FakePassphraseStore
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import dev.vmikk.eventtracker.testing.fixedClock
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultBackupRunnerTest {
    private val log = CallLog()
    private val clock = fixedClock()
    private val now = Instant.now(clock)
    private val service = FakeBackupService(log)
    private val passphrases = FakePassphraseStore()
    private val settings = FakeSettingsRepository(AppSettings(backupFolderUri = "tree://f", driveAccount = "me@x.com"))
    private val drive = FakeDriveConnector(settings, FakeBackupDestination(log, "drive"))
    private val folderDestination = FakeBackupDestination(log, "folder")
    private val folderFactory = FakeFolderDestinationFactory(folderDestination)

    private fun runner(backup: BackupService = service, store: PassphraseStore = passphrases) =
        DefaultBackupRunner(backup, store, settings, drive, folderFactory, clock)

    private suspend fun current() = settings.settings.first()

    @Test
    fun `no targets does nothing and builds no backup`() = runTest {
        settings.setDriveAccount(null)
        settings.setBackupFolderUri(null)
        settings.setBackupIssue(BackupIssue.FOLDER_UNAVAILABLE)
        val result = runner().run(BackupTrigger.MANUAL)
        assertTrue(result.noTargets)
        assertTrue(service.createdWith.isEmpty())
        assertEquals(BackupIssue.FOLDER_UNAVAILABLE, current().backupIssue)
        assertNull(current().lastBackupSuccessAt)
    }

    @Test
    fun `stored passphrase is used for the backup`() = runTest {
        passphrases.set("secret-pass".toCharArray())
        runner().run(BackupTrigger.MANUAL)
        assertEquals(listOf<String?>("secret-pass"), service.createdWith)
    }

    @Test
    fun `no passphrase builds an unencrypted backup`() = runTest {
        runner().run(BackupTrigger.MANUAL)
        assertEquals(listOf<String?>(null), service.createdWith)
    }

    @Test
    fun `unreadable passphrase reports an issue and writes nothing`() = runTest {
        val broken = object : PassphraseStore {
            override val hasPassphrase = MutableStateFlow(true)
            override suspend fun get(): CharArray? = null
            override suspend fun set(passphrase: CharArray) = Unit
            override suspend fun clear() = Unit
        }
        val result = runner(store = broken).run(BackupTrigger.SCHEDULED)
        assertEquals(BackupIssue.PASSPHRASE_UNAVAILABLE, result.issue)
        assertTrue(result.outcomes.isEmpty())
        assertTrue(service.createdWith.isEmpty())
        assertTrue(log.entries.isEmpty())
        assertEquals(BackupIssue.PASSPHRASE_UNAVAILABLE, current().backupIssue)
    }

    @Test
    fun `both targets written sets timestamps and clears the issue`() = runTest {
        settings.setBackupIssue(BackupIssue.DRIVE_NO_SPACE)
        val result = runner().run(BackupTrigger.MANUAL)
        val name = backupFileName(now, clock.zone)
        assertTrue(result.allWritten)
        assertEquals(now, result.at)
        assertEquals(listOf("drive-write:$name", "folder-write:$name"), log.entries)
        assertEquals(now.toEpochMilli(), current().lastDriveBackupAt)
        assertEquals(now.toEpochMilli(), current().lastBackupSuccessAt)
        assertNull(current().backupIssue)
        assertEquals(1, service.createdWith.size)
    }

    @Test
    fun `drive auth required does not stop the folder`() = runTest {
        drive.destination.writeFailure = DestinationException(DestinationProblem.AUTH_REQUIRED)
        val result = runner().run(BackupTrigger.SCHEDULED)
        assertTrue(result.outcomes.getValue(BackupTarget.FOLDER) is TargetOutcome.Written)
        assertEquals(
            TargetOutcome.ActionNeeded(BackupIssue.DRIVE_AUTH_REQUIRED),
            result.outcomes.getValue(BackupTarget.DRIVE),
        )
        assertEquals(BackupIssue.DRIVE_AUTH_REQUIRED, current().backupIssue)
        assertEquals(now.toEpochMilli(), current().lastBackupSuccessAt)
        assertNull(current().lastDriveBackupAt)
    }

    @Test
    fun `transient failure is Failed and retryable`() = runTest {
        drive.destination.writeFailure = DestinationException(DestinationProblem.TRANSIENT)
        val result = runner().run(BackupTrigger.SCHEDULED)
        assertEquals(TargetOutcome.Failed(DestinationProblem.TRANSIENT), result.outcomes.getValue(BackupTarget.DRIVE))
        assertTrue(result.retryable)
        assertNull(current().backupIssue)
    }

    @Test
    fun `problems map to issues`() = runTest {
        val cases = mapOf(
            DestinationProblem.NOT_CONFIGURED to BackupIssue.DRIVE_NOT_CONFIGURED,
            DestinationProblem.NO_SPACE to BackupIssue.DRIVE_NO_SPACE,
        )
        for ((problem, issue) in cases) {
            drive.destination.writeFailure = DestinationException(problem)
            val result = runner().run(BackupTrigger.MANUAL)
            assertEquals(TargetOutcome.ActionNeeded(issue), result.outcomes.getValue(BackupTarget.DRIVE))
        }
    }

    @Test
    fun `access lost on the folder means folder unavailable`() = runTest {
        folderDestination.writeFailure = DestinationException(DestinationProblem.ACCESS_LOST)
        val result = runner().run(BackupTrigger.MANUAL)
        assertEquals(
            TargetOutcome.ActionNeeded(BackupIssue.FOLDER_UNAVAILABLE),
            result.outcomes.getValue(BackupTarget.FOLDER),
        )
        assertEquals(BackupIssue.FOLDER_UNAVAILABLE, current().backupIssue)
        assertNull(current().lastBackupSuccessAt)
        assertEquals(now.toEpochMilli(), current().lastDriveBackupAt)
    }

    @Test
    fun `unexpected IOException is Failed FAILED`() = runTest {
        folderDestination.writeFailure = IOException("boom")
        val result = runner().run(BackupTrigger.MANUAL)
        assertEquals(TargetOutcome.Failed(DestinationProblem.FAILED), result.outcomes.getValue(BackupTarget.FOLDER))
        assertTrue(!result.retryable)
    }

    private fun seed(destination: FakeBackupDestination, count: Int) {
        // Daily files 2026-11-01 .. (count) in a month far from now so only the daily rule matters for recent ones.
        repeat(count) {
            destination.add(
                backupFileName(Instant.parse("2026-12-01T09:00:00Z").plusSeconds(it * 86_400L), clock.zone),
                "x",
                Instant.parse("2026-12-01T09:00:00Z").plusSeconds(it * 86_400L),
            )
        }
    }

    @Test
    fun `retention deletes the right files and ignores delete failures`() = runTest {
        settings.setDriveAccount(null)
        seed(folderDestination, 12) // 12-01 .. 12-12; the new file is 12-17 -> 13 dates, 10 kept
        val result = runner().run(BackupTrigger.MANUAL)
        val written = result.outcomes.getValue(BackupTarget.FOLDER) as TargetOutcome.Written
        assertEquals(3, written.prunedFiles)
        assertEquals(
            listOf("12-01", "12-02", "12-03"),
            folderDestination.deleted.map { it.name.substring(18, 23) },
        )

        seed(folderDestination, 0)
        folderDestination.deleteFailure = IOException("nope")
        val second = runner().run(BackupTrigger.MANUAL).outcomes.getValue(BackupTarget.FOLDER)
        assertTrue(second is TargetOutcome.Written)
        assertEquals(0, (second as TargetOutcome.Written).prunedFiles)
    }

    @Test
    fun `custom retention policy is honoured`() = runTest {
        settings.setDriveAccount(null)
        seed(folderDestination, 4)
        val runner = runner().also { it.retention = RetentionPolicy(keepDays = 2, keepMonths = 0) }
        val written = runner.run(BackupTrigger.MANUAL).outcomes.getValue(BackupTarget.FOLDER) as TargetOutcome.Written
        assertEquals(3, written.prunedFiles) // keeps the 2 newest dates (today and 12-04)
    }

    @Test
    fun `list failure after a successful write is still Written`() = runTest {
        folderDestination.listFailure = IOException("list")
        val result = runner().run(BackupTrigger.MANUAL)
        val written = result.outcomes.getValue(BackupTarget.FOLDER) as TargetOutcome.Written
        assertEquals(0, written.prunedFiles)
        assertTrue(result.allWritten)
    }

    @Test
    fun `createBackup failure fails every target`() = runTest {
        service.createFailure = IllegalStateException("no")
        val result = runner().run(BackupTrigger.MANUAL)
        assertEquals(
            mapOf(
                BackupTarget.DRIVE to TargetOutcome.Failed(DestinationProblem.FAILED),
                BackupTarget.FOLDER to TargetOutcome.Failed(DestinationProblem.FAILED),
            ),
            result.outcomes,
        )
        assertTrue(log.entries.isEmpty())
    }

    @Test
    fun `concurrent runs are serialized`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val slow = object : BackupService by service {
            override suspend fun createBackup(passphrase: CharArray?): ByteArray {
                log.add("create:start")
                gate.await()
                log.add("create:end")
                return ByteArray(1)
            }
        }
        val runner = runner(backup = slow)
        val first = async { runner.run(BackupTrigger.SCHEDULED) }
        val second = async { runner.run(BackupTrigger.MANUAL) }
        testScheduler.runCurrent()
        assertEquals(listOf("create:start"), log.entries)
        gate.complete(Unit)
        first.await()
        second.await()
        val starts = log.entries.indices.filter { log.entries[it] == "create:start" }
        val ends = log.entries.indices.filter { log.entries[it] == "create:end" }
        assertEquals(2, starts.size)
        assertTrue(ends[0] < starts[1])
    }
}
