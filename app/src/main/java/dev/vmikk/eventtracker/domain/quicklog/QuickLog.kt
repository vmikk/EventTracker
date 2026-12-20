package dev.vmikk.eventtracker.domain.quicklog

import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** One event type offered on a quick-logging surface, with its state on the shown day (`null` = unset). */
data class QuickType(val type: EventType, val state: EntryState?)

/**
 * Logging from outside the app's screens: home-screen widget, reminder notification buttons, Quick Settings tile.
 * Every write goes through the same repositories as the day sheet, so all screens update by themselves.
 *
 * "Quick types" (user decision 2026-12-20) are the first [limit] non-archived event types in the user's own order
 * (event types screen), not the most used ones — positions stay stable and the user controls them.
 */
interface QuickLogger {
    /** Today in the device's current zone (re-read on every call; surfaces must not cache it across midnight). */
    fun today(): LocalDate

    /** The first [limit] non-archived types in user order with their states on [date]. */
    fun observeQuickTypes(date: LocalDate, limit: Int): Flow<List<QuickType>>

    /**
     * The chosen [typeIds] (a configured widget) in that order with their states on [date], at most [limit]; ids of
     * archived or deleted types are skipped (later ones move up).
     */
    fun observeTypes(date: LocalDate, typeIds: List<String>, limit: Int): Flow<List<QuickType>>

    /** The state of one type on [date]; emits `null` for the type itself when it is missing or archived. */
    fun observeType(typeId: String, date: LocalDate): Flow<QuickType?>

    /** Widget tap: unset → happened → didn't happen → unset (same cycle as the day sheet, [EntryState.next]). */
    suspend fun cycle(typeId: String, date: LocalDate)

    /** Tile tap: happened → unset; unset or didn't happen → happened. */
    suspend fun toggleHappened(typeId: String, date: LocalDate)

    /** Reminder action: sets happened unless it already is (keeps count, values and note of an existing entry). */
    suspend fun markHappened(typeId: String, date: LocalDate)

    /** Whether [date] has any day entry (either state) or custom entry — the reminder is skipped when it has. */
    suspend fun hasAnyEntry(date: LocalDate): Boolean
}
