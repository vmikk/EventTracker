package dev.vmikk.eventtracker.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.next
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Result of finishing onboarding: the screen reports it to its caller exactly once. */
data class OnboardingFinish(val openBackup: Boolean)

/** Local, never persisted state of the page-2 demo chip: unset → happened → didn't happen → unset. */
class DemoChipState(initial: EntryState? = null) {
    /** Current demo state (`null` = not logged). */
    var state: EntryState? = initial
        private set

    /** Advances to the next state in the tap cycle and returns it. */
    fun advance(): EntryState? {
        state = state.next()
        return state
    }
}

/** Persists `onboardingDone` and exposes a one-shot [finished] result the screen reacts to. */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    private val _finished = MutableStateFlow<OnboardingFinish?>(null)

    /** `null` until onboarding is saved as done; then the chosen result. */
    val finished: StateFlow<OnboardingFinish?> = _finished.asStateFlow()

    private var finishing = false

    /** "Skip" / "Not now": finish without opening backup. */
    fun skip() = finish(openBackup = false)

    /** Marks onboarding done, then publishes [finished]. Further calls are ignored. */
    fun finish(openBackup: Boolean) {
        if (finishing) return
        finishing = true
        viewModelScope.launch {
            settingsRepository.setOnboardingDone(true)
            _finished.value = OnboardingFinish(openBackup)
        }
    }
}
