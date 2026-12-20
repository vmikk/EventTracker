package dev.vmikk.eventtracker.data.widget

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.vmikk.eventtracker.di.WidgetConfigStore
import dev.vmikk.eventtracker.domain.widget.WidgetConfig
import dev.vmikk.eventtracker.domain.widget.WidgetConfigRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * [WidgetConfigRepository] in its own preferences file (`widget_config`, outside the backed-up settings). Per widget:
 * `types_<appWidgetId>` = type ids joined by [SEPARATOR] (ids are UUIDs, never contain it; absent = automatic) and
 * `text_<appWidgetId>` = show text (absent = `true`). Only non-default values are stored.
 */
class DataStoreWidgetConfigRepository @Inject constructor(
    @param:WidgetConfigStore private val dataStore: DataStore<Preferences>,
) : WidgetConfigRepository {
    override fun observe(appWidgetId: Int): Flow<WidgetConfig> = dataStore.data
        .map { prefs ->
            WidgetConfig(
                typeIds = prefs[typesKey(appWidgetId)]?.split(SEPARATOR)?.filter { it.isNotEmpty() }?.ifEmpty { null },
                showText = prefs[textKey(appWidgetId)] ?: true,
            )
        }
        .distinctUntilChanged()

    override suspend fun set(appWidgetId: Int, config: WidgetConfig) {
        dataStore.edit { prefs ->
            val ids = config.typeIds.orEmpty().filter { it.isNotEmpty() }.distinct()
            if (ids.isEmpty()) {
                prefs.remove(typesKey(appWidgetId))
            } else {
                prefs[typesKey(appWidgetId)] = ids.joinToString(SEPARATOR)
            }
            if (config.showText) prefs.remove(textKey(appWidgetId)) else prefs[textKey(appWidgetId)] = false
        }
    }

    override suspend fun remove(appWidgetIds: Collection<Int>) {
        if (appWidgetIds.isEmpty()) return
        dataStore.edit { prefs ->
            appWidgetIds.forEach {
                prefs.remove(typesKey(it))
                prefs.remove(textKey(it))
            }
        }
    }

    private fun typesKey(appWidgetId: Int) = stringPreferencesKey("types_$appWidgetId")

    private fun textKey(appWidgetId: Int) = booleanPreferencesKey("text_$appWidgetId")

    private companion object {
        const val SEPARATOR = ","
    }
}
