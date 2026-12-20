package dev.vmikk.eventtracker.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vmikk.eventtracker.di.ApplicationScope
import dev.vmikk.eventtracker.domain.quicklog.QuickLogger
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

/**
 * Keeps placed "Today" widgets current for the process lifetime (started from `TrackerApplication.onCreate`, T5.3):
 * re-renders all [TodayWidget]s when today's entries or the quick types change (from any screen, debounced), and at
 * local midnight (date rollover; also after time/zone changes), without waking the device needlessly. While the
 * process is dead, [WidgetRefreshWorker] rolls the date over; this class (re)schedules it when a widget is placed
 * and cancels it when none is.
 */
@Singleton
class WidgetSync @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val quickLogger: QuickLogger,
    private val scheduler: WidgetRefreshScheduler,
    private val clock: Clock,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    fun start() {
        scope.launch { syncSchedule() }
        todayFlow()
            // All active types, not just the first MAX_TYPES: a configured widget may show any of them.
            .flatMapLatest { quickLogger.observeQuickTypes(it, Int.MAX_VALUE) }
            .debounce(DEBOUNCE_MS)
            .onEach { refresh() }
            .launchIn(scope)
    }

    private suspend fun hasWidgets() =
        GlanceAppWidgetManager(context).getGlanceIds(TodayWidget::class.java).isNotEmpty()

    private suspend fun syncSchedule() {
        if (hasWidgets()) scheduler.scheduleNext() else scheduler.cancel()
    }

    private suspend fun refresh() {
        if (hasWidgets()) TodayWidget().updateAll(context)
    }

    /** Today's date now and again after each local midnight and after clock/zone changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun todayFlow(): Flow<LocalDate> = clockChanges()
        .onStart { emit(Unit) }
        .flatMapLatest {
            flow {
                emit(Unit)
                while (true) {
                    delay(delayUntilNextMidnight(ZonedDateTime.now(clock), Duration.ofSeconds(1)).toMillis())
                    emit(Unit)
                }
            }
        }
        .map { quickLogger.today() }
        .distinctUntilChanged()

    private fun clockChanges(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        awaitClose { context.unregisterReceiver(receiver) }
    }

    private companion object {
        const val DEBOUNCE_MS = 300L
    }
}
