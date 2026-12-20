package dev.vmikk.eventtracker.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.lock.AppLockAvailability
import dev.vmikk.eventtracker.domain.model.AppSettings
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.ThemeMode
import dev.vmikk.eventtracker.domain.repository.EventTypeRepository
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import java.time.DayOfWeek
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Time used when the daily reminder is switched on and no time was chosen yet. */
val DEFAULT_REMINDER_TIME: LocalTime = LocalTime.of(20, 0)

/** An event type as shown in the Quick Settings tile row and its picker. */
data class TileTypeUi(val id: String, val name: String, val emoji: String?, val color: Int)

/**
 * Everything the settings screen renders.
 *
 * @property weekStart chosen first day of the week; `null` = follow the device locale.
 * @property maxMarkersPerCell calendar markers per day cell, within [AppSettings.MAX_MARKERS_RANGE].
 * @property reminderTime daily reminder time; `null` = reminders off.
 * @property reminderPermissionNeeded the user tried to turn reminders on but notifications are not allowed.
 * @property tileType type toggled by the Quick Settings tile; `null` when none is chosen or it was archived/deleted.
 * @property activeTypes non-archived types offered by the tile picker, in display order.
 * @property appLockEnabled the app lock setting.
 * @property appLockAvailable the device has a screen lock / biometric, so the lock can be enabled.
 */
data class SettingsUiState(
    val isLoading: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val weekStart: DayOfWeek? = null,
    val maxMarkersPerCell: Int = AppSettings.DEFAULT_MAX_MARKERS,
    val reminderTime: LocalTime? = null,
    val reminderPermissionNeeded: Boolean = false,
    val tileType: TileTypeUi? = null,
    val activeTypes: List<TileTypeUi> = emptyList(),
    val appLockEnabled: Boolean = false,
    val appLockAvailable: Boolean = true,
) {
    /** Daily reminder switch state. */
    val remindersEnabled: Boolean get() = reminderTime != null
}

/** State holder of the settings screen. Permission, tile-request and system-settings calls stay UI-side. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    eventTypeRepository: EventTypeRepository,
    private val appLockAvailability: AppLockAvailability,
) : ViewModel() {

    private val lockAvailable = MutableStateFlow(appLockAvailability.canLock())
    private val permissionNeeded = MutableStateFlow(false)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        eventTypeRepository.observeEventTypes(includeArchived = false),
        lockAvailable,
        permissionNeeded,
    ) { settings, types, available, permission ->
        val active = types.map { it.toUi() }
        SettingsUiState(
            isLoading = false,
            themeMode = settings.themeMode,
            dynamicColor = settings.dynamicColor,
            weekStart = settings.weekStart,
            maxMarkersPerCell = settings.maxMarkersPerCell,
            reminderTime = settings.reminderTime,
            reminderPermissionNeeded = permission && settings.reminderTime == null,
            tileType = active.firstOrNull { it.id == settings.quickTileTypeId },
            activeTypes = active,
            appLockEnabled = settings.appLockEnabled,
            appLockAvailable = available,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SettingsUiState())

    fun onThemeModeSelected(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun onDynamicColorChanged(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDynamicColor(enabled) }
    }

    /** `null` = device default. */
    fun onWeekStartSelected(day: DayOfWeek?) {
        viewModelScope.launch { settingsRepository.setWeekStart(day) }
    }

    /** Persists [count] (the repository clamps it to [AppSettings.MAX_MARKERS_RANGE]); call on release, not per drag. */
    fun onMaxMarkersChanged(count: Int) {
        viewModelScope.launch { settingsRepository.setMaxMarkersPerCell(count.coerceIn(AppSettings.MAX_MARKERS_RANGE)) }
    }

    /** `null` = no type for the tile. */
    fun onTileTypeSelected(id: String?) {
        viewModelScope.launch { settingsRepository.setQuickTileTypeId(id) }
    }

    /**
     * Daily reminder switch. Turning on needs [permissionGranted] (POST_NOTIFICATIONS); without it the setting stays
     * off and [SettingsUiState.reminderPermissionNeeded] is set. Turning on keeps no earlier time (it is cleared when
     * switched off), so it starts at [DEFAULT_REMINDER_TIME].
     */
    fun onReminderToggled(enabled: Boolean, permissionGranted: Boolean) {
        viewModelScope.launch {
            when {
                !enabled -> {
                    permissionNeeded.value = false
                    settingsRepository.setReminderTime(null)
                }

                !permissionGranted -> permissionNeeded.value = true

                else -> {
                    permissionNeeded.value = false
                    val current = uiState.value.reminderTime
                    settingsRepository.setReminderTime(current ?: DEFAULT_REMINDER_TIME)
                }
            }
        }
    }

    /** Persists a new reminder time (only meaningful while reminders are on). */
    fun onReminderTimeChanged(time: LocalTime) {
        viewModelScope.launch { settingsRepository.setReminderTime(time) }
    }

    /** The user dismissed the "notifications needed" explanation. */
    fun onReminderPermissionHintDismissed() {
        permissionNeeded.value = false
    }

    /** App lock switch; turning on is ignored while the device cannot lock. Turning off is always allowed. */
    fun onAppLockToggled(enabled: Boolean) {
        val available = appLockAvailability.canLock()
        lockAvailable.value = available
        if (enabled && !available) return
        viewModelScope.launch { settingsRepository.setAppLockEnabled(enabled) }
    }

    /** Re-reads whether the device can lock (call on resume: the user may have set up a screen lock). */
    fun refreshAppLockAvailability() {
        lockAvailable.update { appLockAvailability.canLock() }
    }

    private fun EventType.toUi() = TileTypeUi(id = id, name = name, emoji = emoji, color = color)

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
