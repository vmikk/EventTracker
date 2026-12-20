package dev.vmikk.eventtracker.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.net.toUri
import dagger.hilt.android.AndroidEntryPoint
import dev.vmikk.eventtracker.MainActivity
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.di.ApplicationScope
import dev.vmikk.eventtracker.domain.quicklog.QuickLogger
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import dev.vmikk.eventtracker.ui.navigation.SETTINGS_DEEP_LINK
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * Quick Settings tile for one chosen event type (`AppSettings.quickTileTypeId`, brief §6.8, T5.4).
 * - Shown state ([tileModelFor]): ACTIVE when today's state is HAPPENED, else INACTIVE; label = emoji + type name,
 *   subtitle = state text; INACTIVE "Quick log" / "Choose a type" when no (active) type is chosen.
 * - Tap ([tileClickAction]): `QuickLogger.toggleHappened(type, today)` (tile is on/off). No type chosen → open the app
 *   on Settings (`SETTINGS_DEEP_LINK`). When the device is locked and secure the action runs via `unlockAndRun`.
 */
@AndroidEntryPoint
class QuickLogTileService : TileService() {
    @Inject lateinit var quickLogger: QuickLogger

    @Inject lateinit var settings: SettingsRepository

    @Inject
    @ApplicationScope
    lateinit var appScope: CoroutineScope

    private var listenJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun onStartListening() {
        super.onStartListening()
        listenJob?.cancel()
        listenJob = settings.settings
            .map { it.quickTileTypeId }
            .distinctUntilChanged()
            .flatMapLatest { id ->
                if (id == null) flowOf(null) else quickLogger.observeType(id, quickLogger.today())
            }
            .onEach { render(tileModelFor(it)) }
            .launchIn(appScope)
    }

    override fun onStopListening() {
        listenJob?.cancel()
        listenJob = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked && isSecure) unlockAndRun(::performClick) else performClick()
    }

    private fun performClick() {
        appScope.launch {
            val id = settings.settings.first().quickTileTypeId
            val quick = id?.let { quickLogger.observeType(it, quickLogger.today()).first() }
            when (val action = tileClickAction(quick)) {
                TileClickAction.OpenSettings -> openSettings()
                is TileClickAction.Toggle -> quickLogger.toggleHappened(action.typeId, quickLogger.today())
            }
        }
    }

    private fun openSettings() {
        val intent = Intent(Intent.ACTION_VIEW, SETTINGS_DEEP_LINK.toUri(), this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        } else {
            // The Intent overload is deprecated on API 34+ but is the only one available on API 33 (our minSdk).
            @Suppress("DEPRECATION")
            @SuppressLint("StartActivityAndCollapseDeprecated") // only reached below API 34
            startActivityAndCollapse(intent)
        }
    }

    private fun render(model: TileModel) {
        val tile = qsTile ?: return
        tile.state = if (model.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = model.label ?: getString(R.string.tile_label)
        tile.subtitle = getString(
            when (model.subtitle) {
                TileSubtitle.CHOOSE_TYPE -> R.string.tile_choose_type
                TileSubtitle.HAPPENED -> R.string.tile_state_happened
                TileSubtitle.UNSET -> R.string.tile_state_unset
                TileSubtitle.NOT_HAPPENED -> R.string.tile_state_not_happened
            },
        )
        tile.updateTile()
    }
}
