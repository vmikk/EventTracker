package dev.vmikk.eventtracker.tile

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vmikk.eventtracker.di.ApplicationScope
import dev.vmikk.eventtracker.domain.quicklog.QuickLogger
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * Enables the tile component only while a type is chosen ([QuickTileComponent]) and asks the system to refresh the tile (`TileService.requestListeningState`) when the chosen type, its state today or
 * the date changes while the process is alive (started from `TrackerApplication.onCreate`, T5.4).
 */
@Singleton
class TileSync @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val quickLogger: QuickLogger,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun start() {
        // Tile listed in the system only while a type is chosen (also after a restore or "None").
        settings.settings
            .map { it.quickTileTypeId != null }
            .distinctUntilChanged()
            .onEach { QuickTileComponent.setEnabled(context, it) }
            .launchIn(scope)
        settings.settings
            .map { it.quickTileTypeId }
            .distinctUntilChanged()
            .flatMapLatest { id ->
                if (id == null) flowOf(null) else quickLogger.observeType(id, quickLogger.today())
            }
            .distinctUntilChanged()
            .onEach { requestRefresh() }
            .launchIn(scope)
    }

    /** Throws on some devices when the tile was never added; nothing to refresh then. */
    private fun requestRefresh() {
        try {
            TileService.requestListeningState(context, ComponentName(context, QuickLogTileService::class.java))
        } catch (_: RuntimeException) {
            // Tile not added / service not bound: nothing to refresh.
        }
    }
}
