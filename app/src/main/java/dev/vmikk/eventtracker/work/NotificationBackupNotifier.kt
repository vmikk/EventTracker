package dev.vmikk.eventtracker.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vmikk.eventtracker.MainActivity
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.backup.BackupNotifier
import dev.vmikk.eventtracker.ui.navigation.BACKUP_DEEP_LINK
import javax.inject.Inject

/**
 * Channel "Backup" (importance default), one notification id. Title "Backup needs your attention", text per
 * [BackupIssue]; tap = explicit ACTION_VIEW intent to MainActivity with data
 * [dev.vmikk.eventtracker.ui.navigation.BACKUP_DEEP_LINK] (FLAG_ACTIVITY_NEW_TASK | CLEAR_TASK, PendingIntent
 * IMMUTABLE), autoCancel. Skips silently when notifications are not permitted.
 */
class NotificationBackupNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : BackupNotifier {
    override fun showActionNeeded(issue: BackupIssue) {
        val manager = NotificationManagerCompat.from(context)
        val permitted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!permitted || !manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.backup_channel_name))
                .setDescription(context.getString(R.string.backup_channel_description))
                .build(),
        )
        val intent = Intent(Intent.ACTION_VIEW, BACKUP_DEEP_LINK.toUri(), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = context.getString(textFor(issue))
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_backup)
            .setContentTitle(context.getString(R.string.backup_notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    override fun clear() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    @StringRes
    private fun textFor(issue: BackupIssue): Int = when (issue) {
        BackupIssue.DRIVE_AUTH_REQUIRED -> R.string.backup_notification_drive_auth
        BackupIssue.DRIVE_NOT_CONFIGURED -> R.string.backup_notification_drive_not_configured
        BackupIssue.DRIVE_NO_SPACE -> R.string.backup_notification_drive_no_space
        BackupIssue.FOLDER_UNAVAILABLE -> R.string.backup_notification_folder
        BackupIssue.PASSPHRASE_UNAVAILABLE -> R.string.backup_notification_passphrase
    }

    internal companion object {
        const val CHANNEL_ID = "backup"
        const val NOTIFICATION_ID = 4001
    }
}
