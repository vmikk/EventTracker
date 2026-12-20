package dev.vmikk.eventtracker.work.reminder

import dev.vmikk.eventtracker.di.ApplicationScope
import dev.vmikk.eventtracker.domain.reminder.ReminderScheduler
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * Keeps the reminder schedule in step with `AppSettings.reminderTime` for the process lifetime (started from
 * `TrackerApplication.onCreate`; the first emission re-applies the schedule on every app start).
 */
@Singleton
class ReminderSync @Inject constructor(
    private val settings: SettingsRepository,
    private val scheduler: ReminderScheduler,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    fun start() {
        settings.settings
            .map { it.reminderTime }
            .distinctUntilChanged()
            .onEach { scheduler.apply(it) }
            .launchIn(scope)
    }

    /** Re-applies the current setting, e.g. after the device time or time zone changed. */
    fun reapply() {
        scope.launch { scheduler.apply(settings.settings.first().reminderTime) }
    }
}
