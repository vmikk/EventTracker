package dev.vmikk.eventtracker.domain.widget

import kotlinx.coroutines.flow.Flow

/**
 * How one placed "Today" widget looks (user requests 2026-12-20).
 *
 * @property typeIds `null` = AUTOMATIC: the first types in the user's order (`QuickLogger.observeQuickTypes`). A list =
 *   the chosen type ids in WIDGET order (`QuickLogger.observeTypes`; archived or deleted ids are skipped). Never empty
 *   (empty is stored as `null`).
 * @property showText date header and type names; `false` = icons only (emoji, or the colour dot) plus the ✓/✕ marker.
 */
data class WidgetConfig(val typeIds: List<String>? = null, val showText: Boolean = true)

/**
 * Per-widget [WidgetConfig], keyed by `appWidgetId`; widgets never configured get the defaults `WidgetConfig()`.
 * Device-local and NOT part of backups: widget ids only mean something on this device's launcher.
 */
interface WidgetConfigRepository {
    /** The config of [appWidgetId]; emits `WidgetConfig()` for unknown ids. */
    fun observe(appWidgetId: Int): Flow<WidgetConfig>

    /** Saves the config of [appWidgetId] (an empty type list is stored as automatic). */
    suspend fun set(appWidgetId: Int, config: WidgetConfig)

    /** Forgets removed widgets (called when the widget is deleted). */
    suspend fun remove(appWidgetIds: Collection<Int>)
}
