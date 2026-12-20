package dev.vmikk.eventtracker.work.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint

/**
 * `ACTION_TIME_CHANGED` / `ACTION_TIMEZONE_CHANGED` (implicit broadcasts allowed for manifest receivers): the pending
 * reminder's delay was computed for the old clock → `ReminderSync.reapply()` (T5.2).
 */
@AndroidEntryPoint
class TimeChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // T5.2
    }
}
