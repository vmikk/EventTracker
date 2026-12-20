package dev.vmikk.eventtracker.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.text.Text

/**
 * "Today" home-screen widget (brief §6.8, T5.3). Header: today's date (tap → opens the app). Body: chips for the
 * first quick types (`QuickLogger.observeQuickTypes(today, limit)`, limit from the widget size), each showing emoji /
 * colour, name and state (happened / didn't happen / unset — not by colour alone); tap → `QuickLogger.cycle` via an
 * `ActionCallback`. Material 3 Glance theme with dynamic colours. Dependencies through a Hilt `@EntryPoint`.
 */
class TodayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Text("") } // T5.3
    }
}
