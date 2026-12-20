package dev.vmikk.eventtracker.work.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import dev.vmikk.eventtracker.di.ApplicationScope
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Handles a reminder action button (T5.2): explicit intent with [ACTION_LOG], extras [EXTRA_TYPE_ID] and
 * [EXTRA_EPOCH_DAY] (the day the reminder was for — not "now", so a button tapped after midnight logs the right day).
 * `goAsync()` + application scope → `QuickLogger.markHappened`, then re-post the notification without that type's
 * button (cancel it when no buttons are left) — see [ReminderActionHandler].
 */
@AndroidEntryPoint
class ReminderActionReceiver : BroadcastReceiver() {
    @Inject lateinit var handler: ReminderActionHandler

    @Inject @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_LOG) return
        val typeId = intent.getStringExtra(EXTRA_TYPE_ID) ?: return
        if (!intent.hasExtra(EXTRA_EPOCH_DAY)) return
        val epochDay = intent.getLongExtra(EXTRA_EPOCH_DAY, 0L)
        val pending = goAsync()
        scope.launch {
            try {
                handler.handle(typeId, epochDay)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_LOG = "dev.vmikk.eventtracker.action.REMINDER_LOG"
        const val EXTRA_TYPE_ID = "typeId"
        const val EXTRA_EPOCH_DAY = "epochDay"
    }
}
