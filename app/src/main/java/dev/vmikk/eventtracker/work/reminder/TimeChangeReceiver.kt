package dev.vmikk.eventtracker.work.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * `ACTION_TIME_CHANGED` / `ACTION_TIMEZONE_CHANGED` (implicit broadcasts allowed for manifest receivers): the pending
 * reminder's delay was computed for the old clock → `ReminderSync.reapply()` (T5.2).
 */
@AndroidEntryPoint
class TimeChangeReceiver : BroadcastReceiver() {
    @Inject lateinit var sync: ReminderSync

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_TIME_CHANGED || intent.action == Intent.ACTION_TIMEZONE_CHANGED) {
            sync.reapply()
        }
    }
}
