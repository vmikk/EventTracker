package dev.vmikk.eventtracker.work.reminder

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import dev.vmikk.eventtracker.data.quicklog.DefaultQuickLogger
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.reminder.ReminderScheduler
import dev.vmikk.eventtracker.testing.FakeCustomEntryRepository
import dev.vmikk.eventtracker.testing.FakeDayEntryRepository
import dev.vmikk.eventtracker.testing.FakeEventTypeRepository
import dev.vmikk.eventtracker.testing.FakeReminderScheduler
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import dev.vmikk.eventtracker.testing.FakeTrackerStore
import dev.vmikk.eventtracker.testing.fixedClock
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ReminderWorkerTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val day = LocalDate.of(2026, 12, 17)
    private val store = FakeTrackerStore()
    private val entries = FakeDayEntryRepository(store)
    private val custom = FakeCustomEntryRepository(store)
    private val quickLogger = DefaultQuickLogger(FakeEventTypeRepository(store), entries, custom, fixedClock(day))
    private val settings = FakeSettingsRepository(AppSettings(reminderTime = LocalTime.of(21, 0)))
    private val scheduler = FakeReminderScheduler()

    /** Notifications already posted when the worker rescheduled (REPLACE cancels the running worker on a device). */
    private var postedWhenRescheduled = -1
    private val orderCheckingScheduler = object : ReminderScheduler {
        override fun apply(time: LocalTime?) {
            postedWhenRescheduled = shadowOf(manager).allNotifications.size
            scheduler.apply(time)
        }
    }

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun work(scheduledDay: LocalDate? = null): ListenableWorker.Result {
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker = ReminderWorker(
                appContext,
                workerParameters,
                settings,
                orderCheckingScheduler,
                quickLogger,
                ReminderNotifier(app),
            )
        }
        val builder = TestListenableWorkerBuilder<ReminderWorker>(app).setWorkerFactory(factory)
        scheduledDay?.let { builder.setInputData(workDataOf(ReminderWorker.KEY_EPOCH_DAY to it.toEpochDay())) }
        val worker = builder.build()
        return runBlocking { worker.doWork() }
    }

    private fun actionTitles() =
        shadowOf(manager).allNotifications.single().actions.orEmpty().map { it.title.toString() }

    @Test
    fun `posts the first quick types, then reschedules`() {
        store.addType("A", emoji = "🏃")
        store.addType("B")
        store.addType("C")
        store.addType("D")

        assertEquals(ListenableWorker.Result.success(), work())

        assertEquals(listOf<LocalTime?>(LocalTime.of(21, 0)), scheduler.applied)
        assertEquals(listOf("✓ 🏃 A", "✓ B", "✓ C"), actionTitles())
        assertEquals("rescheduling must come after the notification", 1, postedWhenRescheduled)
    }

    @Test
    fun `a day entry suppresses the reminder`() {
        val a = store.addType("A")
        runBlocking { entries.setState(day.toEpochDay(), a.id, EntryState.NOT_HAPPENED) }
        work()
        assertEquals(1, scheduler.applied.size)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }

    @Test
    fun `a custom entry suppresses the reminder`() {
        store.addType("A")
        runBlocking { custom.add(day.toEpochDay(), "Walk", null) }
        work()
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }

    @Test
    fun `a run delayed past midnight is skipped but still reschedules`() {
        store.addType("A")
        work(scheduledDay = day.minusDays(1))
        assertEquals(listOf<LocalTime?>(LocalTime.of(21, 0)), scheduler.applied)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
        work(scheduledDay = day)
        assertEquals(1, shadowOf(manager).allNotifications.size)
    }

    @Test
    fun `reminders turned off cancel the schedule and post nothing`() {
        store.addType("A")
        runBlocking { settings.setReminderTime(null) }
        assertEquals(ListenableWorker.Result.success(), work())
        assertEquals(listOf<LocalTime?>(null), scheduler.applied)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }
}
