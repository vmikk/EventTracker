package dev.vmikk.eventtracker.work.reminder

import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.quicklog.QuickLogger
import dev.vmikk.eventtracker.domain.reminder.REMINDER_ACTION_COUNT
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** Logic of a reminder button tap, separate from the receiver so it can be unit-tested. */
class ReminderActionHandler @Inject constructor(
    private val quickLogger: QuickLogger,
    private val notifier: ReminderNotifier,
) {
    /** Marks [typeId] happened on [epochDay], then re-posts the reminder without the buttons already done. */
    suspend fun handle(typeId: String, epochDay: Long) {
        val day = LocalDate.ofEpochDay(epochDay)
        quickLogger.markHappened(typeId, day)
        val remaining = quickLogger.observeQuickTypes(day, REMINDER_ACTION_COUNT).first()
            .filter { it.state != EntryState.HAPPENED }
        if (remaining.isEmpty()) notifier.cancel() else notifier.show(epochDay, remaining)
    }
}
