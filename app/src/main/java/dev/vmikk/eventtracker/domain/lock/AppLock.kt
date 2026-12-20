package dev.vmikk.eventtracker.domain.lock

import kotlinx.coroutines.flow.StateFlow

/** Background time after which the app asks to unlock again (user decision 2026-12-20: 1 minute). */
const val RELOCK_AFTER_MS = 60_000L

/**
 * App lock state for the whole process (brief §6.6). Only meaningful while `AppSettings.appLockEnabled` is true;
 * when it is false [locked] is always false.
 *
 * Rules: locked on a cold start; locked again when the app returns to the foreground after more than
 * [RELOCK_AFTER_MS] in the background (process-wide, not per activity — rotation or a system dialog never locks);
 * [onUnlocked] after a successful authentication unlocks until the next such event. Turning the setting on does not
 * lock the current session; turning it off unlocks at once.
 */
interface AppLock {
    val locked: StateFlow<Boolean>

    fun onUnlocked()
}

/**
 * Whether the device can authenticate the user with a biometric (class 2 / weak or better) OR the screen-lock
 * credential (PIN/pattern/password). App lock can only be turned on when this is true, so a user can never lock
 * themselves out (the device credential is always a fallback).
 */
fun interface AppLockAvailability {
    fun canLock(): Boolean
}
