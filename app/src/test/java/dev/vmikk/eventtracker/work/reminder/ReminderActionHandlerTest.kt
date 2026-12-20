package dev.vmikk.eventtracker.work.reminder

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.vmikk.eventtracker.data.quicklog.DefaultQuickLogger
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.testing.FakeCustomEntryRepository
import dev.vmikk.eventtracker.testing.FakeDayEntryRepository
import dev.vmikk.eventtracker.testing.FakeEventTypeRepository
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import dev.vmikk.eventtracker.testing.fixedClock
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ReminderActionHandlerTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val clockDay = LocalDate.of(2026, 12, 18)
    private val reminderDay = LocalDate.of(2026, 12, 17)
    private val store = FakeTrackerStore()
    private val entries = FakeDayEntryRepository(store)
    private val logger = DefaultQuickLogger(
        FakeEventTypeRepository(store),
        entries,
        FakeCustomEntryRepository(store),
        fixedClock(clockDay),
    )
    private val handler = ReminderActionHandler(logger, ReminderNotifier(app))

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun titles() = shadowOf(manager).allNotifications.flatMap { n -> n.actions.map { it.title.toString() } }

    @Test
    fun `marks the extras day and re-posts without the logged type`() = runBlocking {
        val a = store.addType("A")
        store.addType("B")

        handler.handle(a.id, reminderDay.toEpochDay())

        assertEquals(
            EntryState.HAPPENED,
            entries.observeDay(reminderDay.toEpochDay()).first().single { it.eventTypeId == a.id }.state,
        )
        assertTrue(entries.observeDay(clockDay.toEpochDay()).first().isEmpty())
        assertEquals(listOf("✓ B"), titles())
    }

    @Test
    fun `last remaining type cancels the notification`() = runBlocking {
        val a = store.addType("A")
        handler.handle(a.id, reminderDay.toEpochDay())
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }
}
