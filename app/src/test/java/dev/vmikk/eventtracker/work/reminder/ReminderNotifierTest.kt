package dev.vmikk.eventtracker.work.reminder

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.quicklog.QuickType
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ReminderNotifierTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val notifier = ReminderNotifier(app)
    private val store = FakeTrackerStore()

    private fun quick(name: String, emoji: String? = null) =
        QuickType(store.addType(name, emoji = emoji), null as EntryState?)

    private fun grant() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    @Test
    fun `posts title text channel and content intent`() {
        grant()
        notifier.show(100L, listOf(quick("A")))
        val notification = shadowOf(manager).allNotifications.single()
        assertEquals(
            app.getString(R.string.reminder_title),
            notification.extras.getCharSequence("android.title").toString(),
        )
        assertEquals(
            app.getString(R.string.reminder_text),
            notification.extras.getCharSequence("android.text").toString(),
        )
        assertEquals(ReminderNotifier.CHANNEL_ID, notification.channelId)
        assertNotNull(notification.contentIntent)
        assertNotNull(manager.getNotificationChannel(ReminderNotifier.CHANNEL_ID))
    }

    @Test
    fun `one action per type capped at the action count with emoji labels`() {
        grant()
        notifier.show(
            100L,
            listOf(quick("A", "🏃"), quick("B"), quick("C", "📚"), quick("D")),
        )
        val titles = shadowOf(manager).allNotifications.single().actions.map { it.title.toString() }
        assertEquals(listOf("✓ 🏃 A", "✓ B", "✓ 📚 C"), titles)
    }

    @Test
    fun `without permission nothing is posted`() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifier.show(100L, listOf(quick("A")))
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }

    @Test
    fun `cancel removes the notification`() {
        grant()
        notifier.show(100L, listOf(quick("A")))
        notifier.cancel()
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }
}
