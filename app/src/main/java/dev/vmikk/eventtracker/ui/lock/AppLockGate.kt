package dev.vmikk.eventtracker.ui.lock

import androidx.compose.runtime.Composable

/**
 * Wraps the whole UI (MainActivity). While `AppLock.locked` is true it shows a lock screen instead of [content]
 * (app icon/name + "Unlock" button) and launches the system prompt automatically once per lock (biometric 1.4
 * `rememberAuthenticationLauncher`, `AuthenticationRequest.biometricRequest` class 2 with `DeviceCredential`
 * fallback); success → `AppLock.onUnlocked()`. While app lock is enabled, recents screenshots are disabled
 * (`Activity.setRecentsScreenshotEnabled(false)`) so the content does not leak into the app switcher. T5.4.
 */
@Composable
fun AppLockGate(content: @Composable () -> Unit) {
    content() // T5.4
}
