package dev.vmikk.eventtracker.work.reminder

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.quicklog.QuickLogger
import dev.vmikk.eventtracker.domain.reminder.REMINDER_ACTION_COUNT
import dev.vmikk.eventtracker.domain.reminder.ReminderScheduler
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first

/**
 * Daily reminder (T5.2): 1. if the run is for another day than today ([KEY_EPOCH_DAY], delayed past midnight) or
 * `QuickLogger.hasAnyEntry(today)` → no notification; else post the "Log your day" notification with up to
 * `REMINDER_ACTION_COUNT` action buttons (first quick types not yet HAPPENED today). 2. ALWAYS LAST: schedule the next
 * reminder (`ReminderScheduler.apply(current setting)`). Rescheduling enqueues unique work with REPLACE, which cancels
 * this running worker — done first, it stopped the worker before the notification was posted. Always
 * `Result.success()`.
 */
@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val settings: SettingsRepository,
    private val scheduler: ReminderScheduler,
    private val quickLogger: QuickLogger,
    private val notifier: ReminderNotifier,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val time = settings.settings.first().reminderTime
        try {
            if (time != null) remindIfNothingLogged()
        } finally {
            scheduler.apply(time)
        }
        return Result.success()
    }

    private suspend fun remindIfNothingLogged() {
        val today = quickLogger.today()
        // Ran late (device asleep past midnight): yesterday's reminder is stale, the next one gets scheduled anyway.
        val scheduledDay = inputData.getLong(KEY_EPOCH_DAY, today.toEpochDay())
        if (scheduledDay != today.toEpochDay() || quickLogger.hasAnyEntry(today)) return
        val types = quickLogger.observeQuickTypes(today, REMINDER_ACTION_COUNT).first()
            .filter { it.state != EntryState.HAPPENED }
        notifier.show(today.toEpochDay(), types)
    }

    companion object {
        const val UNIQUE_NAME = "daily-reminder"

        /** Input data key: the epoch day this reminder was scheduled for. */
        const val KEY_EPOCH_DAY = "epochDay"
    }
}
