package dev.vmikk.eventtracker.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import java.time.Clock

/**
 * Manifest entry point of [TodayWidget] (provider info: `res/xml/today_widget_info.xml`). The first placed widget
 * starts the midnight refresh work, the last removed one cancels it.
 */
class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetRefreshScheduler(context.applicationContext, Clock.systemDefaultZone()).scheduleNext()
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetRefreshScheduler(context.applicationContext, Clock.systemDefaultZone()).cancel()
    }
}
