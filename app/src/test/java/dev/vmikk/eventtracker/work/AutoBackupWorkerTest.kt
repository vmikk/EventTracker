package dev.vmikk.eventtracker.work

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.backup.BackupRunResult
import dev.vmikk.eventtracker.domain.backup.BackupTarget
import dev.vmikk.eventtracker.domain.backup.BackupTrigger
import dev.vmikk.eventtracker.domain.backup.DestinationProblem
import dev.vmikk.eventtracker.domain.backup.TargetOutcome
import dev.vmikk.eventtracker.testing.FakeBackupNotifier
import dev.vmikk.eventtracker.testing.FakeBackupRunner
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AutoBackupWorkerTest {
    private val runner = FakeBackupRunner()
    private val notifier = FakeBackupNotifier()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val at = Instant.parse("2026-12-20T10:00:00Z")

    private fun work(attempt: Int = 0): ListenableWorker.Result {
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker = AutoBackupWorker(appContext, workerParameters, runner, notifier)
        }
        val worker = TestListenableWorkerBuilder<AutoBackupWorker>(context)
            .setWorkerFactory(factory)
            .setRunAttemptCount(attempt)
            .build()
        return runBlocking { worker.doWork() }
    }

    private fun failedTransient() = BackupRunResult(
        at,
        mapOf(BackupTarget.DRIVE to TargetOutcome.Failed(DestinationProblem.TRANSIENT)),
    )

    @Test
    fun `success clears the notification`() {
        runner.result = BackupRunResult(at, emptyMap())
        assertEquals(ListenableWorker.Result.success(), work())
        assertEquals(1, notifier.clears)
        assertTrue(notifier.shown.isEmpty())
        assertEquals(listOf(BackupTrigger.SCHEDULED), runner.triggers)
    }

    @Test
    fun `issue shows the first one and succeeds`() {
        runner.result = BackupRunResult(
            at,
            mapOf(BackupTarget.DRIVE to TargetOutcome.ActionNeeded(BackupIssue.DRIVE_AUTH_REQUIRED)),
        )
        assertEquals(ListenableWorker.Result.success(), work())
        assertEquals(listOf(BackupIssue.DRIVE_AUTH_REQUIRED), notifier.shown)
        assertEquals(0, notifier.clears)
    }

    @Test
    fun `retryable result retries until the last attempt`() {
        runner.result = failedTransient()
        assertEquals(ListenableWorker.Result.retry(), work(attempt = 0))
        assertEquals(ListenableWorker.Result.retry(), work(attempt = AutoBackupWorker.MAX_ATTEMPTS - 2))
        assertEquals(ListenableWorker.Result.success(), work(attempt = AutoBackupWorker.MAX_ATTEMPTS - 1))
    }
}
