package dev.vmikk.eventtracker.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vmikk.eventtracker.domain.backup.BackupScheduler
import dev.vmikk.eventtracker.domain.model.BackupFrequency
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Unique periodic work [AutoBackupWorker.UNIQUE_NAME]: DAILY = 24 h, WEEKLY = 7 d, exponential backoff; constraints
 * battery not low (+ CONNECTED network when needsNetwork). `UPDATE` keeps the existing period start, so re-applying
 * the same schedule on every app start does not postpone the next run; disabled → cancelUniqueWork.
 */
class WorkManagerBackupScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : BackupScheduler {
    override fun apply(enabled: Boolean, frequency: BackupFrequency, needsNetwork: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(AutoBackupWorker.UNIQUE_NAME)
            return
        }
        val days = when (frequency) {
            BackupFrequency.DAILY -> 1L
            BackupFrequency.WEEKLY -> 7L
        }
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .setRequiredNetworkType(if (needsNetwork) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED)
            .build()
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(days, TimeUnit.DAYS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_MINUTES, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniquePeriodicWork(AutoBackupWorker.UNIQUE_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    private companion object {
        const val BACKOFF_MINUTES = 30L
    }
}
