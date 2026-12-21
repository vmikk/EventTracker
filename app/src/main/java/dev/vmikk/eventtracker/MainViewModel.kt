package dev.vmikk.eventtracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.model.ThemeMode
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Root UI state: [Loading] until settings are read, then [Ready] with the theme and onboarding flags. */
sealed interface MainUiState {
    data object Loading : MainUiState
    data class Ready(val themeMode: ThemeMode, val dynamicColor: Boolean, val onboardingDone: Boolean) : MainUiState
}

/** Activity-level state: only what the theme and the start destination need before any screen draws. */
@HiltViewModel
class MainViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
) : ViewModel() {
    val uiState: StateFlow<MainUiState> = settingsRepository.settings
        .map { MainUiState.Ready(it.themeMode, it.dynamicColor, it.onboardingDone) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, MainUiState.Loading)
}
