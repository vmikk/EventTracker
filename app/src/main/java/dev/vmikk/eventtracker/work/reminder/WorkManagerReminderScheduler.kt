package dev.vmikk.eventtracker.work.reminder

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vmikk.eventtracker.domain.reminder.ReminderScheduler
import java.time.Clock
import java.time.LocalTime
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
        // T5.2: no-op until implemented (must not crash: ReminderSync calls this on every app start).
    }
}
