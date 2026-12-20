package dev.vmikk.eventtracker.domain.widget

import kotlinx.coroutines.flow.Flow

/**
 * Which event types each placed "Today" widget shows, keyed by its `appWidgetId` (user request 2026-12-20: widget
 * configurable on placement and from the launcher's long-press "customize").
 *
 * `null` = AUTOMATIC: the first types in the user's order (`QuickLogger.observeQuickTypes`), the default for widgets
 * that were never configured. A list = the chosen type ids in display order (`QuickLogger.observeTypes`); archived or
 * deleted ids are skipped when rendering. An empty list is stored as `null`.
 *
 * Device-local and NOT part of backups: widget ids only mean something on this device's launcher.
 */
interface WidgetConfigRepository {
    /** The choice for [appWidgetId]; emits `null` for automatic / unknown ids. */
    fun observeTypeIds(appWidgetId: Int): Flow<List<String>?>

    /** Saves the choice for [appWidgetId]; `null` or empty = automatic. */
    suspend fun setTypeIds(appWidgetId: Int, typeIds: List<String>?)

    /** Forgets removed widgets (called from the widget receiver's `onDeleted`). */
    suspend fun remove(appWidgetIds: Collection<Int>)
}
