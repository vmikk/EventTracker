package dev.vmikk.eventtracker.domain.repository

import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import kotlinx.coroutines.flow.Flow

/** Per-day states of event types. Days are epoch days (`LocalDate.toEpochDay()`), ranges are inclusive. */
interface DayEntryRepository {
    fun observeRange(fromEpochDay: Long, toEpochDay: Long): Flow<List<DayEntry>>

    fun observeDay(epochDay: Long): Flow<List<DayEntry>>

    /**
     * Sets the state; `null` (unset) deletes the row. Changing state on an existing row keeps its note;
     * switching to [EntryState.NOT_HAPPENED] resets count to 1 and value to null.
     */
    suspend fun setState(epochDay: Long, eventTypeId: String, state: EntryState?)

    /**
     * Upserts details. If no row exists, one is created with [state] (default HAPPENED).
     * [count] is coerced to ≥ 1; a blank [note] is stored as null.
     */
    suspend fun upsertDetails(
        epochDay: Long,
        eventTypeId: String,
        state: EntryState = EntryState.HAPPENED,
        count: Int = 1,
        value: Double? = null,
        note: String? = null,
    )

    /** HAPPENED-entry count per event type id over all time (for "most used" ordering). */
    fun observeHappenedCounts(): Flow<Map<String, Int>>
}
