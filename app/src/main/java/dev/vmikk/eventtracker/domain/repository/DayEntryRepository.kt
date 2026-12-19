package dev.vmikk.eventtracker.domain.repository

import dev.vmikk.eventtracker.domain.model.DayEntry
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.PropertyValue
import kotlinx.coroutines.flow.Flow

/**
 * Per-day states of event types with their property values. Days are epoch days (`LocalDate.toEpochDay()`),
 * ranges are inclusive. Observed entries always carry their [DayEntry.values].
 */
interface DayEntryRepository {
    fun observeRange(fromEpochDay: Long, toEpochDay: Long): Flow<List<DayEntry>>

    fun observeDay(epochDay: Long): Flow<List<DayEntry>>

    /**
     * Sets the state; `null` (unset) deletes the row (and its values). Changing state on an existing row keeps its
     * note and values; switching to [EntryState.NOT_HAPPENED] resets count to 1 and deletes all property values.
     */
    suspend fun setState(epochDay: Long, eventTypeId: String, state: EntryState?)

    /**
     * Upserts details in one transaction. If no row exists, one is created with [state] (default HAPPENED).
     * [count] is coerced to ≥ 1; a blank [note] is stored as null. [values] REPLACE all stored values of the entry
     * (property id → value); invalid ones are dropped (`sanitizeValues`). For NOT_HAPPENED, count is 1 and values are
     * ignored (none stored).
     */
    suspend fun upsertDetails(
        epochDay: Long,
        eventTypeId: String,
        state: EntryState = EntryState.HAPPENED,
        count: Int = 1,
        values: Map<String, PropertyValue> = emptyMap(),
        note: String? = null,
    )

    /** HAPPENED-entry count per event type id over all time (for "most used" ordering). */
    fun observeHappenedCounts(): Flow<Map<String, Int>>
}
