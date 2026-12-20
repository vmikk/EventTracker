package dev.vmikk.eventtracker.work.reminder

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Daily reminder (T5.2): 1. schedule the next day's reminder (`ReminderScheduler.apply(current setting)` — reads the
 * setting; does nothing more if reminders were turned off meanwhile); 2. if `QuickLogger.hasAnyEntry(today)` → done;
 * 3. else post the "Log your day" notification with up to `REMINDER_ACTION_COUNT` action buttons (first quick types
 * not yet HAPPENED today). Always `Result.success()`.
 */
@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = Result.success() // T5.2

    companion object {
        const val UNIQUE_NAME = "daily-reminder"
    }
}
