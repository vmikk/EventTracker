package dev.vmikk.eventtracker.work

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vmikk.eventtracker.domain.backup.BackupIssue
import dev.vmikk.eventtracker.domain.backup.BackupNotifier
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
    override fun showActionNeeded(issue: BackupIssue): Unit = TODO("T4.4a")

    override fun clear(): Unit = TODO("T4.4a")
}
