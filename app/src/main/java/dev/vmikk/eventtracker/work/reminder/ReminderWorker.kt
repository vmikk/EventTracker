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
 * Daily reminder (T5.2): 1. schedule the next day's reminder (`ReminderScheduler.apply(current setting)` — reads the
 * setting; does nothing more if reminders were turned off meanwhile); 2. if the run is for another day than today
 * ([KEY_EPOCH_DAY], delayed past midnight) or `QuickLogger.hasAnyEntry(today)` → done;
 * 3. else post the "Log your day" notification with up to `REMINDER_ACTION_COUNT` action buttons (first quick types
 * not yet HAPPENED today). Always `Result.success()`.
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
        scheduler.apply(time)
        if (time == null) return Result.success()
        val today = quickLogger.today()
        // Ran late (device asleep past midnight): yesterday's reminder is stale, the next one is already scheduled.
        val scheduledDay = inputData.getLong(KEY_EPOCH_DAY, today.toEpochDay())
        if (scheduledDay != today.toEpochDay()) return Result.success()
        if (quickLogger.hasAnyEntry(today)) return Result.success()
        val types = quickLogger.observeQuickTypes(today, REMINDER_ACTION_COUNT).first()
            .filter { it.state != EntryState.HAPPENED }
        notifier.show(today.toEpochDay(), types)
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "daily-reminder"

        /** Input data key: the epoch day this reminder was scheduled for. */
        const val KEY_EPOCH_DAY = "epochDay"
    }
}
