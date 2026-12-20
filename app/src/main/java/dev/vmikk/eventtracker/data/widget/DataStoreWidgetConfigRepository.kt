package dev.vmikk.eventtracker.data.widget

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.vmikk.eventtracker.di.WidgetConfigStore
import dev.vmikk.eventtracker.domain.widget.WidgetConfigRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * [WidgetConfigRepository] in its own preferences file (`widget_config`, outside the backed-up settings): one key
 * per widget, `types_<appWidgetId>` = type ids joined by [SEPARATOR] (ids are UUIDs, never contain it).
 */
class DataStoreWidgetConfigRepository @Inject constructor(
    @param:WidgetConfigStore private val dataStore: DataStore<Preferences>,
) : WidgetConfigRepository {
    override fun observeTypeIds(appWidgetId: Int): Flow<List<String>?> = dataStore.data
        .map { prefs -> prefs[key(appWidgetId)]?.split(SEPARATOR)?.filter { it.isNotEmpty() }?.ifEmpty { null } }
        .distinctUntilChanged()

    override suspend fun setTypeIds(appWidgetId: Int, typeIds: List<String>?) {
        dataStore.edit { prefs ->
            val ids = typeIds.orEmpty().filter { it.isNotEmpty() }.distinct()
            if (ids.isEmpty()) prefs.remove(key(appWidgetId)) else prefs[key(appWidgetId)] = ids.joinToString(SEPARATOR)
        }
    }

    override suspend fun remove(appWidgetIds: Collection<Int>) {
        if (appWidgetIds.isEmpty()) return
        dataStore.edit { prefs -> appWidgetIds.forEach { prefs.remove(key(it)) } }
    }

    private fun key(appWidgetId: Int) = stringPreferencesKey("types_$appWidgetId")

    private companion object {
        const val SEPARATOR = ","
    }
}
