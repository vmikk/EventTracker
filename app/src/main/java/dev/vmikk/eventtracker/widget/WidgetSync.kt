package dev.vmikk.eventtracker.widget

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps placed "Today" widgets current for the process lifetime (started from `TrackerApplication.onCreate`, T5.3):
 * re-renders all [TodayWidget]s when today's entries or the quick types change (from any screen, debounced), and at
 * local midnight (date rollover; also after time/zone changes), without waking the device needlessly.
 */
@Singleton
class WidgetSync @Inject constructor() {
    fun start() {
        // T5.3
    }
}
