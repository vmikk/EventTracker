package dev.vmikk.eventtracker.work

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.backup.BackupIssue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class NotificationBackupNotifierTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val notifier = NotificationBackupNotifier(app)

    private fun grant() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    @Test
    fun `posts one notification with text and content intent`() {
        grant()
        notifier.showActionNeeded(BackupIssue.DRIVE_AUTH_REQUIRED)
        val posted = shadowOf(manager).allNotifications
        assertEquals(1, posted.size)
        val notification = posted.single()
        assertEquals(
            app.getString(R.string.backup_notification_drive_auth),
            notification.extras.getCharSequence("android.text").toString(),
        )
        assertEquals(
            app.getString(R.string.backup_notification_title),
            notification.extras.getCharSequence("android.title").toString(),
        )
        assertNotNull(notification.contentIntent)
        assertEquals(NotificationBackupNotifier.CHANNEL_ID, notification.channelId)
    }

    @Test
    fun `creates the backup channel`() {
        grant()
        notifier.showActionNeeded(BackupIssue.FOLDER_UNAVAILABLE)
        assertNotNull(manager.getNotificationChannel(NotificationBackupNotifier.CHANNEL_ID))
    }

    @Test
    fun `second issue replaces the first`() {
        grant()
        notifier.showActionNeeded(BackupIssue.DRIVE_AUTH_REQUIRED)
        notifier.showActionNeeded(BackupIssue.PASSPHRASE_UNAVAILABLE)
        assertEquals(1, shadowOf(manager).allNotifications.size)
    }

    @Test
    fun `without permission nothing is posted`() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifier.showActionNeeded(BackupIssue.DRIVE_NO_SPACE)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }

    @Test
    fun `clear cancels the notification`() {
        grant()
        notifier.showActionNeeded(BackupIssue.DRIVE_NO_SPACE)
        notifier.clear()
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }
}
