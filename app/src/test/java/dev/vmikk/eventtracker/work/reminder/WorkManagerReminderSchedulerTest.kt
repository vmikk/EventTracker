package dev.vmikk.eventtracker.work.reminder

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.impl.WorkManagerImpl
import androidx.work.testing.WorkManagerTestInitHelper
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WorkManagerReminderSchedulerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = Clock.fixed(Instant.parse("2026-12-20T08:00:00Z"), ZoneId.of("Europe/Tallinn")) // 10:00 local
    private val scheduler = WorkManagerReminderScheduler(context, clock)

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
    }

    private fun pending(): List<WorkInfo> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(ReminderWorker.UNIQUE_NAME).get()
            .filter { it.state == WorkInfo.State.ENQUEUED }

    private fun specDelay(info: WorkInfo): Long = info.initialDelayMillis

    private fun WorkInfo.inputEpochDay(): Long {
        val impl = WorkManager.getInstance(context) as WorkManagerImpl
        val spec = checkNotNull(impl.workDatabase.workSpecDao().getWorkSpec(id.toString()))
        return spec.input.getLong(ReminderWorker.KEY_EPOCH_DAY, -1L)
    }

    @Test
    fun `enqueues one unique work with the delay and the day`() {
        scheduler.apply(LocalTime.of(21, 0))
        val info = pending().single()
        assertEquals(11L * 3_600_000L, specDelay(info))
        assertEquals(
            LocalDate.of(2026, 12, 20).toEpochDay(),
            info.inputEpochDay(),
        )
    }

    @Test
    fun `applying again replaces the pending work`() {
        scheduler.apply(LocalTime.of(21, 0))
        scheduler.apply(LocalTime.of(8, 0)) // tomorrow 08:00 = 22 h
        val info = pending().single()
        assertEquals(22L * 3_600_000L, specDelay(info))
        assertEquals(LocalDate.of(2026, 12, 21).toEpochDay(), info.inputEpochDay())
    }

    @Test
    fun `null cancels`() {
        scheduler.apply(LocalTime.of(21, 0))
        scheduler.apply(null)
        assertEquals(emptyList<WorkInfo>(), pending())
    }
}
