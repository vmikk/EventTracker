package dev.vmikk.eventtracker.data.lock

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dev.vmikk.eventtracker.di.ApplicationScope
import dev.vmikk.eventtracker.domain.lock.AppLock
import dev.vmikk.eventtracker.domain.lock.RELOCK_AFTER_MS
import dev.vmikk.eventtracker.domain.repository.SettingsRepository
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/**
 * [AppLock] driven by `ProcessLifecycleOwner` (foreground/background) + settings + an injected Clock (T5.4).
 *
 * Until the first settings emission is processed [locked] is `true` (a cold start is locked by definition, and this
 * avoids a window in which a fast UI would see "enabled but unlocked"); after that it is `false` whenever the setting
 * is off. Consumers must therefore also check the setting itself (the lock gate does).
 */
@Singleton
class ProcessAppLock @Inject constructor(
    private val settings: SettingsRepository,
    private val clock: Clock,
    @param:ApplicationScope private val scope: CoroutineScope,
) : AppLock {
    private val state = MutableStateFlow(true)
    override val locked: StateFlow<Boolean> = state.asStateFlow()

    private val guard = Any()
    private var enabled = false
    private var backgroundedAtMs: Long? = null

    override fun onUnlocked() {
        state.value = false
    }

    /** Registers the process lifecycle observer (on the main thread) and starts observing settings. */
    fun start() {
        observeSettings()
        scope.launch(Dispatchers.Main.immediate) {
            ProcessLifecycleOwner.get().lifecycle.addObserver(
                object : DefaultLifecycleObserver {
                    override fun onStart(owner: LifecycleOwner) = onForeground()
                    override fun onStop(owner: LifecycleOwner) = onBackground()
                },
            )
        }
    }

    internal fun observeSettings() {
        settings.settings
            .map { it.appLockEnabled }
            .distinctUntilChanged()
            .onEach { on ->
                synchronized(guard) {
                    enabled = on
                    // Off → unlocked. On: the very first emission (cold start) keeps the initial `true`; turning it on
                    // later leaves the current session unlocked (state is already false then).
                    if (!on) state.value = false
                }
            }
            .launchIn(scope)
    }

    internal fun onForeground() {
        synchronized(guard) {
            val since = backgroundedAtMs ?: return
            backgroundedAtMs = null
            if (enabled && clock.millis() - since > RELOCK_AFTER_MS) state.value = true
        }
    }

    internal fun onBackground() {
        synchronized(guard) { backgroundedAtMs = clock.millis() }
    }
}
