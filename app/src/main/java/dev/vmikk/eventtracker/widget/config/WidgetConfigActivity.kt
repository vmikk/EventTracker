package dev.vmikk.eventtracker.widget.config

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import dev.vmikk.eventtracker.MainUiState
import dev.vmikk.eventtracker.MainViewModel
import dev.vmikk.eventtracker.ui.lock.AppLockGate
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import dev.vmikk.eventtracker.widget.TodayWidget
import kotlinx.coroutines.launch

/**
 * Configuration screen of one "Today" widget (`android:configure` in `res/xml/today_widget_info.xml`): opened by the
 * launcher when the widget is placed and again from its long-press "customize / settings" (`reconfigurable`).
 *
 * The result starts as CANCELED: leaving without saving removes a widget being placed and changes nothing on
 * reconfiguration. [WidgetConfigScreen] saves through its ViewModel (which reads the widget id from the intent extra
 * [AppWidgetManager.EXTRA_APPWIDGET_ID] via `SavedStateHandle`) and then calls `onSaved`: the widget is re-rendered and
 * the activity finishes with RESULT_OK. Same theme and app lock as the main app (type names are private data).
 */
@AndroidEntryPoint
class WidgetConfigActivity : ComponentActivity() {
    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val appWidgetId =
            intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, resultIntent(appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        setContent {
            val state by mainViewModel.uiState.collectAsStateWithLifecycle()
            val ready = state as? MainUiState.Ready ?: return@setContent
            TrackerTheme(themeMode = ready.themeMode, dynamicColor = ready.dynamicColor) {
                AppLockGate {
                    WidgetConfigScreen(
                        onSaved = { onSaved(appWidgetId) },
                        onCancel = { finish() },
                    )
                }
            }
        }
    }

    private fun onSaved(appWidgetId: Int) {
        lifecycleScope.launch {
            try {
                val glanceId = GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(appWidgetId)
                TodayWidget().update(this@WidgetConfigActivity, glanceId)
            } catch (_: IllegalArgumentException) {
                // Not bound yet (first placement): the host renders it once we return RESULT_OK.
            }
            setResult(RESULT_OK, resultIntent(appWidgetId))
            finish()
        }
    }

    private fun resultIntent(appWidgetId: Int) = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
}
