package dev.vmikk.eventtracker.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.provideContent
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.quicklog.QuickLogger
import dev.vmikk.eventtracker.domain.quicklog.QuickType
import dev.vmikk.eventtracker.domain.widget.WidgetConfigRepository
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/** Hilt access for the widget classes, which are not created by Hilt. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface TodayWidgetEntryPoint {
    /** Logging facade shared with the other quick surfaces. */
    fun quickLogger(): QuickLogger

    /** Per-widget type choice. */
    fun widgetConfig(): WidgetConfigRepository
}

/** [WidgetText] backed by string resources. */
internal class ContextWidgetText(private val context: Context) : WidgetText {
    override val emptyText: String get() = context.getString(R.string.widget_empty)

    override fun chipDescription(name: String, state: EntryState?): String = context.getString(
        when (state) {
            EntryState.HAPPENED -> R.string.widget_chip_happened
            EntryState.NOT_HAPPENED -> R.string.widget_chip_not_happened
            null -> R.string.widget_chip_unset
        },
        name,
    )

    override fun marker(state: EntryState?): String? = when (state) {
        EntryState.HAPPENED -> context.getString(R.string.widget_marker_happened)
        EntryState.NOT_HAPPENED -> context.getString(R.string.widget_marker_not_happened)
        null -> null
    }
}

/**
 * "Today" home-screen widget (brief §6.8, T5.3). Header: today's date (tap → opens the app). Body: chips for this
 * widget's types — its own choice from [WidgetConfigRepository] (configuration activity) or, when automatic, the first
 * quick types (`QuickLogger.observeQuickTypes(today, limit)`, limit from the widget size) — each showing emoji /
 * colour, name and state (happened / didn't happen / unset — not by colour alone); tap → `QuickLogger.cycle` via an
 * `ActionCallback`. Material 3 Glance theme with dynamic colours. Dependencies through a Hilt `@EntryPoint`.
 * The day is read once per render; [WidgetSync] and midnight work re-render it after a date change.
 */
class TodayWidget : GlanceAppWidget() {
    // Exact: the grid is computed from the real size (more columns when the widget is widened).
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            TodayWidgetEntryPoint::class.java,
        )
        val logger = entryPoint.quickLogger()
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val day = logger.today()
        val locale = Locale.getDefault()
        val formatter = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, DATE_SKELETON), locale)
        val text = ContextWidgetText(context)
        provideContent {
            val contentFlow = remember { shownContent(entryPoint.widgetConfig(), logger, appWidgetId, day) }
            val shown by contentFlow.collectAsState(initial = null)
            val state = remember(shown) {
                TodayWidgetState.from(day, shown?.types, formatter, text, showText = shown?.showText ?: true)
            }
            GlanceTheme {
                TodayWidgetContent(state, WidgetLayout.forSize(LocalSize.current, state.showText))
            }
        }
    }

    /** A removed widget: forget its type choice (runs inside the receiver's own `goAsync`). */
    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        EntryPointAccessors.fromApplication(context.applicationContext, TodayWidgetEntryPoint::class.java)
            .widgetConfig()
            .remove(listOf(GlanceAppWidgetManager(context).getAppWidgetId(glanceId)))
    }

    private companion object {
        const val DATE_SKELETON = "EEEdMMM"
    }
}

/** What one widget shows: its types on the day and whether text (date, names) is drawn. */
internal data class ShownContent(val types: List<QuickType>, val showText: Boolean)

/** [ShownContent] of one widget on [day]: its chosen ids, or the first quick types when it is automatic. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun shownContent(
    config: WidgetConfigRepository,
    logger: QuickLogger,
    appWidgetId: Int,
    day: LocalDate,
): Flow<ShownContent> = config.observe(appWidgetId).flatMapLatest { cfg ->
    val ids = cfg.typeIds
    val types = if (ids.isNullOrEmpty()) {
        logger.observeQuickTypes(day, MAX_TYPES)
    } else {
        logger.observeTypes(day, ids, MAX_TYPES)
    }
    types.map { ShownContent(it, cfg.showText) }
}

/** Taps the rendered type: cycles its state on the rendered day, then re-renders. */
class CycleTypeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val logger = EntryPointAccessors.fromApplication(
            context.applicationContext,
            TodayWidgetEntryPoint::class.java,
        ).quickLogger()
        cycleRenderedDay(logger, parameters[CycleParams.typeKey], parameters[CycleParams.dayKey])
        TodayWidget().update(context, glanceId)
    }
}

/**
 * Cycles [typeId] on the day the widget rendered ([epochDay]) — not on "today" — so a tap does exactly what the user
 * sees. Returns false (and does nothing) when a parameter is missing.
 */
internal suspend fun cycleRenderedDay(logger: QuickLogger, typeId: String?, epochDay: Long?): Boolean {
    if (typeId == null || epochDay == null) return false
    logger.cycle(typeId, LocalDate.ofEpochDay(epochDay))
    return true
}
