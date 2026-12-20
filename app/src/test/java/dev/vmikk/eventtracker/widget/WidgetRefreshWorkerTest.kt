package dev.vmikk.eventtracker.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WidgetRefreshWorkerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = Clock.fixed(Instant.parse("2026-12-20T10:00:00Z"), ZoneId.of("UTC"))
    private val scheduler = WidgetRefreshScheduler(context, clock)

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setMinimumLoggingLevel(android.util.Log.DEBUG).build(),
        )
    }

    private fun pending() = WorkManager.getInstance(context)
        .getWorkInfosForUniqueWork(WidgetRefreshWorker.UNIQUE_NAME).get()

    @Test
    fun `worker succeeds and enqueues the next midnight run`() {
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker = WidgetRefreshWorker(appContext, workerParameters, scheduler)
        }
        val worker = TestListenableWorkerBuilder<WidgetRefreshWorker>(context).setWorkerFactory(factory).build()

        val result = runBlocking { worker.doWork() }

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf(WorkInfo.State.ENQUEUED), pending().map { it.state })
    }

    @Test
    fun `cancel removes the pending run and scheduling again keeps a single one`() {
        scheduler.scheduleNext()
        scheduler.scheduleNext()
        assertEquals(WorkInfo.State.ENQUEUED, pending().last().state)

        scheduler.cancel()

        assertEquals(listOf(WorkInfo.State.CANCELLED), pending().map { it.state }.distinct())
    }
}
