package dev.vmikk.eventtracker.tile

import android.service.quicksettings.TileService
import dagger.hilt.android.AndroidEntryPoint

/**
 * Quick Settings tile for one chosen event type (`AppSettings.quickTileTypeId`, brief §6.8, T5.4).
 * - Shown state: ACTIVE when today's state is HAPPENED, else INACTIVE; label = type name, subtitle = state text;
 *   UNAVAILABLE-looking "Choose a type" label when no (active) type is chosen.
 * - Tap: `QuickLogger.toggleHappened(type, today)` (user decision: tile is on/off). No type chosen → open the app on
 *   Settings (`SETTINGS_DEEP_LINK`) via `startActivityAndCollapse(PendingIntent)`; unlock with
 *   `unlockAndRun` when the device is locked (`isLocked`).
 */
@AndroidEntryPoint
class QuickLogTileService : TileService()
