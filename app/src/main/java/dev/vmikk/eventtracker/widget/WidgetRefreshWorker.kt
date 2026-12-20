package dev.vmikk.eventtracker.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Re-renders all [TodayWidget]s after local midnight and enqueues the next midnight run. */
@HiltWorker
class WidgetRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val scheduler: WidgetRefreshScheduler,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        TodayWidget().updateAll(applicationContext)
        scheduler.scheduleNext()
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "widget-midnight-refresh"
    }
}
