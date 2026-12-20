package dev.vmikk.eventtracker.tile

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Asks the system to refresh the tile (`TileService.requestListeningState`) when the chosen type, its state today or
 * the date changes while the process is alive (started from `TrackerApplication.onCreate`, T5.4).
 */
@Singleton
class TileSync @Inject constructor() {
    fun start() {
        // T5.4
    }
}
