package dev.vmikk.eventtracker.widget

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Time from [now] until [grace] after the next local midnight (DST-safe: the zone decides when midnight is). */
internal fun delayUntilNextMidnight(now: ZonedDateTime, grace: Duration = Duration.ofMinutes(1)): Duration {
    val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
    return Duration.between(now, midnight).plus(grace)
}

/**
 * Unique one-time work [WidgetRefreshWorker.UNIQUE_NAME] that re-renders the widgets right after the next local
 * midnight, so the date rolls over even when the process is dead. `REPLACE` keeps a single pending run.
 */
class WidgetRefreshScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val clock: Clock,
) {
    /** Enqueues (replacing) the run for the next midnight + 1 min. */
    fun scheduleNext() {
        val delay = delayUntilNextMidnight(ZonedDateTime.now(clock))
        val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(WidgetRefreshWorker.UNIQUE_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    /** Cancels the pending run (no widget is placed). */
    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WidgetRefreshWorker.UNIQUE_NAME)
    }
}
