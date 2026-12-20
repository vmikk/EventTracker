package dev.vmikk.eventtracker.work.reminder

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vmikk.eventtracker.MainActivity
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.quicklog.QuickType
import dev.vmikk.eventtracker.domain.reminder.REMINDER_ACTION_COUNT
import javax.inject.Inject

/**
 * The "Log your day" notification (channel `reminders`, importance default, one fixed id). Tap opens the app; up to
 * [REMINDER_ACTION_COUNT] buttons "✓ emoji name" mark that type happened for the reminder's day via
 * [ReminderActionReceiver]. Skips silently when notifications are not permitted.
 */
class ReminderNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    /** Posts (or replaces) the reminder for [epochDay] with one button per type in [types] (first few only). */
    fun show(epochDay: Long, types: List<QuickType>) {
        val manager = NotificationManagerCompat.from(context)
        val permitted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!permitted || !manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.reminder_channel_name))
                .setDescription(context.getString(R.string.reminder_channel_description))
                .build(),
        )
        val openIntent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_reminder)
            .setContentTitle(context.getString(R.string.reminder_title))
            .setContentText(context.getString(R.string.reminder_text))
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    0,
                    openIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .setAutoCancel(true)
        types.take(REMINDER_ACTION_COUNT).forEachIndexed { index, quick ->
            val logIntent = Intent(context, ReminderActionReceiver::class.java)
                .setAction(ReminderActionReceiver.ACTION_LOG)
                .putExtra(ReminderActionReceiver.EXTRA_TYPE_ID, quick.type.id)
                .putExtra(ReminderActionReceiver.EXTRA_EPOCH_DAY, epochDay)
            val pending = PendingIntent.getBroadcast(
                context,
                index,
                logIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val label = context.getString(
                R.string.reminder_action_log,
                actionLabel(quick.type.emoji, quick.type.name),
            )
            builder.addAction(0, label, pending)
        }
        manager.notify(NOTIFICATION_ID, builder.build())
    }

    /** Removes the reminder notification, if shown. */
    fun cancel() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    internal companion object {
        const val CHANNEL_ID = "reminders"
        const val NOTIFICATION_ID = 4002

        /** "emoji name", or just the name for a type without an emoji. */
        fun actionLabel(emoji: String?, name: String): String = if (emoji.isNullOrBlank()) name else "$emoji $name"
    }
}
