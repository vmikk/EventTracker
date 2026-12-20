package dev.vmikk.eventtracker.work.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vmikk.eventtracker.domain.reminder.ReminderScheduler
import java.time.Clock
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import javax.inject.Inject

/**
 * [ReminderScheduler] on WorkManager: unique ONE-TIME work [ReminderWorker.UNIQUE_NAME] (policy REPLACE) with an
 * initial delay to the next occurrence of the time in the clock's zone; `null` cancels the unique work. No
 * constraints (a reminder needs neither network nor charging). Precision of a few minutes is acceptable (no exact
 * alarms → no SCHEDULE_EXACT_ALARM permission). The worker chains the next day itself.
 */
class WorkManagerReminderScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val clock: Clock,
) : ReminderScheduler {
    override fun apply(time: LocalTime?) {
        val workManager = WorkManager.getInstance(context)
        if (time == null) {
            workManager.cancelUniqueWork(ReminderWorker.UNIQUE_NAME)
            return
        }
        val now = ZonedDateTime.now(clock)
        val target = nextReminderAt(now, time)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(Duration.between(now, target))
            .setInputData(workDataOf(ReminderWorker.KEY_EPOCH_DAY to target.toLocalDate().toEpochDay()))
            .build()
        workManager.enqueueUniqueWork(ReminderWorker.UNIQUE_NAME, ExistingWorkPolicy.REPLACE, request)
    }
}

/**
 * The next occurrence of [time] strictly after [now] in its zone (exactly now or past → tomorrow). A time inside a
 * DST gap resolves to the first valid instant after the gap; in an overlap the offset of [now] is preferred.
 */
internal fun nextReminderAt(now: ZonedDateTime, time: LocalTime): ZonedDateTime {
    val today = now.with(time)
    return if (today.isAfter(now)) today else now.plusDays(1).with(time)
}
