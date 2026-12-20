package dev.vmikk.eventtracker.ui.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.lock.AppLock
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

/** What [AppLockGate] shows. */
sealed interface AppLockUiState {
    /** Settings not read yet: draw nothing (no flash of content or lock screen). */
    data object Unknown : AppLockUiState

    data object Unlocked : AppLockUiState

    data object Locked : AppLockUiState
}

/** State for [AppLockGate]: combines the setting with [AppLock.locked] and tracks the once-per-lock auto prompt. */
@HiltViewModel
class AppLockViewModel @Inject constructor(
    private val appLock: AppLock,
    settings: SettingsRepository,
) : ViewModel() {
    private var autoPromptDone = false

    private val enabled = settings.settings.map { it.appLockEnabled }.distinctUntilChanged()

    val uiState: StateFlow<AppLockUiState> = combine(enabled, appLock.locked) { on, locked ->
        if (on && locked) AppLockUiState.Locked else AppLockUiState.Unlocked
    }
        .onEach { if (it != AppLockUiState.Locked) autoPromptDone = false } // re-arm for the next lock
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppLockUiState.Unknown)

    /** Whether app lock is turned on (drives the recents-screenshot protection); `false` until known. */
    val appLockEnabled: StateFlow<Boolean> = enabled.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** `true` exactly once per lock: the caller launches the system prompt automatically when it is. */
    fun consumeAutoPrompt(): Boolean {
        if (autoPromptDone) return false
        autoPromptDone = true
        return true
    }

    fun onAuthenticated() = appLock.onUnlocked()
}
