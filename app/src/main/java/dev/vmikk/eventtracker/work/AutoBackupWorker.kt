package dev.vmikk.eventtracker.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.vmikk.eventtracker.domain.backup.BackupNotifier
import dev.vmikk.eventtracker.domain.backup.BackupRunner
import dev.vmikk.eventtracker.domain.backup.BackupTrigger

/**
 * Scheduled backup: `runner.run(SCHEDULED)`.
 * - any issue → `notifier.showActionNeeded(first issue)`; no issue → `notifier.clear()`.
 * - [androidx.work.ListenableWorker.Result.retry] when the result is [dev.vmikk.eventtracker.domain.backup.BackupRunResult.retryable]
 *   and `runAttemptCount < MAX_ATTEMPTS - 1`; otherwise success (failures are recorded in settings, not in WorkManager).
 */
@HiltWorker
class AutoBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val runner: BackupRunner,
    private val notifier: BackupNotifier,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val result = runner.run(BackupTrigger.SCHEDULED)
        val issue = result.issues.firstOrNull()
        if (issue != null) notifier.showActionNeeded(issue) else notifier.clear()
        return if (result.retryable && runAttemptCount < MAX_ATTEMPTS - 1) Result.retry() else Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "auto-backup"
        const val MAX_ATTEMPTS = 3
    }
}
