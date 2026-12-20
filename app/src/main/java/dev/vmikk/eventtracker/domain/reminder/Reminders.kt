package dev.vmikk.eventtracker.domain.reminder

import java.time.LocalTime

/** How many quick "mark happened" buttons the daily reminder offers (the first quick types, see QuickLogger). */
const val REMINDER_ACTION_COUNT = 3

/**
 * Schedules the daily "Log your day" reminder (brief §6.9).
 *
 * [apply] with a time (re)schedules the next reminder at the next occurrence of that local time (today if still
 * ahead, else tomorrow), replacing any pending one; `null` cancels it. Idempotent. Called by `ReminderSync` whenever
 * the setting changes and on app start, and by the time/zone-change receiver.
 *
 * When a reminder fires: it schedules the following day's one first, then posts the notification only if today has
 * no entry at all (user decision 2026-12-20: skip when something is already logged) and notifications are permitted.
 */
interface ReminderScheduler {
    fun apply(time: LocalTime?)
}
