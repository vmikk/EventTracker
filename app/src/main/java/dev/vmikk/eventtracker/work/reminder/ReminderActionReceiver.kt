package dev.vmikk.eventtracker.work.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint

/**
 * Handles a reminder action button (T5.2): explicit intent with [ACTION_LOG], extras [EXTRA_TYPE_ID] and
 * [EXTRA_EPOCH_DAY] (the day the reminder was for — not "now", so a button tapped after midnight logs the right day).
 * `goAsync()` + application scope → `QuickLogger.markHappened`, then re-post the notification without that type's
 * button (cancel it when no buttons are left).
 */
@AndroidEntryPoint
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // T5.2
    }

    companion object {
        const val ACTION_LOG = "dev.vmikk.eventtracker.action.REMINDER_LOG"
        const val EXTRA_TYPE_ID = "typeId"
        const val EXTRA_EPOCH_DAY = "epochDay"
    }
}
