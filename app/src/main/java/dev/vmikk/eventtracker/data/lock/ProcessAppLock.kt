package dev.vmikk.eventtracker.data.lock

import dev.vmikk.eventtracker.domain.lock.AppLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** [AppLock] driven by `ProcessLifecycleOwner` (foreground/background) + settings + an injected Clock (T5.4). */
@Singleton
class ProcessAppLock @Inject constructor() : AppLock {
    private val state = MutableStateFlow(false)
    override val locked: StateFlow<Boolean> = state.asStateFlow() // T5.4: never locks until implemented

    override fun onUnlocked() {
        state.value = false
    }
}
