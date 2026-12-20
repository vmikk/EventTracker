package dev.vmikk.eventtracker.testing

import dev.vmikk.eventtracker.domain.lock.AppLock
import dev.vmikk.eventtracker.domain.lock.AppLockAvailability
import dev.vmikk.eventtracker.domain.reminder.ReminderScheduler
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Records every [apply] call. */
class FakeReminderScheduler : ReminderScheduler {
    val applied = mutableListOf<LocalTime?>()
    override fun apply(time: LocalTime?) {
        applied += time
    }
}

/** Lock state set directly by tests; [onUnlocked] clears it and counts. */
class FakeAppLock(locked: Boolean = false) : AppLock {
    val state = MutableStateFlow(locked)
    var unlocks = 0
    override val locked: StateFlow<Boolean> = state
    override fun onUnlocked() {
        unlocks++
        state.value = false
    }
}

class FakeAppLockAvailability(var available: Boolean = true) : AppLockAvailability {
    override fun canLock(): Boolean = available
}
